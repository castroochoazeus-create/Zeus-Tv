package com.zeus.tv.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.datasource.DefaultDataSource
import com.zeus.tv.player.ZeusRenderersFactory
import com.zeus.tv.R

/**
 * Foreground service for IPTV playback with Media3 ExoPlayer.
 * Optimized for live TV streams and sports events with proper buffering.
 */
class ExoPlayerService : Service() {

    companion object {
        const val CHANNEL_ID = "player_channel"
        const val NOTIFICATION_ID = 1

        const val ACTION_PLAY = "com.zeus.tv.action.PLAY"
        const val ACTION_PAUSE = "com.zeus.tv.action.PAUSE"
        const val ACTION_STOP = "com.zeus.tv.action.STOP"

        const val EXTRA_MEDIA_URL = "extra_media_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_THUMBNAIL = "extra_thumbnail"

        private const val TAG = "ExoPlayerService"
    }

    private var player: ExoPlayer? = null
    private var notificationManager: NotificationManager? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
        initPlayer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val url = intent.getStringExtra(EXTRA_MEDIA_URL)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Live Stream"
                val thumbnail = intent.getStringExtra(EXTRA_THUMBNAIL)

                url?.let {
                    playMedia(it, title, thumbnail)
                    startForeground(NOTIFICATION_ID, createNotification(title, thumbnail))
                }
            }
            ACTION_PAUSE -> {
                player?.pause()
            }
            ACTION_STOP -> {
                stopPlayback()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Playback Channel",
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager?.createNotificationChannel(channel)
    }

    private fun initPlayer() {
        // Create ExoPlayer instance with optimized settings for live IPTV
        val liveLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 5_000, 10_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        player = ExoPlayer.Builder(this).apply {
            setRenderersFactory(ZeusRenderersFactory(this@ExoPlayerService))
            setLoadControl(liveLoadControl)
            // Set audio attributes for media playback
            setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )

            // Enable handling of media items from intents
            setHandleAudioBecomingNoisy(true)
        }.build()

        // Add listeners with auto-recovery for live streams
        player?.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                super.onPlayerError(error)
                Log.e(TAG, "Player error: ${error.message}")
                try {
                    player?.stop()
                    player?.clearMediaItems()
                    player?.prepare()
                    player?.play()
                } catch (_: Exception) {}
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE) {
                    try {
                        player?.prepare()
                        player?.play()
                    } catch (_: Exception) {}
                }
            }
        })
    }

    private fun playMedia(url: String, title: String, thumbnail: String?) {
        val dataSourceFactory = DefaultDataSource.Factory(this)

        val mediaSource: MediaSource = when {
            url.endsWith(".m3u8", ignoreCase = true) -> {
                HlsMediaSource.Factory(dataSourceFactory).createMediaSource(
                    MediaItem.fromUri(url)
                )
            }
            url.contains(".mpd", ignoreCase = true) -> {
                DashMediaSource.Factory(dataSourceFactory).createMediaSource(
                    MediaItem.fromUri(url)
                )
            }
            else -> {
                ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(
                    MediaItem.fromUri(url)
                )
            }
        }

        player?.setMediaSource(mediaSource)
        player?.prepare()
        player?.play()
    }

    private fun createNotification(title: String, thumbnail: String?): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Zeus TV")
            .setContentText(title)
            .setSmallIcon(R.drawable.ic_tv)
            .setOngoing(true)
            .addAction(
                NotificationCompat.Action(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    null
                )
            )
            .build()
    }

    private fun stopPlayback() {
        player?.stop()
        player?.clearMediaItems()
    }

    fun getPlayer(): ExoPlayer? = player

    fun getPlayerIntent(context: Context, mediaUrl: String, title: String, thumbnail: String? = null): Intent {
        return Intent(context, ExoPlayerService::class.java).apply {
            action = ACTION_PLAY
            putExtra(EXTRA_MEDIA_URL, mediaUrl)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_THUMBNAIL, thumbnail)
        }
    }
}