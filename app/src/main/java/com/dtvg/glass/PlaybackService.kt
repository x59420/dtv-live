package com.dtvg.glass

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Shared handle so the notification / media session controls the active ExoPlayer. */
object PlaybackBridge {
    var player: Player? = null
}

/**
 * Foreground media playback service with MediaSession + MediaStyle notification.
 * HyperOS renders any notification carrying a MediaSession as a Super Island media card,
 * so the notification is started while playback begins (foreground) and kept while backgrounded.
 */
class PlaybackService : Service() {
    private var session: MediaSession? = null
    private var trackedPlayer: Player? = null
    private var lastTitle = "正在播放"
    private var lastArtist = "DTV 直播"
    private var lastArt: String? = null
    private var artBitmap: android.graphics.Bitmap? = null
    private var artUrlLoaded: String? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { updateNotification() }
        override fun onPlaybackStateChanged(playbackState: Int) { updateNotification() }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "直播播放", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
        session = MediaSession(this, "DTV").apply {
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { PlaybackBridge.player?.play(); updateNotification() }
                override fun onPause() { PlaybackBridge.player?.pause(); updateNotification() }
                override fun onStop() { PlaybackBridge.player?.pause(); stopSelf() }
                override fun onSkipToNext() = Unit
                override fun onSkipToPrevious() = Unit
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                val p = PlaybackBridge.player
                if (p != null) {
                    if (p.isPlaying) p.pause() else p.play()
                    updateNotification()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                PlaybackBridge.player?.pause()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        intent?.getStringExtra(EXTRA_TITLE)?.let { if (it.isNotBlank()) lastTitle = it }
        intent?.getStringExtra(EXTRA_ART)?.let { if (it.isNotBlank() && it != lastArt) { lastArt = it; artBitmap = null; artUrlLoaded = null } }
        lastArt?.takeIf { it.isNotBlank() }?.let { loadArt(it) }
        intent?.getStringExtra(EXTRA_ARTIST)?.let { if (it.isNotBlank()) lastArtist = it }

        trackPlayer()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun loadArt(url: String) {
        if (artUrlLoaded == url && artBitmap != null) return
        artUrlLoaded = url
        scope.launch {
            val bmp = runCatching {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                    setRequestProperty("Referer", when {
                        "douyu" in url -> "https://www.douyu.com/"
                        "huya" in url -> "https://www.huya.com/"
                        "bilibili" in url -> "https://live.bilibili.com/"
                        "douyin" in url -> "https://live.douyin.com/"
                        "yximgs" in url || "kuaishou" in url -> "https://live.kuaishou.com/"
                        else -> "https://www.douyu.com/"
                    })
                    instanceFollowRedirects = true
                }
                conn.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bmp != null) {
                artBitmap = bmp
                updateNotification()
            }
        }
    }

    private fun trackPlayer() {
        val p = PlaybackBridge.player ?: return
        if (trackedPlayer === p) return
        trackedPlayer?.removeListener(playerListener)
        trackedPlayer = p
        p.addListener(playerListener)
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val togglePi = PendingIntent.getService(
            this, 1, Intent(this, PlaybackService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPi = PendingIntent.getService(
            this, 2, Intent(this, PlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val playing = PlaybackBridge.player?.isPlaying ?: true
        updateSessionState(playing)
        val toggleIcon = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(lastTitle)
            .setContentText(if (playing) "直播中" else "已暂停")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pi)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, toggleIcon), if (playing) "暂停" else "播放", togglePi).build())
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "关闭", stopPi).build())
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1))
        artBitmap?.let { builder.setLargeIcon(it) }
        // Keep the notification alive after pause so the Super Island player stays available.
        if (!playing) builder.setOngoing(true)
        return builder.build()
    }

    private fun updateSessionState(playing: Boolean) {
        val s = session ?: return
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, lastTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, lastArtist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "DTV 直播")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, -1L)
        artBitmap?.let {
            md.putBitmap(MediaMetadata.METADATA_KEY_ART, it)
            md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it)
            md.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, it)
        }
        lastArt?.takeIf { it.isNotBlank() && artBitmap == null }?.let {
            md.putString(MediaMetadata.METADATA_KEY_ART_URI, it)
            md.putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, it)
        }
        s.setMetadata(md.build())
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP,
                )
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (playing) 1f else 0f,
                )
                .setBufferedPosition(PlaybackState.PLAYBACK_POSITION_UNKNOWN)
                .build(),
        )
    }

    private fun updateNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIF_ID, buildNotification()) }
    }

    override fun onDestroy() {
        scope.cancel()
        trackedPlayer?.removeListener(playerListener)
        trackedPlayer = null
        session?.isActive = false
        session?.release()
        session = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "dtv_playback"
        const val NOTIF_ID = 2001
        const val EXTRA_TITLE = "title"
        const val EXTRA_ART = "art"
        const val EXTRA_ARTIST = "artist"
        const val ACTION_TOGGLE = "com.dtvg.glass.action.TOGGLE"
        const val ACTION_STOP = "com.dtvg.glass.action.STOP"
    }
}
