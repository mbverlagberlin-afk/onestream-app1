package de.onemultimedia.onestream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/** Zustand des Abspielers für Alben und Titel. */
object TrackState {
    @Volatile var queue: List<Track> = emptyList()
    @Volatile var index = 0
    @Volatile var playing = false
    @Volatile var active = false
    @Volatile var service: TrackService? = null
    var onChange: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    val current: Track? get() = queue.getOrNull(index)
    fun changed() { main.post { onChange?.invoke() } }
    fun position(): Int = try { service?.position() ?: 0 } catch (_: Exception) { 0 }
    fun duration(): Int = try { service?.duration() ?: 0 } catch (_: Exception) { 0 }
}

/** Spielt Titel eines Albums nacheinander (wie bei Spotify), im Hintergrund mit Benachrichtigung. */
class TrackService : Service() {
    companion object {
        const val PLAY = "play"; const val TOGGLE = "toggle"; const val NEXT = "next"; const val PREV = "prev"
        const val STOP = "stop"; const val SEEK = "seek"
        private const val CHANNEL = "tracks"; private const val NOTIF = 2

        fun play(ctx: Context, tracks: List<Track>, index: Int) {
            if (RadioState.playing) RadioService.stop(ctx)
            TrackState.queue = tracks; TrackState.index = index
            ctx.startForegroundService(Intent(ctx, TrackService::class.java).setAction(PLAY))
        }
        fun send(ctx: Context, action: String, pos: Int = 0) {
            ctx.startService(Intent(ctx, TrackService::class.java).setAction(action).putExtra("pos", pos))
        }
    }

    private var mp: MediaPlayer? = null
    private var prepared = false
    private var wake: PowerManager.WakeLock? = null
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun toast(m: String) { Handler(Looper.getMainLooper()).post { android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show() } }
    fun position(): Int = if (prepared) mp?.currentPosition ?: 0 else 0
    fun duration(): Int = if (prepared) mp?.duration ?: 0 else 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Img.init(this)
        when (intent?.action) {
            PLAY -> { ensureForeground(); startTrack() }
            TOGGLE -> toggle()
            NEXT -> next()
            PREV -> prev()
            SEEK -> try { if (prepared) mp?.seekTo(intent.getIntExtra("pos", 0)) } catch (_: Exception) {}
            STOP -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground() {
        if (TrackState.active) return
        TrackState.active = true; TrackState.service = this
        val n = notification()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NOTIF, n)
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "onestream:tracks").apply { acquire(6 * 3600 * 1000L) }
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { c ->
                if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { try { mp?.pause() } catch (_: Exception) {}; TrackState.playing = false; TrackState.changed(); refresh() }
            }.build()
        focus = req; am.requestAudioFocus(req)
    }

    private fun startTrack() {
        val t = TrackState.current ?: return stopAll()
        try { mp?.release() } catch (_: Exception) {}
        prepared = false
        val p = MediaPlayer()
        mp = p
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(t.url)
            p.setOnPreparedListener { prepared = true; it.start(); TrackState.playing = true; TrackState.changed(); refresh() }
            p.setOnCompletionListener { next() }
            p.setOnErrorListener { _, w, e -> toast("Abspielen nicht möglich ($w/$e)"); TrackState.playing = false; TrackState.changed(); refresh(); true }
            p.prepareAsync()
        } catch (e: Exception) { toast("Fehler: " + (e.message ?: "unbekannt").take(60)); return }
        TrackState.playing = true; TrackState.changed(); refresh()
    }

    private fun toggle() {
        val p = mp ?: return
        try { if (p.isPlaying) { p.pause(); TrackState.playing = false } else { p.start(); TrackState.playing = true } } catch (_: Exception) {}
        TrackState.changed(); refresh()
    }

    private fun next() {
        if (TrackState.index + 1 < TrackState.queue.size) { TrackState.index++; startTrack() } else stopAll()
    }

    private fun prev() {
        if (position() > 4000 || TrackState.index == 0) { try { mp?.seekTo(0) } catch (_: Exception) {} }
        else { TrackState.index--; startTrack() }
    }

    private fun stopAll() {
        try { mp?.stop() } catch (_: Exception) {}
        try { mp?.release() } catch (_: Exception) {}
        mp = null; prepared = false
        try { wake?.release() } catch (_: Exception) {}
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        TrackState.playing = false; TrackState.active = false; TrackState.service = null
        TrackState.queue = emptyList(); TrackState.index = 0
        TrackState.changed()
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    private fun act(action: String, code: Int) =
        PendingIntent.getService(this, code, Intent(this, TrackService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    private fun notification(cover: android.graphics.Bitmap? = null): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Musik", NotificationManager.IMPORTANCE_LOW))
        val t = TrackState.current
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(t?.title ?: "OneStream")
            .setContentText(listOfNotNull(t?.artist, t?.album).filter { it.isNotEmpty() }.joinToString(" · "))
            .setContentIntent(open).setOngoing(true)
            .apply { if (cover != null) setLargeIcon(cover) }
            .addAction(Notification.Action.Builder(null, "Zurück", act(PREV, 1)).build())
            .addAction(Notification.Action.Builder(null, if (TrackState.playing) "Pause" else "Weiter", act(TOGGLE, 2)).build())
            .addAction(Notification.Action.Builder(null, "Weiter ›", act(NEXT, 3)).build())
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun refresh() {
        val c = TrackState.current?.cover ?: ""
        Thread {
            val b = if (c.isNotEmpty()) Radio.image(c) else null
            getSystemService(NotificationManager::class.java).notify(NOTIF, notification(b))
        }.start()
    }

    override fun onDestroy() {
        try { mp?.release() } catch (_: Exception) {}
        try { wake?.release() } catch (_: Exception) {}
        TrackState.service = null; TrackState.active = false
        super.onDestroy()
    }
}
