package com.example.core.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.Surface
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleStyleSettings
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.IOException
import java.lang.ref.WeakReference
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * ANR-free, deadlock-free libmpv implementation of [PlayerEngine].
 *
 * Threading design:
 * - ALL blocking libmpv calls (init, command, loadfile, setProperty, getProperty,
 *   JSON track-list parsing, destroy) run sequentially on a dedicated background
 *   single-thread dispatcher ([mpvDispatcher]).
 * - NO Kotlin lock is ever held while invoking native [MPVLib] methods or inside
 *   [MPVLib.EventObserver] / [MPVLib.LogObserver] callbacks.
 * - Observer callbacks ONLY update lock-free [StateFlow] state or emit into
 *   debounced/throttled [MutableSharedFlow] triggers, eliminating any lock-order
 *   inversion deadlock between libmpv's event thread and Android's Main Thread.
 */
@OptIn(FlowPreview::class)
class MpvPlayerEngine : PlayerEngine {

    private val mpvDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, WORKER_THREAD_NAME).apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val mpvScope = CoroutineScope(SupervisorJob() + mpvDispatcher)
    // Separate timer scope so load timeouts still fire even if libmpv blocks the single worker thread.
    private val timeoutScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var mpv: MPVLib? = null

    @Volatile
    private var initialized = false

    private val activeInitGeneration = AtomicInteger(-1)
    private val engineGeneration = AtomicInteger(0)

    @Volatile
    private var fileLoaded = false

    // Guards ONLY in-memory surface/VO lifecycle state below. NEVER hold while calling MPVLib.
    private val surfaceStateLock = Any()

    private var surfaceAttached = false

    // Latest valid Surface requested by SurfaceHolder (updated under surfaceStateLock)
    private var requestedSurfaceRef: WeakReference<Surface>? = null

    // Surface actually passed to native instance.attachSurface (updated under surfaceStateLock)
    private var nativeAttachedSurfaceRef: WeakReference<Surface>? = null

    private var voActive = false

    // Set true on surfaceDestroyed or 0x0 surfaceCreated so vo=gpu activates only with valid size.
    private var needsVoRebind = false

    private var lastSurfaceSize: Pair<Int, Int>? = null

    // Monotonic sequence incremented on every attach/detach transition to prevent stale async vo=null.
    private var surfaceLifecycleSeq = 0L

    private data class PendingMedia(
        val uri: Uri,
        val title: String,
        val isStream: Boolean,
        val requestId: Long,
        val generation: Int,
    )

    @Volatile
    private var pendingMedia: PendingMedia? = null

    @Volatile
    private var lastNativeError: String? = null

    @Volatile
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO_HW

    @Volatile
    private var currentSubtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings()

    @Volatile
    private var currentScaleMode: VideoScaleMode = VideoScaleMode.FIT

    private val lastSyncTimestampMs = AtomicLong(0L)
    private val lastTrackRefreshTimestampMs = AtomicLong(0L)
    private val loadRequestId = AtomicLong(0L)

    @Volatile
    private var loadTimeoutJob: Job? = null

    // Non-blocking triggers emitted from EventObserver / UI thread
    private val trackRefreshTrigger = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val syncStateTrigger = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    init {
        // Debounced track-list JSON refresh on mpv worker thread
        mpvScope.launch {
            trackRefreshTrigger
                .debounce(TRACK_REFRESH_DEBOUNCE_MS)
                .collect {
                    val instance = mpv ?: return@collect
                    if (!fileLoaded) return@collect
                    val now = System.currentTimeMillis()
                    val prev = lastTrackRefreshTimestampMs.get()
                    if (now - prev < TRACK_REFRESH_MIN_INTERVAL_MS) return@collect
                    lastTrackRefreshTimestampMs.set(now)
                    refreshTracksOnWorker(instance)
                }
        }

        // Throttled playback state sync on mpv worker thread
        mpvScope.launch {
            syncStateTrigger
                .debounce(SYNC_STATE_DEBOUNCE_MS)
                .collect {
                    val instance = mpv ?: return@collect
                    if (!fileLoaded) return@collect
                    val now = System.currentTimeMillis()
                    val prev = lastSyncTimestampMs.get()
                    if (now - prev < SYNC_STATE_MIN_INTERVAL_MS) return@collect
                    lastSyncTimestampMs.set(now)
                    syncPlaybackStateOnWorker(instance)
                }
        }
    }

    // EventObserver NEVER acquires locks and NEVER invokes native mpv getters/setters.
    private val eventObserver = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_START_FILE -> {
                    Log.d(TAG, "event START_FILE req=${loadRequestId.get()} gen=${engineGeneration.get()}")
                    fileLoaded = false
                    lastNativeError = null
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Loading,
                            isLoading = true,
                            isBuffering = true,
                            playbackSpeed = DEFAULT_SPEED,
                            audioTracks = emptyList(),
                            subtitleTracks = emptyList(),
                            selectedAudioTrackId = null,
                            selectedSubtitleTrackId = null,
                        )
                    }
                }

                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    Log.d(TAG, "event FILE_LOADED req=${loadRequestId.get()} gen=${engineGeneration.get()}")
                    cancelLoadTimeout()
                    fileLoaded = true
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Ready,
                            isLoading = false,
                            isBuffering = false,
                        )
                    }
                    trackRefreshTrigger.tryEmit(Unit)
                    syncStateTrigger.tryEmit(Unit)
                }

                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    Log.d(TAG, "event PLAYBACK_RESTART fileLoaded=$fileLoaded")
                    cancelLoadTimeout()
                    _state.update {
                        it.copy(
                            status = if (it.status is PlayerStatus.Error) it.status else PlayerStatus.Ready,
                            isLoading = false,
                            isBuffering = false,
                        )
                    }
                    if (fileLoaded) {
                        trackRefreshTrigger.tryEmit(Unit)
                    }
                }
            }
        }

        override fun eventEndFile(reason: Int, error: Int) {
            Log.w(TAG, "event END_FILE reason=$reason error=$error lastErr=$lastNativeError")
            fileLoaded = false
            when (reason) {
                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF -> {
                    cancelLoadTimeout()
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Ended,
                            isPlaying = false,
                            isLoading = false,
                            isBuffering = false,
                            playbackSpeed = DEFAULT_SPEED,
                            positionSeconds = it.durationSeconds.takeIf { d -> d > 0.0 } ?: it.positionSeconds,
                        )
                    }
                }

                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> {
                    cancelLoadTimeout()
                    val baseError = lastNativeError?.takeIf { it.isNotBlank() }
                        ?: "Format atau sumber video tidak dapat didekode oleh libmpv (kode $error)."
                    val detail = appendHwdecHintIfRelevant(baseError)
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Error(detail),
                            isPlaying = false,
                            isLoading = false,
                            isBuffering = false,
                            playbackSpeed = DEFAULT_SPEED,
                        )
                    }
                }

                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_STOP,
                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_REDIRECT,
                -> {
                    // During loadfile replace or playlist redirect, a new START_FILE follows.
                }

                else -> {
                    cancelLoadTimeout()
                    val detail = if (error < 0) {
                        appendHwdecHintIfRelevant(
                            lastNativeError?.takeIf { it.isNotBlank() }
                                ?: "Pemutaran terhenti sebelum video dimuat (kode $error).",
                        )
                    } else {
                        "Pemutaran dihentikan sebelum file selesai dimuat."
                    }
                    _state.update {
                        if (it.status is PlayerStatus.Loading || it.isLoading) {
                            it.copy(
                                status = PlayerStatus.Error(detail),
                                isPlaying = false,
                                isLoading = false,
                                isBuffering = false,
                                playbackSpeed = DEFAULT_SPEED,
                            )
                        } else {
                            it.copy(isLoading = false, isBuffering = false)
                        }
                    }
                }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                PROP_PAUSE -> {
                    _state.update { it.copy(isPlaying = !value) }
                }

                PROP_PAUSED_FOR_CACHE -> {
                    _state.update { it.copy(isBuffering = value) }
                }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            if (!value.isFinite()) return
            when (property) {
                PROP_TIME_POS -> {
                    _state.update { it.copy(positionSeconds = value.coerceAtLeast(0.0)) }
                }

                PROP_DURATION -> {
                    _state.update { it.copy(durationSeconds = value.coerceAtLeast(0.0)) }
                }

                PROP_DEMUXER_CACHE_TIME -> {
                    _state.update { it.copy(bufferedSeconds = value.coerceAtLeast(0.0)) }
                }

                PROP_SPEED -> {
                    _state.update { it.copy(playbackSpeed = value.coerceIn(0.25, 4.0)) }
                }
            }
        }

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                PROP_VIDEO_WIDTH -> {
                    _state.update { it.copy(videoWidth = value.toInt().coerceAtLeast(0)) }
                }

                PROP_VIDEO_HEIGHT -> {
                    _state.update { it.copy(videoHeight = value.toInt().coerceAtLeast(0)) }
                }

                PROP_TRACK_LIST_COUNT -> {
                    if (fileLoaded && value > 0L) {
                        trackRefreshTrigger.tryEmit(Unit)
                    }
                }
            }
        }

        override fun eventProperty(property: String, value: String) {
            when (property) {
                PROP_HWDEC_CURRENT -> {
                    val label = value.ifBlank { resolveMpvHwdec(currentDecoderMode) }
                    _state.update { it.copy(activeHwdec = label) }
                }

                PROP_AID -> {
                    _state.update { it.copy(selectedAudioTrackId = value.toIntOrNull()) }
                }

                PROP_SID -> {
                    _state.update {
                        it.copy(
                            selectedSubtitleTrackId = if (value == "no") null else value.toIntOrNull(),
                        )
                    }
                }
            }
        }
    }

    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            if (text.isBlank()) return
            val clean = text.trim()
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR) {
                lastNativeError = "[$prefix] $clean"
                Log.e(TAG, "libmpv($prefix): $clean")
            } else if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN) {
                Log.w(TAG, "libmpv($prefix): $clean")
            }
        }
    }

    override fun init(context: Context, defaultDecoderMode: DecoderMode) {
        val applicationContext = context.applicationContext
        appContext = applicationContext
        currentDecoderMode = defaultDecoderMode

        val targetGeneration = engineGeneration.get()
        if (initialized && mpv != null) {
            Log.d(TAG, "init skipped: already initialized gen=$targetGeneration")
            return
        }

        // Generation-aware guard so release() during init() never blocks a subsequent init().
        while (true) {
            val inFlight = activeInitGeneration.get()
            if (inFlight == targetGeneration) {
                Log.d(TAG, "init skipped: already queued/running gen=$targetGeneration")
                return
            }
            if (activeInitGeneration.compareAndSet(inFlight, targetGeneration)) {
                break
            }
        }

        Log.d(TAG, "init queued gen=$targetGeneration mode=$defaultDecoderMode")
        mpvScope.launch {
            try {
                initOnWorker(applicationContext, defaultDecoderMode, targetGeneration)
            } finally {
                // Only clear if we are still the active init generation.
                activeInitGeneration.compareAndSet(targetGeneration, -1)
            }
        }
    }

    private suspend fun initOnWorker(
        applicationContext: Context,
        defaultDecoderMode: DecoderMode,
        targetGeneration: Int,
    ) {
        if (engineGeneration.get() != targetGeneration) {
            Log.d(TAG, "init aborted before create: targetGen=$targetGeneration currentGen=${engineGeneration.get()}")
            return
        }
        if (initialized && mpv != null) {
            Log.d(TAG, "init skipped on worker: already initialized gen=$targetGeneration")
            return
        }

        var createdInstance: MPVLib? = null
        try {
            Log.d(TAG, "init start gen=$targetGeneration hwdec=${resolveMpvHwdec(defaultDecoderMode)}")
            val instance = MPVLib.create(applicationContext)
                ?: throw IllegalStateException("Gagal membuat instance native libmpv.")
            createdInstance = instance
            configureOptions(instance, defaultDecoderMode)
            instance.init()

            // Abort cleanly if release() ran while init() was in progress to avoid leaking native memory.
            if (engineGeneration.get() != targetGeneration) {
                Log.w(TAG, "init aborted after native init: targetGen=$targetGeneration currentGen=${engineGeneration.get()}")
                try {
                    instance.destroy()
                } catch (_: Throwable) {
                    // Ignore teardown errors
                }
                return
            }

            registerObservers(instance)
            mpv = instance
            initialized = true
            val waitingSurface: Surface?
            val waitingSize: Pair<Int, Int>?
            synchronized(surfaceStateLock) {
                voActive = false
                needsVoRebind = false
                surfaceAttached = false
                nativeAttachedSurfaceRef = null
                waitingSurface = requestedSurfaceRef?.get()
                waitingSize = lastSurfaceSize
            }
            Log.d(TAG, "init ok gen=$targetGeneration")

            _state.update {
                it.copy(
                    status = if (it.status is PlayerStatus.Error) PlayerStatus.Idle else it.status,
                    decoderMode = defaultDecoderMode,
                    activeHwdec = resolveMpvHwdec(defaultDecoderMode),
                    playbackSpeed = DEFAULT_SPEED,
                )
            }

            // If a Surface arrived before init finished, attach & configure VO now on worker thread.
            if (waitingSurface != null && waitingSurface.isValid) {
                Log.d(TAG, "init attaching waiting surface size=${waitingSize?.first ?: 0}x${waitingSize?.second ?: 0}")
                attachAndActivateSurfaceOnWorker(
                    instance = instance,
                    surface = waitingSurface,
                    width = waitingSize?.first ?: 0,
                    height = waitingSize?.second ?: 0,
                )
            } else {
                Log.d(TAG, "init done; waiting for valid Surface")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "init failed gen=$targetGeneration", t)
            if (createdInstance != null && mpv !== createdInstance) {
                try {
                    createdInstance.destroy()
                } catch (_: Throwable) {
                    // Ignore cleanup errors
                }
            }
            // Do not clobber state belonging to a newer generation.
            if (engineGeneration.get() != targetGeneration) {
                Log.w(TAG, "init error ignored for stale gen=$targetGeneration currentGen=${engineGeneration.get()}")
                return
            }
            mpv = null
            initialized = false
            synchronized(surfaceStateLock) {
                voActive = false
                surfaceAttached = false
                nativeAttachedSurfaceRef = null
            }
            cancelLoadTimeout()
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        t.localizedMessage
                            ?: "Library native libmpv tidak tersedia pada perangkat ini (membutuhkan ABI arm64-v8a).",
                    ),
                    isPlaying = false,
                    isLoading = false,
                    isBuffering = false,
                    decoderMode = defaultDecoderMode,
                    activeHwdec = resolveMpvHwdec(defaultDecoderMode),
                )
            }
        }
    }

    private fun resolveMpvHwdec(mode: DecoderMode): String = mode.mpvValue

    private fun configureOptions(instance: MPVLib, defaultDecoderMode: DecoderMode) {
        // Start with vo=null until attachSurface provides a valid Surface/ANativeWindow on worker thread.
        instance.setOptionString("vo", "null")
        instance.setOptionString("gpu-context", "android")
        instance.setOptionString("gpu-api", "opengl")
        instance.setOptionString("opengl-es", "yes")
        instance.setOptionString("gpu-debug", "no")
        instance.setOptionString("opengl-pbo", "no")
        instance.setOptionString(PROP_HWDEC, resolveMpvHwdec(defaultDecoderMode))
        instance.setOptionString("hwdec-codecs", "all")
        instance.setOptionString("video-sync", "audio")
        instance.setOptionString("force-window", "yes")

        // Audio output
        instance.setOptionString("ao", "audiotrack,opensles")

        // Playback defaults
        instance.setOptionString("keep-open", "yes")
        instance.setOptionString("save-position-on-quit", "no")
        instance.setOptionString("cache", "yes")
        instance.setOptionString("demuxer-max-bytes", "33554432") // 32 MiB
        instance.setOptionString("demuxer-max-back-bytes", "16777216") // 16 MiB
        instance.setOptionString("network-timeout", "15")
        instance.setOptionString("sub-auto", "fuzzy")
        instance.setOptionString("profile", "fast")

        // Subtitle styling defaults
        val style = currentSubtitleStyle
        instance.setOptionString(PROP_SUB_BACK_COLOR, style.mpvSubBackColor)
        instance.setOptionString(PROP_SUB_ASS_OVERRIDE, style.mpvAssOverride)
        instance.setOptionString(
            PROP_SUB_BORDER_STYLE,
            if (style.hasVisibleBackground) BORDER_STYLE_BOX else BORDER_STYLE_OUTLINE,
        )
    }

    private fun registerObservers(instance: MPVLib) {
        instance.addObserver(eventObserver)
        instance.addLogObserver(logObserver)
        instance.requestLogMessages("warn")

        instance.observeProperty(PROP_PAUSE, MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        instance.observeProperty(PROP_PAUSED_FOR_CACHE, MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        instance.observeProperty(PROP_TIME_POS, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty(PROP_DURATION, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty(PROP_DEMUXER_CACHE_TIME, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty(PROP_SPEED, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty(PROP_VIDEO_WIDTH, MPVLib.MpvFormat.MPV_FORMAT_INT64)
        instance.observeProperty(PROP_VIDEO_HEIGHT, MPVLib.MpvFormat.MPV_FORMAT_INT64)
        instance.observeProperty(PROP_HWDEC_CURRENT, MPVLib.MpvFormat.MPV_FORMAT_STRING)
        instance.observeProperty(PROP_TRACK_LIST_COUNT, MPVLib.MpvFormat.MPV_FORMAT_INT64)
        instance.observeProperty(PROP_AID, MPVLib.MpvFormat.MPV_FORMAT_STRING)
        instance.observeProperty(PROP_SID, MPVLib.MpvFormat.MPV_FORMAT_STRING)
    }

    override fun attachSurface(surface: Surface, width: Int, height: Int) {
        if (!surface.isValid) {
            Log.w(TAG, "attachSurface ignored: invalid surface")
            return
        }

        val shouldSkip: Boolean
        val logNeedsRebind: Boolean
        synchronized(surfaceStateLock) {
            val existingRequested = requestedSurfaceRef?.get()
            val existingNative = nativeAttachedSurfaceRef?.get()
            if (existingRequested === surface &&
                existingNative === surface &&
                surfaceAttached &&
                voActive &&
                !needsVoRebind &&
                pendingMedia == null
            ) {
                shouldSkip = true
                logNeedsRebind = false
            } else {
                shouldSkip = false
                surfaceLifecycleSeq++
                requestedSurfaceRef = WeakReference(surface)
                if (width > 0 && height > 0) {
                    lastSurfaceSize = width to height
                }
                logNeedsRebind = needsVoRebind
            }
        }
        if (shouldSkip) {
            if (width > 0 && height > 0) {
                onSurfaceChanged(width, height)
            }
            return
        }

        Log.d(
            TAG,
            "attachSurface queued size=${width}x$height hasMpv=${mpv != null} " +
                "needsVoRebind=$logNeedsRebind fileLoaded=$fileLoaded",
        )

        // Dispatch ALL native MPVLib surface attachment & VO activation off the Main Thread.
        mpvScope.launch {
            val instance = mpv
            if (instance == null) {
                Log.d(TAG, "attachSurface deferred: mpv not initialized yet")
                return@launch
            }
            attachAndActivateSurfaceOnWorker(instance, surface, width, height)
        }
    }

    private suspend fun attachAndActivateSurfaceOnWorker(
        instance: MPVLib,
        surface: Surface,
        width: Int,
        height: Int,
    ) {
        try {
            if (mpv !== instance) {
                Log.w(TAG, "attachSurface skipped: stale instance")
                return
            }
            if (!surface.isValid) {
                Log.w(TAG, "attachSurface skipped: surface no longer valid")
                return
            }

            val isNewNativeSurface: Boolean
            val isReattach: Boolean
            val voWasActive: Boolean
            val effectiveWidth: Int
            val effectiveHeight: Int
            val hasValidSize: Boolean
            synchronized(surfaceStateLock) {
                if (requestedSurfaceRef?.get() !== surface) {
                    Log.d(TAG, "attachSurface skipped: replaced by newer surface or detached")
                    return
                }
                isNewNativeSurface = !surfaceAttached || nativeAttachedSurfaceRef?.get() !== surface
                voWasActive = voActive
                isReattach = needsVoRebind || !voActive || isNewNativeSurface
                effectiveWidth = if (width > 0) width else (lastSurfaceSize?.first ?: 0)
                effectiveHeight = if (height > 0) height else (lastSurfaceSize?.second ?: 0)
                hasValidSize = effectiveWidth > 0 && effectiveHeight > 0
                if (hasValidSize) {
                    lastSurfaceSize = effectiveWidth to effectiveHeight
                }
            }
            val isMidPlaybackReattach = fileLoaded && isReattach

            // Ensure any active EGL/ANativeWindow context is dropped before binding a new Surface.
            if (isNewNativeSurface && (isMidPlaybackReattach || voWasActive)) {
                Log.d(TAG, "attachSurface setting vo=null before attaching new surface")
                instance.setPropertyString(PROP_VO, VO_NULL)
                synchronized(surfaceStateLock) {
                    if (requestedSurfaceRef?.get() === surface) {
                        voActive = false
                    }
                }
            }

            if (isNewNativeSurface) {
                Log.d(TAG, "attachSurface native attachSurface() size=${width}x$height")
                instance.attachSurface(surface)
                synchronized(surfaceStateLock) {
                    if (requestedSurfaceRef?.get() !== surface) {
                        return
                    }
                    surfaceAttached = true
                    nativeAttachedSurfaceRef = WeakReference(surface)
                    if (!hasValidSize) {
                        voActive = false
                        needsVoRebind = true
                    }
                }
            }

            // Defer vo=gpu activation until surfaceChanged provides a non-zero android-surface-size.
            if (!hasValidSize) {
                synchronized(surfaceStateLock) {
                    if (requestedSurfaceRef?.get() === surface) {
                        voActive = false
                        needsVoRebind = true
                    }
                }
                Log.d(TAG, "attachSurface deferring vo=gpu: waiting for valid android-surface-size")
                return
            }

            Log.d(TAG, "attachSurface android-surface-size=${effectiveWidth}x${effectiveHeight}")
            instance.setPropertyString(
                PROP_ANDROID_SURFACE_SIZE,
                "${effectiveWidth}x${effectiveHeight}",
            )

            // Re-activate vo=gpu only after Surface and android-surface-size are both valid.
            if (isReattach) {
                val hwdec = resolveMpvHwdec(currentDecoderMode)
                Log.d(TAG, "attachSurface activating vo=gpu hwdec=$hwdec reattach=$isMidPlaybackReattach")
                instance.setPropertyString(PROP_HWDEC, hwdec)
                instance.setPropertyString(PROP_VO, VO_GPU)
                synchronized(surfaceStateLock) {
                    if (requestedSurfaceRef?.get() === surface &&
                        nativeAttachedSurfaceRef?.get() === surface
                    ) {
                        voActive = true
                        needsVoRebind = false
                    }
                }
            }

            val pending = pendingMedia
            if (pending != null) {
                pendingMedia = null
                Log.d(TAG, "attachSurface flushing pending loadfile req=${pending.requestId}")
                loadMediaOnWorker(
                    instance = instance,
                    uri = pending.uri,
                    title = pending.title,
                    isStream = pending.isStream,
                    requestId = pending.requestId,
                    expectedGeneration = pending.generation,
                )
            } else if (isMidPlaybackReattach) {
                // Give vo=gpu/EGL a brief window to settle before painting or re-selecting vid.
                refreshVideoOutputAfterReattach(instance, surface)
                syncStateTrigger.tryEmit(Unit)
            } else if (fileLoaded) {
                syncStateTrigger.tryEmit(Unit)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "attachSurface failed", t)
            cancelLoadTimeout()
            synchronized(surfaceStateLock) {
                voActive = false
                needsVoRebind = true
            }
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        appendHwdecHintIfRelevant(
                            "${t.javaClass.simpleName}: ${t.localizedMessage ?: "Gagal mengaitkan permukaan render video."}",
                        ),
                    ),
                    isPlaying = false,
                    isLoading = false,
                    isBuffering = false,
                )
            }
        }
    }

    private suspend fun refreshVideoOutputAfterReattach(
        instance: MPVLib,
        expectedSurface: Surface,
    ) {
        try {
            delay(VO_REBIND_SETTLE_MS)
            if (mpv !== instance || !fileLoaded || !expectedSurface.isValid) return
            val stillBound = synchronized(surfaceStateLock) {
                requestedSurfaceRef?.get() === expectedSurface && voActive && !needsVoRebind
            }
            if (!stillBound) return

            val paused = instance.getPropertyBoolean(PROP_PAUSE) ?: false
            val currentVid = instance.getPropertyString(PROP_VID)
            Log.d(TAG, "reattach frame refresh paused=$paused vid=$currentVid")
            if (currentVid != null && currentVid.isNotBlank() && currentVid != "no") {
                if (paused) {
                    // Single exact zero-offset seek paints the last frame onto the new Surface.
                    instance.command(arrayOf("seek", "0", "relative+exact"))
                } else {
                    // Space out vid=no -> vid=currentVid so libmpv processes the reset cleanly.
                    instance.setPropertyString(PROP_VID, "no")
                    delay(VID_REBIND_DELAY_MS)
                    val stillActive = mpv === instance &&
                        fileLoaded &&
                        expectedSurface.isValid &&
                        synchronized(surfaceStateLock) {
                            requestedSurfaceRef?.get() === expectedSurface && voActive && !needsVoRebind
                        }
                    if (stillActive) {
                        instance.setPropertyString(PROP_VID, currentVid)
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "reattach frame refresh failed: ${t.localizedMessage}")
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val sizeChanged: Boolean
        synchronized(surfaceStateLock) {
            sizeChanged = lastSurfaceSize != (width to height)
            lastSurfaceSize = width to height
        }

        mpvScope.launch {
            val instance = mpv ?: return@launch
            val needsActivate: Boolean
            val waitingSurface: Surface?
            synchronized(surfaceStateLock) {
                needsActivate = !surfaceAttached || !voActive || needsVoRebind
                waitingSurface = requestedSurfaceRef?.get()
            }
            if (needsActivate) {
                if (waitingSurface != null && waitingSurface.isValid) {
                    Log.d(TAG, "onSurfaceChanged activating surface/vo size=${width}x$height")
                    attachAndActivateSurfaceOnWorker(instance, waitingSurface, width, height)
                }
                return@launch
            }
            if (!sizeChanged) return@launch
            try {
                Log.d(TAG, "onSurfaceChanged android-surface-size=${width}x$height")
                instance.setPropertyString(PROP_ANDROID_SURFACE_SIZE, "${width}x${height}")
            } catch (_: Throwable) {
                // Ignore transient surface resize errors
            }
        }
    }

    override fun detachSurface(surface: Surface?) {
        val wasAttached: Boolean
        val wasVoActive: Boolean
        val shouldMarkRebind: Boolean
        val detachSeq: Long
        synchronized(surfaceStateLock) {
            val currentRequested = requestedSurfaceRef?.get()
            // Only detach if the destroyed Surface matches the currently requested active Surface.
            if (surface != null && currentRequested != null && currentRequested !== surface) {
                Log.d(TAG, "detachSurface ignored: non-active surface destroyed")
                return
            }
            wasAttached = surfaceAttached
            wasVoActive = voActive
            shouldMarkRebind = wasAttached || wasVoActive || fileLoaded
            detachSeq = ++surfaceLifecycleSeq
            requestedSurfaceRef = null
            nativeAttachedSurfaceRef = null
            lastSurfaceSize = null
            surfaceAttached = false
            voActive = false
            if (shouldMarkRebind) {
                needsVoRebind = true
            }
        }

        Log.d(
            TAG,
            "detachSurface active wasAttached=$wasAttached wasVoActive=$wasVoActive fileLoaded=$fileLoaded",
        )
        if (!wasAttached && !wasVoActive) return

        val instance = mpv ?: return

        // Switch vo=null BEFORE native detachSurface() using a bounded worker wait so vo=gpu
        // releases the EGL/ANativeWindow cleanly without risking a Main Thread ANR.
        val isWorkerThread = Thread.currentThread().name == WORKER_THREAD_NAME
        if (isWorkerThread) {
            try {
                Log.d(TAG, "detachSurface setting vo=null inline on worker")
                instance.setPropertyString(PROP_VO, VO_NULL)
            } catch (t: Throwable) {
                Log.w(TAG, "detachSurface vo=null failed: ${t.localizedMessage}")
            }
        } else {
            val voNullDone = CountDownLatch(1)
            mpvScope.launch {
                try {
                    val current = mpv
                    val isCurrentDetach = synchronized(surfaceStateLock) {
                        current === instance && surfaceLifecycleSeq == detachSeq
                    }
                    if (isCurrentDetach) {
                        Log.d(TAG, "detachSurface setting vo=null before native detach")
                        current?.setPropertyString(PROP_VO, VO_NULL)
                    } else {
                        Log.d(TAG, "detachSurface late vo=null skipped (superseded seq=$detachSeq)")
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "detachSurface vo=null failed: ${t.localizedMessage}")
                } finally {
                    voNullDone.countDown()
                }
            }
            try {
                if (!voNullDone.await(VO_NULL_WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                    Log.w(TAG, "detachSurface vo=null wait timed out after ${VO_NULL_WAIT_TIMEOUT_MS}ms; proceeding to detachSurface()")
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        if (wasAttached) {
            try {
                Log.d(TAG, "detachSurface native detachSurface()")
                instance.detachSurface()
            } catch (t: Throwable) {
                Log.w(TAG, "detachSurface native call failed: ${t.localizedMessage}")
            }
        }
    }

    override fun loadMedia(uri: Uri, title: String, isStream: Boolean) {
        fileLoaded = false
        val requestId = loadRequestId.incrementAndGet()
        val generation = engineGeneration.get()
        Log.d(TAG, "loadMedia req=$requestId gen=$generation scheme=${uri.scheme} isStream=$isStream")
        _state.update {
            it.copy(
                status = PlayerStatus.Loading,
                mediaUri = uri,
                mediaTitle = title,
                isStream = isStream,
                positionSeconds = 0.0,
                durationSeconds = 0.0,
                bufferedSeconds = 0.0,
                videoWidth = 0,
                videoHeight = 0,
                playbackSpeed = DEFAULT_SPEED,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                selectedAudioTrackId = null,
                selectedSubtitleTrackId = null,
                isLoading = true,
                isBuffering = true,
            )
        }

        pendingMedia = PendingMedia(
            uri = uri,
            title = title,
            isStream = isStream,
            requestId = requestId,
            generation = generation,
        )
        scheduleLoadTimeout(requestId = requestId, isStream = isStream)

        mpvScope.launch {
            val instance = mpv
            if (instance == null) {
                Log.d(TAG, "loadMedia req=$requestId deferred: mpv is null (kept pending)")
                return@launch
            }
            if (engineGeneration.get() != generation) {
                Log.w(TAG, "loadMedia req=$requestId skipped: stale gen=$generation currentGen=${engineGeneration.get()}")
                return@launch
            }
            val readyForLoad: Boolean
            val waitingSurface: Surface?
            val waitingSize: Pair<Int, Int>?
            synchronized(surfaceStateLock) {
                readyForLoad = surfaceAttached && voActive
                waitingSurface = requestedSurfaceRef?.get()
                waitingSize = lastSurfaceSize
            }
            if (!readyForLoad) {
                if (waitingSurface != null && waitingSurface.isValid) {
                    Log.d(TAG, "loadMedia req=$requestId activating surface/vo first")
                    attachAndActivateSurfaceOnWorker(
                        instance = instance,
                        surface = waitingSurface,
                        width = waitingSize?.first ?: 0,
                        height = waitingSize?.second ?: 0,
                    )
                } else {
                    Log.d(TAG, "loadMedia req=$requestId deferred: surface or vo not ready")
                }
                return@launch
            }
            val pending = pendingMedia
            if (pending == null) {
                Log.d(TAG, "loadMedia req=$requestId skipped: pending already consumed")
                return@launch
            }
            pendingMedia = null
            loadMediaOnWorker(
                instance = instance,
                uri = pending.uri,
                title = pending.title,
                isStream = pending.isStream,
                requestId = pending.requestId,
                expectedGeneration = pending.generation,
            )
        }
    }

    private fun scheduleLoadTimeout(requestId: Long, isStream: Boolean) {
        cancelLoadTimeout()
        val timeoutMs = if (isStream) STREAM_LOAD_TIMEOUT_MS else LOCAL_LOAD_TIMEOUT_MS
        loadTimeoutJob = timeoutScope.launch {
            delay(timeoutMs)
            if (loadRequestId.get() != requestId || fileLoaded) return@launch
            val current = _state.value
            if (current.status !is PlayerStatus.Loading && !current.isLoading) return@launch

            Log.e(TAG, "load timeout req=$requestId isStream=$isStream timeoutMs=$timeoutMs lastErr=$lastNativeError")
            val baseMessage = if (isStream) {
                "Stream terlalu lama merespons (timeout 20 detik). Periksa koneksi internet, URL stream, atau coba mode SW."
            } else {
                "Video terlalu lama dimuat (timeout 10 detik). File mungkin rusak, format tidak didukung, atau decoder HW+ gagal memulai."
            }
            _state.update {
                if (loadRequestId.get() != requestId || fileLoaded) {
                    it
                } else {
                    it.copy(
                        status = PlayerStatus.Error(baseMessage),
                        isPlaying = false,
                        isLoading = false,
                        isBuffering = false,
                    )
                }
            }
            mpvScope.launch {
                if (loadRequestId.get() != requestId || fileLoaded) return@launch
                try {
                    mpv?.command(arrayOf("stop"))
                } catch (_: Throwable) {
                    // Best-effort stop so a timed-out file cannot start playing behind the error overlay
                }
            }
        }
    }

    private fun cancelLoadTimeout() {
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
    }

    private fun appendHwdecHintIfRelevant(message: String): String {
        return if (currentDecoderMode == DecoderMode.AUTO_HW &&
            !message.contains("Mode SW", ignoreCase = true)
        ) {
            "$message\n\nJika mode HW+ (mediacodec-copy) gagal memulai decoding, ketuk \"Coba Mode SW\"."
        } else {
            message
        }
    }

    private fun loadMediaOnWorker(
        instance: MPVLib,
        uri: Uri,
        title: String,
        isStream: Boolean,
        requestId: Long,
        expectedGeneration: Int,
    ) {
        var detachedFd: Int? = null
        try {
            if (engineGeneration.get() != expectedGeneration || mpv !== instance) {
                Log.w(TAG, "loadfile skipped: stale gen=$expectedGeneration currentGen=${engineGeneration.get()}")
                return
            }
            if (loadRequestId.get() != requestId) {
                Log.d(TAG, "loadfile skipped: superseded req=$requestId latest=${loadRequestId.get()}")
                return
            }
            fileLoaded = false
            lastNativeError = null
            val hwdec = resolveMpvHwdec(currentDecoderMode)
            instance.setPropertyString(PROP_HWDEC, hwdec)
            instance.setPropertyDouble(PROP_SPEED, DEFAULT_SPEED)
            instance.setPropertyBoolean(PROP_PAUSE, false)

            val resolved = resolvePlayableTarget(uri)
            if (resolved is ResolveResult.Failure) {
                Log.e(TAG, "loadfile aborted: openFd failed req=$requestId reason=${resolved.reason}")
                cancelLoadTimeout()
                _state.update {
                    it.copy(
                        status = PlayerStatus.Error(resolved.reason),
                        isPlaying = false,
                        isLoading = false,
                        isBuffering = false,
                    )
                }
                return
            }
            val target = resolved as ResolveResult.Success
            detachedFd = target.detachedFd
            applyHttpHeadersSafely(
                instance = instance,
                isHttpStream = target.isHttpStream,
                headers = target.httpHeaders,
            )
            val safeLogTarget = if (target.isHttpStream) {
                val parsedLogUri = runCatching { Uri.parse(target.path) }.getOrNull()
                "${parsedLogUri?.scheme ?: "http"}://${parsedLogUri?.host ?: "?"} (headers=${target.httpHeaders.keys})"
            } else {
                target.path
            }
            Log.d(TAG, "loadfile cmd req=$requestId hwdec=$hwdec isStream=$isStream target=$safeLogTarget")
            instance.command(arrayOf("loadfile", target.path, "replace"))
            // Ownership transferred to libmpv via fdclose://
            detachedFd = null
            Log.d(TAG, "loadfile accepted req=$requestId")

            _state.update { current ->
                // Do not overwrite an early Error/Ended event or a newer load request.
                if (loadRequestId.get() != requestId ||
                    current.status is PlayerStatus.Error ||
                    current.status is PlayerStatus.Ended
                ) {
                    current
                } else {
                    current.copy(
                        mediaUri = uri,
                        mediaTitle = title,
                        isStream = isStream,
                        status = if (fileLoaded) PlayerStatus.Ready else PlayerStatus.Loading,
                        isPlaying = true,
                        isLoading = !fileLoaded,
                        playbackSpeed = DEFAULT_SPEED,
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "loadfile failed req=$requestId", t)
            cancelLoadTimeout()
            if (detachedFd != null) {
                try {
                    ParcelFileDescriptor.adoptFd(detachedFd).close()
                    Log.d(TAG, "loadfile cleaned up detached fd=$detachedFd")
                } catch (_: Throwable) {
                    // Best-effort FD cleanup when libmpv did not take ownership
                }
            }
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        appendHwdecHintIfRelevant(
                            "${t.javaClass.simpleName}: ${t.localizedMessage ?: "Gagal memuat media ke libmpv."}",
                        ),
                    ),
                    isPlaying = false,
                    isLoading = false,
                    isBuffering = false,
                )
            }
        }
    }

    private sealed class ResolveResult {
        data class Success(
            val path: String,
            val detachedFd: Int? = null,
            val httpHeaders: Map<String, String> = emptyMap(),
            val isHttpStream: Boolean = false,
        ) : ResolveResult()

        data class Failure(val reason: String) : ResolveResult()
    }

    private fun resolvePlayableTarget(uri: Uri): ResolveResult {
        val scheme = uri.scheme?.lowercase()?.trim()
        return when (scheme) {
            "http", "https" -> resolveHttpStreamTarget(uri)

            "content" -> {
                val context = appContext
                    ?: return ResolveResult.Failure("Context aplikasi belum tersedia untuk membuka file.")
                try {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        ?: return ResolveResult.Failure(
                            "ContentResolver mengembalikan FileDescriptor kosong untuk file ini.",
                        )
                    val fd = pfd.detachFd()
                    Log.d(TAG, "openFd ok authority=${uri.authority} fd=$fd -> fdclose://$fd")
                    // libmpv takes ownership of the detached FD via fdclose:// and closes it when done.
                    ResolveResult.Success(path = "fdclose://$fd", detachedFd = fd)
                } catch (e: IOException) {
                    Log.e(TAG, "openFd IOException authority=${uri.authority}", e)
                    ResolveResult.Failure(
                        "File video tidak dapat dibuka (${e.javaClass.simpleName}: ${e.localizedMessage ?: "file hilang atau rusak"}).",
                    )
                } catch (e: SecurityException) {
                    Log.e(TAG, "openFd SecurityException authority=${uri.authority}", e)
                    ResolveResult.Failure(
                        "Izin akses file ditolak atau kedaluwarsa (${e.localizedMessage ?: "SecurityException"}).",
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "openFd unexpected error authority=${uri.authority}", t)
                    ResolveResult.Failure(
                        "Gagal membuka file (${t.javaClass.simpleName}: ${t.localizedMessage ?: "kesalahan tidak diketahui"}).",
                    )
                }
            }

            "file" -> {
                val path = uri.path ?: uri.toString()
                Log.d(TAG, "openFd skipped: file URI")
                ResolveResult.Success(path = path)
            }

            else -> {
                Log.w(TAG, "resolvePlayableTarget unsupported scheme=${scheme ?: "null"}")
                ResolveResult.Failure(
                    "Skema URI tidak didukung: ${scheme?.ifBlank { "kosong" } ?: "kosong"}.",
                )
            }
        }
    }

    /**
     * Dedicated HTTP/HTTPS resolver for IPTV streams. Never touches ContentResolver.
     * Separates optional VLC/Kodi-style pipe suffix (`|User-Agent=...&Referer=...`)
     * from the base URL so libmpv receives a clean URL plus sanitized headers.
     */
    private fun resolveHttpStreamTarget(uri: Uri): ResolveResult {
        val raw = uri.toString().trim()
        if (raw.isEmpty()) {
            return ResolveResult.Failure("URL stream kosong.")
        }
        val pipeIndex = raw.indexOf('|')
        val baseUrl = (if (pipeIndex >= 0) raw.substring(0, pipeIndex) else raw)
            .trim()
            .replace(" ", "%20")
        val headerPart = if (pipeIndex >= 0) raw.substring(pipeIndex + 1).trim() else ""

        if (baseUrl.isEmpty()) {
            return ResolveResult.Failure("URL stream tidak valid (bagian URL kosong).")
        }
        val parsedHost = runCatching { URI(baseUrl).host }.getOrNull()
            ?: runCatching { Uri.parse(baseUrl).host }.getOrNull()
        if (parsedHost.isNullOrBlank()) {
            Log.w(TAG, "resolveHttpStreamTarget invalid host for scheme=${uri.scheme}")
            return ResolveResult.Failure("URL stream tidak valid: nama host tidak ditemukan.")
        }

        val headers = if (headerPart.isNotEmpty()) parsePipeHeaders(headerPart) else emptyMap()
        Log.d(
            TAG,
            "openFd skipped: network scheme=${uri.scheme?.lowercase()} host=$parsedHost headers=${headers.keys}",
        )
        return ResolveResult.Success(
            path = baseUrl,
            detachedFd = null,
            httpHeaders = headers,
            isHttpStream = true,
        )
    }

    private fun parsePipeHeaders(headerSuffix: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        headerSuffix.split('&', ';').forEach { entry ->
            val eqIndex = entry.indexOf('=')
            if (eqIndex <= 0) return@forEach
            val rawKey = entry.substring(0, eqIndex).trim()
            val rawVal = entry.substring(eqIndex + 1).trim()
            if (rawKey.isEmpty() || rawVal.isEmpty()) return@forEach
            val decodedVal = runCatching { URLDecoder.decode(rawVal, "UTF-8") }
                .getOrDefault(rawVal)
            val safeKey = sanitizeHeaderToken(rawKey)
            val safeVal = sanitizeHeaderToken(decodedVal)
            if (safeKey.isNotEmpty() && safeVal.isNotEmpty()) {
                result[safeKey] = safeVal
            }
        }
        return result
    }

    private fun sanitizeHeaderToken(value: String): String {
        return value
            .replace("\r", "")
            .replace("\n", "")
            .trim()
    }

    private fun applyHttpHeadersSafely(
        instance: MPVLib,
        isHttpStream: Boolean,
        headers: Map<String, String>,
    ) {
        var userAgent = DEFAULT_USER_AGENT
        var referrer = ""
        val extraFields = mutableListOf<String>()

        if (isHttpStream && headers.isNotEmpty()) {
            headers.forEach { (key, value) ->
                when (key.lowercase()) {
                    "user-agent", "user_agent" -> userAgent = value
                    "referer", "referrer" -> referrer = value
                    else -> extraFields.add("$key: $value")
                }
            }
        }

        // Apply each network property independently so an unsupported property never crashes playback.
        try {
            instance.setPropertyString(PROP_USER_AGENT, userAgent)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to set $PROP_USER_AGENT: ${t.localizedMessage}")
        }
        try {
            instance.setPropertyString(PROP_REFERRER, referrer)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to set $PROP_REFERRER: ${t.localizedMessage}")
        }
        try {
            instance.setPropertyString(PROP_HTTP_HEADER_FIELDS, "")
            extraFields.forEach { field ->
                instance.command(arrayOf("change-list", PROP_HTTP_HEADER_FIELDS, "append", field))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to apply $PROP_HTTP_HEADER_FIELDS: ${t.localizedMessage}")
        }
    }

    override fun play() {
        _state.update { it.copy(isPlaying = true) }
        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                if (_state.value.status is PlayerStatus.Ended) {
                    instance.command(arrayOf("seek", "0", "absolute"))
                }
                instance.setPropertyBoolean(PROP_PAUSE, false)
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun pause() {
        _state.update { it.copy(isPlaying = false) }
        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyBoolean(PROP_PAUSE, true)
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun seekBy(deltaSeconds: Double) {
        val duration = _state.value.durationSeconds
        val estimated = (_state.value.positionSeconds + deltaSeconds).let { pos ->
            if (duration > 0.0) pos.coerceIn(0.0, duration) else pos.coerceAtLeast(0.0)
        }
        _state.update { it.copy(positionSeconds = estimated) }

        mpvScope.launch {
            val instance = mpv ?: return@launch
            if (!fileLoaded) return@launch
            try {
                instance.command(arrayOf("seek", deltaSeconds.toString(), "relative"))
            } catch (_: Throwable) {
                // Ignore transient seek errors
            }
        }
    }

    override fun seekTo(positionSeconds: Double) {
        val duration = _state.value.durationSeconds
        val clamped = if (duration > 0.0) {
            positionSeconds.coerceIn(0.0, duration)
        } else {
            positionSeconds.coerceAtLeast(0.0)
        }
        _state.update {
            it.copy(
                positionSeconds = clamped,
                status = if (it.status is PlayerStatus.Ended) PlayerStatus.Ready else it.status,
            )
        }

        mpvScope.launch {
            val instance = mpv ?: return@launch
            if (!fileLoaded) return@launch
            try {
                instance.command(arrayOf("seek", clamped.toString(), "absolute"))
            } catch (_: Throwable) {
                // Ignore transient seek errors
            }
        }
    }

    override fun setDecoderMode(mode: DecoderMode) {
        val prev = currentDecoderMode
        currentDecoderMode = mode
        val resolved = resolveMpvHwdec(mode)
        _state.update {
            it.copy(
                decoderMode = mode,
                activeHwdec = resolved,
            )
        }
        if (prev == mode && !initialized) return

        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyString(PROP_HWDEC, resolved)
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun toggleDecoderMode() {
        val next = if (_state.value.decoderMode == DecoderMode.AUTO_HW) {
            DecoderMode.SOFTWARE
        } else {
            DecoderMode.AUTO_HW
        }
        setDecoderMode(next)
    }

    override fun setPlaybackSpeed(speed: Double) {
        val clamped = speed.coerceIn(0.25, 4.0)
        _state.update { it.copy(playbackSpeed = clamped) }

        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyDouble(PROP_SPEED, clamped)
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun setVideoScaleMode(mode: VideoScaleMode) {
        currentScaleMode = mode
        _state.update { it.copy(videoScaleMode = mode) }

        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyDouble(PROP_PANSCAN, mode.panscan)
                instance.setPropertyString(PROP_KEEPASPECT, if (mode.keepAspect) "yes" else "no")
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun applySubtitleStyle(style: SubtitleStyleSettings) {
        if (currentSubtitleStyle == style && !initialized) return
        currentSubtitleStyle = style

        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyString(PROP_SUB_BACK_COLOR, style.mpvSubBackColor)
                instance.setPropertyString(PROP_SUB_ASS_OVERRIDE, style.mpvAssOverride)
                instance.setPropertyString(
                    PROP_SUB_BORDER_STYLE,
                    if (style.hasVisibleBackground) BORDER_STYLE_BOX else BORDER_STYLE_OUTLINE,
                )
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun syncPlaybackState() {
        if (!fileLoaded) return
        syncStateTrigger.tryEmit(Unit)
    }

    private fun syncPlaybackStateOnWorker(instance: MPVLib) {
        if (!fileLoaded) return
        try {
            val paused = instance.getPropertyBoolean(PROP_PAUSE)
            val timePos = instance.getPropertyDouble(PROP_TIME_POS)
            val duration = instance.getPropertyDouble(PROP_DURATION)
            val speed = instance.getPropertyDouble(PROP_SPEED)
            val hwdec = instance.getPropertyString(PROP_HWDEC_CURRENT)

            _state.update { current ->
                current.copy(
                    isPlaying = paused?.let { !it } ?: current.isPlaying,
                    positionSeconds = timePos?.coerceAtLeast(0.0) ?: current.positionSeconds,
                    durationSeconds = duration?.coerceAtLeast(0.0) ?: current.durationSeconds,
                    playbackSpeed = speed?.coerceIn(0.25, 4.0) ?: current.playbackSpeed,
                    activeHwdec = hwdec?.takeIf { it.isNotBlank() } ?: current.activeHwdec,
                )
            }
        } catch (_: Throwable) {
            // Ignore transient property query errors
        }
    }

    override fun refreshTracks() {
        if (!fileLoaded) return
        trackRefreshTrigger.tryEmit(Unit)
    }

    private fun refreshTracksOnWorker(instance: MPVLib) {
        if (!fileLoaded) return
        try {
            // Single JSON read avoids libmpv "property unavailable" errors on optional fields.
            val rawJson = instance.getPropertyString(PROP_TRACK_LIST) ?: return
            val trackArray = JSONArray(rawJson)
            val audio = mutableListOf<MediaTrack>()
            val subs = mutableListOf<MediaTrack>()
            var selectedAudioId: Int? = null
            var selectedSubId: Int? = null

            for (i in 0 until trackArray.length()) {
                val obj = trackArray.optJSONObject(i) ?: continue
                val typeStr = obj.optString("type", "")
                if (typeStr != "audio" && typeStr != "sub") continue
                val id = obj.optInt("id", -1)
                if (id < 0) continue

                val title = obj.optString("title", "")
                val lang = obj.optString("lang", "")
                val codec = obj.optString("codec", "")
                val selected = obj.optBoolean("selected", false)
                val isDefault = obj.optBoolean("default", false)
                val isExternal = obj.optBoolean("external", false)

                when (typeStr) {
                    "audio" -> {
                        if (selected) selectedAudioId = id
                        audio.add(
                            MediaTrack(
                                id = id,
                                type = TrackType.AUDIO,
                                title = title,
                                lang = lang,
                                codec = codec,
                                selected = selected,
                                isDefault = isDefault,
                                isExternal = isExternal,
                            ),
                        )
                    }

                    "sub" -> {
                        if (selected) selectedSubId = id
                        subs.add(
                            MediaTrack(
                                id = id,
                                type = TrackType.SUBTITLE,
                                title = title,
                                lang = lang,
                                codec = codec,
                                selected = selected,
                                isDefault = isDefault,
                                isExternal = isExternal,
                            ),
                        )
                    }
                }
            }

            _state.update {
                it.copy(
                    audioTracks = audio,
                    subtitleTracks = subs,
                    selectedAudioTrackId = selectedAudioId,
                    selectedSubtitleTrackId = selectedSubId,
                )
            }
        } catch (_: Throwable) {
            // Ignore if tracks are transiently unavailable during file swap
        }
    }

    override fun selectAudioTrack(trackId: Int) {
        _state.update { current ->
            current.copy(
                selectedAudioTrackId = trackId,
                audioTracks = current.audioTracks.map { it.copy(selected = it.id == trackId) },
            )
        }
        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyString(PROP_AID, trackId.toString())
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun selectSubtitleTrack(trackId: Int?) {
        _state.update { current ->
            current.copy(
                selectedSubtitleTrackId = trackId,
                subtitleTracks = current.subtitleTracks.map { it.copy(selected = it.id == trackId) },
            )
        }
        mpvScope.launch {
            val instance = mpv ?: return@launch
            try {
                instance.setPropertyString(PROP_SID, trackId?.toString() ?: "no")
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun release() {
        val newGen = engineGeneration.incrementAndGet()
        activeInitGeneration.set(-1)
        loadRequestId.incrementAndGet()
        cancelLoadTimeout()
        Log.d(TAG, "release newGen=$newGen hasMpv=${mpv != null}")
        val instance = mpv
        mpv = null
        initialized = false
        fileLoaded = false
        pendingMedia = null
        val wasAttached: Boolean
        synchronized(surfaceStateLock) {
            surfaceLifecycleSeq++
            requestedSurfaceRef = null
            nativeAttachedSurfaceRef = null
            lastSurfaceSize = null
            wasAttached = surfaceAttached
            surfaceAttached = false
            voActive = false
            needsVoRebind = false
        }

        currentScaleMode = VideoScaleMode.FIT
        // Reset exposed UI state immediately so switching between Stream and Local leaves zero stale data
        _state.value = PlayerState(
            decoderMode = currentDecoderMode,
            activeHwdec = resolveMpvHwdec(currentDecoderMode),
            videoScaleMode = VideoScaleMode.FIT,
        )

        if (instance == null) return

        // Detach observers immediately on caller side without holding any lock
        try {
            instance.removeObserver(eventObserver)
            instance.removeLogObserver(logObserver)
        } catch (_: Throwable) {
            // Ignore teardown errors
        }

        // Release surface and native instance strictly on single-threaded mpv worker
        // so Main Thread never blocks and subsequent init() runs FIFO after destroy().
        mpvScope.launch {
            try {
                if (wasAttached) {
                    instance.setPropertyString("vo", "null")
                    instance.detachSurface()
                }
            } catch (_: Throwable) {
                // Ignore teardown failures
            }
            try {
                instance.destroy()
                Log.d(TAG, "release destroy() done gen=${newGen - 1}")
            } catch (_: Throwable) {
                // Ignore teardown failures
            }
        }
    }

    companion object {
        private const val TAG = "MpvPlayerEngine"
        private const val WORKER_THREAD_NAME = "raihanex-mpv-worker"
        private const val DEFAULT_SPEED = 1.0
        private const val TRACK_REFRESH_DEBOUNCE_MS = 180L
        private const val TRACK_REFRESH_MIN_INTERVAL_MS = 250L
        private const val SYNC_STATE_DEBOUNCE_MS = 120L
        private const val SYNC_STATE_MIN_INTERVAL_MS = 250L
        private const val LOCAL_LOAD_TIMEOUT_MS = 10_000L
        private const val STREAM_LOAD_TIMEOUT_MS = 20_000L
        private const val VO_NULL_WAIT_TIMEOUT_MS = 250L
        private const val VO_REBIND_SETTLE_MS = 120L
        private const val VID_REBIND_DELAY_MS = 40L

        private const val PROP_PAUSE = "pause"
        private const val PROP_PAUSED_FOR_CACHE = "paused-for-cache"
        private const val PROP_TIME_POS = "time-pos"
        private const val PROP_DURATION = "duration"
        private const val PROP_DEMUXER_CACHE_TIME = "demuxer-cache-time"
        private const val PROP_SPEED = "speed"
        private const val PROP_VIDEO_WIDTH = "video-params/w"
        private const val PROP_VIDEO_HEIGHT = "video-params/h"
        private const val PROP_HWDEC = "hwdec"
        private const val PROP_HWDEC_CURRENT = "hwdec-current"
        private const val PROP_TRACK_LIST = "track-list"
        private const val PROP_TRACK_LIST_COUNT = "track-list/count"
        private const val PROP_VO = "vo"
        private const val VO_NULL = "null"
        private const val VO_GPU = "gpu"
        private const val PROP_ANDROID_SURFACE_SIZE = "android-surface-size"
        private const val PROP_VID = "vid"
        private const val PROP_AID = "aid"
        private const val PROP_SID = "sid"
        private const val PROP_SUB_BACK_COLOR = "sub-back-color"
        private const val PROP_SUB_ASS_OVERRIDE = "sub-ass-override"
        private const val PROP_SUB_BORDER_STYLE = "sub-border-style"
        private const val PROP_USER_AGENT = "user-agent"
        private const val PROP_REFERRER = "referrer"
        private const val PROP_HTTP_HEADER_FIELDS = "http-header-fields"
        private const val PROP_PANSCAN = "panscan"
        private const val PROP_KEEPASPECT = "keepaspect"
        private const val DEFAULT_USER_AGENT = "RAIHANEX-Player/1.0"
        private const val BORDER_STYLE_BOX = "opaque-box"
        private const val BORDER_STYLE_OUTLINE = "outline-and-shadow"
    }
}
