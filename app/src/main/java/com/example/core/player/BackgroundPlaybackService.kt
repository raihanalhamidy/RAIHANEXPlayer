package com.example.core.player

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * On-demand Foreground Service (`mediaPlayback`) that keeps libmpv audio playing
 * in the background ONLY when explicitly enabled by the user.
 */
class BackgroundPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isForegroundStarted = false
    private var stateCollectorStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlaybackAndService()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_PLAY_PAUSE -> {
                PlayerSessionController.engine.togglePlayPause()
                updateNotification(PlayerSessionController.engine.state.value)
                return START_NOT_STICKY
            }

            else -> {
                PlayerSessionController.setBackgroundPlayEnabled(true)
                ensureForegroundStarted(PlayerSessionController.engine.state.value)
                observePlayerState()
                return START_NOT_STICKY
            }
        }
    }

    private fun observePlayerState() {
        if (stateCollectorStarted) return
        stateCollectorStarted = true

        serviceScope.launch {
            PlayerSessionController.engine.state
                .map { Triple(it.mediaTitle, it.isPlaying, it.status) }
                .distinctUntilChanged()
                .collect {
                    if (PlayerSessionController.backgroundPlayEnabled.value) {
                        updateNotification(PlayerSessionController.engine.state.value)
                    }
                }
        }
    }

    private fun ensureForegroundStarted(state: PlayerState) {
        val notification = buildNotification(state)
        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } else {
            updateNotification(state)
        }
    }

    private fun updateNotification(state: PlayerState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: PlayerState): Notification {
        val title = state.mediaTitle
            .ifBlank { PlayerSessionController.activeMedia.value?.title.orEmpty() }
            .ifBlank { getString(R.string.app_name) }

        val contentText = if (state.isPlaying) {
            getString(R.string.bg_notification_playing)
        } else {
            getString(R.string.bg_notification_paused)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, BackgroundPlaybackService::class.java).apply {
            action = ACTION_TOGGLE_PLAY_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            REQUEST_TOGGLE,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, BackgroundPlaybackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIcon = if (state.isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val toggleLabel = if (state.isPlaying) {
            getString(R.string.action_pause)
        } else {
            getString(R.string.action_play)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_raihanex)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(toggleIcon, toggleLabel, togglePendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.bg_notification_action_stop),
                stopPendingIntent,
            )
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.bg_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.bg_notification_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun stopPlaybackAndService() {
        PlayerSessionController.stopAndClearSession()
        removeNotificationAndStop()
    }

    private fun removeNotificationAndStop() {
        isForegroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        val manager = getSystemService(NotificationManager::class.java)
        manager?.cancel(NOTIFICATION_ID)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        stopPlaybackAndService()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        val manager = getSystemService(NotificationManager::class.java)
        manager?.cancel(NOTIFICATION_ID)
        isForegroundStarted = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "raihanex_media_playback"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.example.action.BG_PLAY_START"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.action.BG_PLAY_TOGGLE"
        const val ACTION_STOP = "com.example.action.BG_PLAY_STOP"

        private const val REQUEST_OPEN_APP = 101
        private const val REQUEST_TOGGLE = 102
        private const val REQUEST_STOP = 103

        fun start(context: Context) {
            val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BackgroundPlaybackService::class.java)
            context.stopService(intent)
        }
    }
}
