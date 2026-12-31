package com.example.core.player

import android.content.Context
import android.net.Uri
import android.view.Surface
import com.example.core.data.DecoderMode
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/**
 * libmpv-backed implementation of [PlayerEngine] using dev.jdtech.mpv:libmpv.
 * Supports dynamic HW/SW decoder switching, Audio & Subtitle track selection,
 * temporary playback speed control (Hold-to-Speed 2.0x), and fdclose:// URI handling.
 */
class MpvPlayerEngine : PlayerEngine {

    private val lock = Any()
    private var appContext: Context? = null
    private var mpv: MPVLib? = null
    private var initialized = false
    private var surfaceAttached = false
    private var pendingMedia: Pair<Uri, String>? = null
    private var lastSurfaceSize: Pair<Int, Int>? = null
    private var lastNativeError: String? = null
    private var currentDecoderMode: DecoderMode = DecoderMode.AUTO_HW

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val eventObserver = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_START_FILE -> {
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
                    _state.update {
                        it.copy(status = PlayerStatus.Ready, isBuffering = false)
                    }
                    refreshTracks()
                }

                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    _state.update {
                        it.copy(
                            status = if (it.status is PlayerStatus.Error) it.status else PlayerStatus.Ready,
                            isBuffering = false,
                        )
                    }
                    refreshTracks()
                }
            }
        }

        override fun eventEndFile(reason: Int, error: Int) {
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
                    refreshTracks()
                }
            }
        }

        override fun eventProperty(property: String, value: String) {
            when (property) {
                PROP_HWDEC_CURRENT -> {
                    val label = value.ifBlank { currentDecoderMode.mpvValue }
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
        synchronized(lock) {
            if (initialized) {
                return
            }
            currentDecoderMode = defaultDecoderMode
            val applicationContext = context.applicationContext
            appContext = applicationContext

            try {
                val instance = MPVLib.create(applicationContext)
                    ?: throw IllegalStateException("Gagal membuat instance native libmpv.")
                configureOptions(instance, defaultDecoderMode)
                instance.init()
                registerObservers(instance)
                mpv = instance
                initialized = true
                _state.update {
                    it.copy(
                        status = if (it.status is PlayerStatus.Error) PlayerStatus.Idle else it.status,
                        decoderMode = defaultDecoderMode,
                        activeHwdec = defaultDecoderMode.mpvValue,
                        playbackSpeed = DEFAULT_SPEED,
                    )
                }
            } catch (t: Throwable) {
                mpv = null
                initialized = false
                _state.update {
                    it.copy(
                        status = PlayerStatus.Error(
                            t.localizedMessage
                                ?: "Library native libmpv tidak tersedia pada perangkat ini (membutuhkan ABI arm64-v8a).",
                        ),
                        isPlaying = false,
                        isBuffering = false,
                        decoderMode = defaultDecoderMode,
                        activeHwdec = defaultDecoderMode.mpvValue,
                    )
                }
            }
        }
    }

    private fun configureOptions(instance: MPVLib, defaultDecoderMode: DecoderMode) {
        // Video output & hardware/software decoding default
        instance.setOptionString("vo", "gpu")
        instance.setOptionString("gpu-context", "android")
        instance.setOptionString("opengl-es", "yes")
        instance.setOptionString(PROP_HWDEC, defaultDecoderMode.mpvValue)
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
        instance.setOptionString("sub-auto", "fuzzy")
        instance.setOptionString("profile", "fast")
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
        synchronized(lock) {
            val instance = mpv ?: return
            if (!surface.isValid) return

            try {
                instance.attachSurface(surface)
                surfaceAttached = true
                if (width > 0 && height > 0) {
                    lastSurfaceSize = width to height
                    instance.setPropertyString("android-surface-size", "${width}x${height}")
                }
                instance.setPropertyString("vo", "gpu")

                val pending = pendingMedia
                if (pending != null) {
                    pendingMedia = null
                    loadMediaInternal(instance, pending.first, pending.second)
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        status = PlayerStatus.Error(
                            t.localizedMessage ?: "Gagal mengaitkan permukaan render video.",
                        ),
                    )
                }
            }
        }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        synchronized(lock) {
            val instance = mpv ?: return
            if (!surfaceAttached || width <= 0 || height <= 0) return
            if (lastSurfaceSize == (width to height)) return
            lastSurfaceSize = width to height
            try {
                instance.setPropertyString("android-surface-size", "${width}x${height}")
            } catch (_: Throwable) {
                // Ignore transient surface resize errors
            }
        }
    }

    override fun detachSurface() {
        synchronized(lock) {
            val instance = mpv ?: return
            if (!surfaceAttached) return
            try {
                instance.setPropertyString("vo", "null")
                instance.detachSurface()
            } catch (_: Throwable) {
                // Surface might already be invalid during teardown
            } finally {
                surfaceAttached = false
                lastSurfaceSize = null
            }
        }
    }

    override fun loadMedia(uri: Uri, title: String) {
        synchronized(lock) {
            _state.update {
                it.copy(
                    status = PlayerStatus.Loading,
                    mediaUri = uri,
                    mediaTitle = title,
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

            val instance = mpv
            if (instance == null || !surfaceAttached) {
                pendingMedia = uri to title
                return
            }

            loadMediaInternal(instance, uri, title)
        }
    }

    private fun loadMediaInternal(instance: MPVLib, uri: Uri, title: String) {
        val resolvedTarget = resolvePlayablePath(uri)
        if (resolvedTarget == null) {
            _state.update {
                it.copy(
                    status = PlayerStatus.Error("Tidak dapat membuka file video terpilih."),
                    isPlaying = false,
                    isBuffering = false,
                )
            }
            return
        }

        try {
            lastNativeError = null
            instance.setPropertyString(PROP_HWDEC, currentDecoderMode.mpvValue)
            instance.setPropertyDouble(PROP_SPEED, DEFAULT_SPEED)
            instance.setPropertyBoolean(PROP_PAUSE, false)
            instance.command(arrayOf("loadfile", resolvedTarget, "replace"))
            _state.update {
                it.copy(
                    mediaUri = uri,
                    mediaTitle = title,
                    status = PlayerStatus.Loading,
                    isPlaying = true,
                    playbackSpeed = DEFAULT_SPEED,
                )
            }
        } catch (t: Throwable) {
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

    private fun resolvePlayablePath(uri: Uri): String? {
        return when (uri.scheme) {
            "content" -> {
                val context = appContext ?: return null
                try {
                    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
                    val fd = pfd.detachFd()
                    "fdclose://$fd"
                } catch (_: IOException) {
                    uri.toString()
                } catch (_: SecurityException) {
                    null
                }
            }

            "file" -> uri.path ?: uri.toString()
            null, "" -> uri.toString()
            else -> uri.toString()
        }
    }

    override fun play() {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                if (_state.value.status is PlayerStatus.Ended) {
                    instance.command(arrayOf("seek", "0", "absolute"))
                }
                instance.setPropertyBoolean(PROP_PAUSE, false)
                _state.update { it.copy(isPlaying = true) }
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun pause() {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                instance.setPropertyBoolean(PROP_PAUSE, true)
                _state.update { it.copy(isPlaying = false) }
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun seekBy(deltaSeconds: Double) {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                instance.command(arrayOf("seek", deltaSeconds.toString(), "relative"))
                val duration = _state.value.durationSeconds
                val estimated = (_state.value.positionSeconds + deltaSeconds).let { pos ->
                    if (duration > 0.0) pos.coerceIn(0.0, duration) else pos.coerceAtLeast(0.0)
                }
                _state.update { it.copy(positionSeconds = estimated) }
            } catch (_: Throwable) {
                // Ignore transient seek errors
            }
        }
    }

    override fun seekTo(positionSeconds: Double) {
        synchronized(lock) {
            val instance = mpv ?: return
            val duration = _state.value.durationSeconds
            val clamped = if (duration > 0.0) {
                positionSeconds.coerceIn(0.0, duration)
            } else {
                positionSeconds.coerceAtLeast(0.0)
            }
            try {
                instance.command(arrayOf("seek", clamped.toString(), "absolute"))
                _state.update {
                    it.copy(
                        positionSeconds = clamped,
                        status = if (it.status is PlayerStatus.Ended) PlayerStatus.Ready else it.status,
                    )
                }
            } catch (_: Throwable) {
                // Ignore transient seek errors
            }
        }
    }

    override fun setDecoderMode(mode: DecoderMode) {
        synchronized(lock) {
            currentDecoderMode = mode
            _state.update {
                it.copy(
                    decoderMode = mode,
                    activeHwdec = mode.mpvValue,
                )
            }
            val instance = mpv ?: return
            try {
                instance.setPropertyString(PROP_HWDEC, mode.mpvValue)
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
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                instance.setPropertyDouble(PROP_SPEED, clamped)
                _state.update { it.copy(playbackSpeed = clamped) }
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun refreshTracks() {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                val count = instance.getPropertyInt(PROP_TRACK_LIST_COUNT) ?: 0
                val audio = mutableListOf<MediaTrack>()
                val subs = mutableListOf<MediaTrack>()
                var selectedAudioId: Int? = null
                var selectedSubId: Int? = null

                for (i in 0 until count) {
                    val typeStr = instance.getPropertyString("track-list/$i/type") ?: continue
                    val id = instance.getPropertyInt("track-list/$i/id") ?: continue
                    val title = instance.getPropertyString("track-list/$i/title").orEmpty()
                    val lang = instance.getPropertyString("track-list/$i/lang").orEmpty()
                    val codec = instance.getPropertyString("track-list/$i/codec").orEmpty()
                    val selected = instance.getPropertyBoolean("track-list/$i/selected") ?: false
                    val isDefault = instance.getPropertyBoolean("track-list/$i/default") ?: false
                    val isExternal = instance.getPropertyBoolean("track-list/$i/external") ?: false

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
    }

    override fun selectAudioTrack(trackId: Int) {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                instance.setPropertyString(PROP_AID, trackId.toString())
                _state.update { current ->
                    current.copy(
                        selectedAudioTrackId = trackId,
                        audioTracks = current.audioTracks.map { it.copy(selected = it.id == trackId) },
                    )
                }
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun selectSubtitleTrack(trackId: Int?) {
        synchronized(lock) {
            val instance = mpv ?: return
            try {
                instance.setPropertyString(PROP_SID, trackId?.toString() ?: "no")
                _state.update { current ->
                    current.copy(
                        selectedSubtitleTrackId = trackId,
                        subtitleTracks = current.subtitleTracks.map { it.copy(selected = it.id == trackId) },
                    )
                }
            } catch (_: Throwable) {
                // Ignore if engine is releasing
            }
        }
    }

    override fun release() {
        synchronized(lock) {
            val instance = mpv ?: return
            mpv = null
            initialized = false
            pendingMedia = null

            try {
                if (surfaceAttached) {
                    instance.setPropertyString("vo", "null")
                    instance.detachSurface()
                }
            } catch (_: Throwable) {
                // Ignore teardown failures
            } finally {
                surfaceAttached = false
                lastSurfaceSize = null
            }

            try {
                instance.removeObserver(eventObserver)
                instance.removeLogObserver(logObserver)
                instance.destroy()
            } catch (_: Throwable) {
                // Ignore teardown failures
            }
        }
    }

    companion object {
        private const val DEFAULT_SPEED = 1.0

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
        private const val PROP_TRACK_LIST_COUNT = "track-list/count"
        private const val PROP_AID = "aid"
        private const val PROP_SID = "sid"
    }
}
