package com.example.core.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.Surface
import com.example.core.data.DecoderMode
import com.example.core.data.SubtitleStyleSettings
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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
        Thread(runnable, "raihanex-mpv-worker").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val mpvScope = CoroutineScope(SupervisorJob() + mpvDispatcher)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var mpv: MPVLib? = null

    @Volatile
    private var initialized = false

    private val initInProgress = AtomicBoolean(false)
    private val engineGeneration = AtomicInteger(0)

    @Volatile
    private var fileLoaded = false

    @Volatile
    private var surfaceAttached = false

    @Volatile
    private var attachedSurfaceRef: WeakReference<Surface>? = null

    @Volatile
    private var voActive = false

    @Volatile
    private var lastSurfaceSize: Pair<Int, Int>? = null

    private data class PendingMedia(
        val uri: Uri,
        val title: String,
        val isStream: Boolean,
    )

    @Volatile
    private var pendingMedia: PendingMedia? = null

    @Volatile
    private var lastNativeError: String? = null

    @Volatile
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO_HW

    @Volatile
    private var currentSubtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings()

    private val lastSyncTimestampMs = AtomicLong(0L)
    private val lastTrackRefreshTimestampMs = AtomicLong(0L)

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
                    fileLoaded = false
                    lastNativeError = null
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Loading,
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
                    fileLoaded = true
                    _state.update {
                        it.copy(status = PlayerStatus.Ready, isBuffering = false)
                    }
                    trackRefreshTrigger.tryEmit(Unit)
                    syncStateTrigger.tryEmit(Unit)
                }

                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    _state.update {
                        it.copy(
                            status = if (it.status is PlayerStatus.Error) it.status else PlayerStatus.Ready,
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
            fileLoaded = false
            when (reason) {
                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF -> {
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Ended,
                            isPlaying = false,
                            isBuffering = false,
                            playbackSpeed = DEFAULT_SPEED,
                            positionSeconds = it.durationSeconds.takeIf { d -> d > 0.0 } ?: it.positionSeconds,
                        )
                    }
                }

                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> {
                    val detail = lastNativeError?.takeIf { it.isNotBlank() }
                        ?: "Format atau sumber video tidak dapat didekode oleh libmpv (kode $error)."
                    _state.update {
                        it.copy(
                            status = PlayerStatus.Error(detail),
                            isPlaying = false,
                            isBuffering = false,
                            playbackSpeed = DEFAULT_SPEED,
                        )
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
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR && text.isNotBlank()) {
                lastNativeError = text.trim()
            }
        }
    }

    override fun init(context: Context, defaultDecoderMode: DecoderMode) {
        val applicationContext = context.applicationContext
        appContext = applicationContext
        currentDecoderMode = defaultDecoderMode

        if (initialized || !initInProgress.compareAndSet(false, true)) {
            return
        }

        val targetGeneration = engineGeneration.get()
        mpvScope.launch {
            try {
                initOnWorker(applicationContext, defaultDecoderMode, targetGeneration)
            } finally {
                initInProgress.set(false)
            }
        }
    }

    private fun initOnWorker(
        applicationContext: Context,
        defaultDecoderMode: DecoderMode,
        targetGeneration: Int,
    ) {
        if (initialized && mpv != null) return
        if (engineGeneration.get() != targetGeneration) return

        var createdInstance: MPVLib? = null
        try {
            val instance = MPVLib.create(applicationContext)
                ?: throw IllegalStateException("Gagal membuat instance native libmpv.")
            createdInstance = instance
            configureOptions(instance, defaultDecoderMode)
            instance.init()

            // Abort cleanly if release() ran while init() was in progress to avoid leaking native memory
            if (engineGeneration.get() != targetGeneration) {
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
            voActive = false
            _state.update {
                it.copy(
                    status = if (it.status is PlayerStatus.Error) PlayerStatus.Idle else it.status,
                    decoderMode = defaultDecoderMode,
                    activeHwdec = resolveMpvHwdec(defaultDecoderMode),
                    playbackSpeed = DEFAULT_SPEED,
                )
            }

            // If a Surface arrived before init finished, attach & configure VO now on worker thread
            val surface = attachedSurfaceRef?.get()
            if (surface != null && surface.isValid) {
                val size = lastSurfaceSize
                attachAndActivateSurfaceOnWorker(instance, surface, size?.first ?: 0, size?.second ?: 0)
            }
        } catch (t: Throwable) {
            if (createdInstance != null && mpv !== createdInstance) {
                try {
                    createdInstance.destroy()
                } catch (_: Throwable) {
                    // Ignore cleanup errors
                }
            }
            mpv = null
            initialized = false
            voActive = false
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        t.localizedMessage
                            ?: "Library native libmpv tidak tersedia pada perangkat ini (membutuhkan ABI arm64-v8a).",
                    ),
                    isPlaying = false,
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
        instance.setOptionString("force-window", "no")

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
        instance.requestLogMessages("error")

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
        if (!surface.isValid) return

        val existing = attachedSurfaceRef?.get()
        if (existing === surface && surfaceAttached) {
            if (width > 0 && height > 0) {
                onSurfaceChanged(width, height)
            }
            return
        }

        attachedSurfaceRef = WeakReference(surface)
        if (width > 0 && height > 0) {
            lastSurfaceSize = width to height
        }

        // Dispatch ALL native MPVLib surface attachment & VO activation off the Main Thread
        mpvScope.launch {
            val instance = mpv ?: return@launch
            if (!surface.isValid) return@launch
            // Ensure this is still the latest requested surface
            if (attachedSurfaceRef?.get() !== surface) return@launch
            attachAndActivateSurfaceOnWorker(instance, surface, width, height)
        }
    }

    private fun attachAndActivateSurfaceOnWorker(
        instance: MPVLib,
        surface: Surface,
        width: Int,
        height: Int,
    ) {
        try {
            val isSameSurface = surfaceAttached && attachedSurfaceRef?.get() === surface && voActive
            if (!isSameSurface) {
                instance.attachSurface(surface)
                surfaceAttached = true
            }

            if (width > 0 && height > 0) {
                lastSurfaceSize = width to height
                instance.setPropertyString("android-surface-size", "${width}x${height}")
            }

            // Activate vo=gpu only once per attach lifecycle (avoid forcing synchronous re-init)
            if (!voActive) {
                instance.setPropertyString(PROP_HWDEC, resolveMpvHwdec(currentDecoderMode))
                instance.setPropertyString("vo", "gpu")
                voActive = true
            }

            val pending = pendingMedia
            if (pending != null) {
                pendingMedia = null
                loadMediaOnWorker(instance, pending.uri, pending.title, pending.isStream)
            } else if (fileLoaded) {
                syncStateTrigger.tryEmit(Unit)
            }
        } catch (t: Throwable) {
            voActive = false
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        t.localizedMessage ?: "Gagal mengaitkan permukaan render video.",
                    ),
                )
            }
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (lastSurfaceSize == (width to height)) return
        lastSurfaceSize = width to height

        mpvScope.launch {
            val instance = mpv ?: return@launch
            if (!surfaceAttached) return@launch
            try {
                instance.setPropertyString("android-surface-size", "${width}x${height}")
            } catch (_: Throwable) {
                // Ignore transient surface resize errors
            }
        }
    }

    override fun detachSurface(surface: Surface?) {
        val currentSurface = attachedSurfaceRef?.get()
        // Only detach if the destroyed Surface matches the currently active Surface
        if (surface != null && currentSurface != null && currentSurface !== surface) {
            return
        }

        attachedSurfaceRef = null
        lastSurfaceSize = null
        val wasAttached = surfaceAttached
        surfaceAttached = false
        voActive = false

        if (!wasAttached) return

        // Keep native detachSurface() synchronous inside surfaceDestroyed so libmpv never
        // writes to a Surface after Android releases it, while moving vo=null off Main Thread.
        val instance = mpv ?: return
        try {
            instance.detachSurface()
        } catch (_: Throwable) {
            // Surface may already be released
        }
        mpvScope.launch {
            val current = mpv ?: return@launch
            if (!surfaceAttached && attachedSurfaceRef?.get() == null) {
                try {
                    current.setPropertyString("vo", "null")
                } catch (_: Throwable) {
                    // Ignore if shutting down
                }
            }
        }
    }

    override fun loadMedia(uri: Uri, title: String, isStream: Boolean) {
        fileLoaded = false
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
                isBuffering = true,
            )
        }

        pendingMedia = PendingMedia(uri = uri, title = title, isStream = isStream)

        mpvScope.launch {
            val instance = mpv ?: return@launch
            if (!surfaceAttached || !voActive) {
                // Keep pendingMedia until attachAndActivateSurfaceOnWorker runs
                return@launch
            }
            val pending = pendingMedia ?: return@launch
            pendingMedia = null
            loadMediaOnWorker(instance, pending.uri, pending.title, pending.isStream)
        }
    }

    private fun loadMediaOnWorker(
        instance: MPVLib,
        uri: Uri,
        title: String,
        isStream: Boolean,
    ) {
        var detachedFd: Int? = null
        try {
            fileLoaded = false
            lastNativeError = null
            instance.setPropertyString(PROP_HWDEC, resolveMpvHwdec(currentDecoderMode))
            instance.setPropertyDouble(PROP_SPEED, DEFAULT_SPEED)
            instance.setPropertyBoolean(PROP_PAUSE, false)

            val resolved = resolvePlayableTarget(uri)
            if (resolved == null) {
                _state.update {
                    it.copy(
                        status = PlayerStatus.Error("Tidak dapat membuka file video terpilih."),
                        isPlaying = false,
                        isBuffering = false,
                    )
                }
                return
            }
            detachedFd = resolved.detachedFd
            instance.command(arrayOf("loadfile", resolved.path, "replace"))
            // Ownership transferred to libmpv via fdclose://
            detachedFd = null

            _state.update {
                it.copy(
                    mediaUri = uri,
                    mediaTitle = title,
                    isStream = isStream,
                    status = PlayerStatus.Loading,
                    isPlaying = true,
                    playbackSpeed = DEFAULT_SPEED,
                )
            }
        } catch (t: Throwable) {
            if (detachedFd != null) {
                try {
                    ParcelFileDescriptor.adoptFd(detachedFd).close()
                } catch (_: Throwable) {
                    // Best-effort FD cleanup
                }
            }
            _state.update {
                it.copy(
                    status = PlayerStatus.Error(
                        t.localizedMessage ?: "Gagal memuat media ke libmpv.",
                    ),
                    isPlaying = false,
                    isBuffering = false,
                )
            }
        }
    }

    private data class PlayableTarget(
        val path: String,
        val detachedFd: Int? = null,
    )

    private fun resolvePlayableTarget(uri: Uri): PlayableTarget? {
        return when (uri.scheme) {
            "content" -> {
                val context = appContext ?: return null
                try {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
                    val fd = pfd.detachFd()
                    PlayableTarget(path = "fdclose://$fd", detachedFd = fd)
                } catch (_: IOException) {
                    PlayableTarget(path = uri.toString())
                } catch (_: SecurityException) {
                    null
                }
            }

            "file" -> PlayableTarget(path = uri.path ?: uri.toString())
            null, "" -> PlayableTarget(path = uri.toString())
            else -> PlayableTarget(path = uri.toString())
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
        engineGeneration.incrementAndGet()
        val instance = mpv
        mpv = null
        initialized = false
        fileLoaded = false
        pendingMedia = null
        attachedSurfaceRef = null
        lastSurfaceSize = null
        val wasAttached = surfaceAttached
        surfaceAttached = false
        voActive = false

        // Reset exposed UI state immediately so switching between Stream and Local leaves zero stale data
        _state.value = PlayerState(
            decoderMode = currentDecoderMode,
            activeHwdec = resolveMpvHwdec(currentDecoderMode),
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
            } catch (_: Throwable) {
                // Ignore teardown failures
            }
        }
    }

    companion object {
        private const val DEFAULT_SPEED = 1.0
        private const val TRACK_REFRESH_DEBOUNCE_MS = 180L
        private const val TRACK_REFRESH_MIN_INTERVAL_MS = 250L
        private const val SYNC_STATE_DEBOUNCE_MS = 120L
        private const val SYNC_STATE_MIN_INTERVAL_MS = 250L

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
        private const val PROP_AID = "aid"
        private const val PROP_SID = "sid"
        private const val PROP_SUB_BACK_COLOR = "sub-back-color"
        private const val PROP_SUB_ASS_OVERRIDE = "sub-ass-override"
        private const val PROP_SUB_BORDER_STYLE = "sub-border-style"
        private const val BORDER_STYLE_BOX = "opaque-box"
        private const val BORDER_STYLE_OUTLINE = "outline-and-shadow"
    }
}
