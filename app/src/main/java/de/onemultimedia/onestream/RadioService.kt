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
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch

/** Gemeinsamer Zustand, den die Oberfläche anzeigt. */
object RadioState {
    @Volatile var playing = false
    @Volatile var status = ""
    @Volatile var show = ""
    @Volatile var title = ""
    @Volatile var artist = ""
    @Volatile var album = ""
    @Volatile var cover = ""
    @Volatile var next: List<String> = emptyList()
    var onChange: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    fun update(playing: Boolean = this.playing, status: String = this.status, show: String = this.show) {
        this.playing = playing; this.status = status; this.show = show
        main.post { onChange?.invoke() }
    }

    /** Titel, Künstler, Album und Cover des laufenden Stücks. */
    fun track(title: String, artist: String, album: String, cover: String, next: List<String>) {
        this.title = title; this.artist = artist; this.album = album; this.cover = cover; this.next = next
        main.post { onChange?.invoke() }
    }
}

/**
 * Live-Radio: Die Website liefert das laufende Stück mit der Abspielstelle. Die App spielt es an genau
 * dieser Stelle, danach das jeweils nächste. So hören alle Hörer das gleiche Programm.
 */
class RadioService : Service() {
    companion object {
        const val ACTION_PLAY = "play"
        const val ACTION_STOP = "stop"
        private const val NOW = "https://oneberlinmedia.de/wp-json/oneberlin-app/v1/now"
        private const val NOW_FALLBACK = "https://oneberlinmedia.de/wp-json/oneradio/v1/now"
        private const val CHANNEL = "radio"
        private const val NOTIF_ID = 1

        fun start(ctx: Context) {
            if (TrackState.active) TrackService.send(ctx, TrackService.STOP)
            val i = Intent(ctx, RadioService::class.java).setAction(ACTION_PLAY)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            if (!RadioState.playing) return
            ctx.startService(Intent(ctx, RadioService::class.java).setAction(ACTION_STOP))
        }
    }

    @Volatile private var running = false
    private var worker: Thread? = null
    @Volatile private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Img.init(this)
        if (intent?.action == ACTION_STOP) {
            stopRadio()
            return START_NOT_STICKY
        }
        if (!running) startRadio()
        return START_NOT_STICKY
    }

    private fun notification(text: String, sub: String = "", cover: android.graphics.Bitmap? = null): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Radio", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RadioService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(text)
            .setContentText(sub.ifEmpty { "OneBerlinRadio" })
            .apply { if (cover != null) setLargeIcon(cover) }
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stopp", stop).build())
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0))
            .build()
    }

    private fun startRadio() {
        running = true
        val n = notification("OneBerlinRadio – live")
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIF_ID, n)
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "onestream:radio").apply { acquire(6 * 3600 * 1000L) }
        requestFocus()
        RadioState.update(playing = true, status = "Verbinde …")
        worker = Thread { loop() }.also { it.start() }
    }

    private fun stopRadio() {
        running = false
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        worker?.interrupt()
        try { wake?.release() } catch (_: Exception) {}
        wake = null
        abandonFocus()
        RadioState.update(playing = false, status = "")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun requestFocus() {
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS) Handler(Looper.getMainLooper()).post { stopRadio() }
                else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) try { player?.setVolume(0f, 0f) } catch (_: Exception) {}
                else if (change == AudioManager.AUDIOFOCUS_GAIN) try { player?.setVolume(1f, 1f) } catch (_: Exception) {}
            }.build()
        focusRequest = req
        am.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        focusRequest?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun loop() {
        while (running) {
            val now = Radio.fetchNow()
            if (now == null) {
                RadioState.update(status = "Keine Verbindung – ich versuche es weiter …")
                sleep(5000); continue
            }
            if (now.src == null) {
                RadioState.update(status = "Gerade läuft kein Programm.", show = now.show)
                sleep(15000); continue
            }
            playOne(now)
        }
    }

    private fun sleep(ms: Long) { try { Thread.sleep(ms) } catch (_: InterruptedException) {} }

    private fun playOne(now: Radio.Now) {
        val done = CountDownLatch(1)
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDataSource(this, Uri.parse(now.src!!))
            mp.setOnCompletionListener { done.countDown() }
            mp.setOnErrorListener { _, w, e -> RadioState.update(status = "Wiedergabefehler ($w/$e) – neuer Versuch …"); done.countDown(); true }
            mp.prepare()
            val elapsed = (System.currentTimeMillis() - now.fetchedAt) / 1000.0
            val target = ((now.offset + elapsed) * 1000).toInt()
            if (mp.duration in 1..target) { done.countDown() } else {
                if (target > 0) mp.seekTo(target)
                mp.start()
                RadioState.update(status = "Live", show = now.show)
                RadioState.track(now.title, now.artist, now.album, now.cover, now.next)
                updateNotification(now)
            }
            while (running && !done.await(1, java.util.concurrent.TimeUnit.SECONDS)) { /* wartet bis das Stück endet */ }
        } catch (e: Exception) {
            RadioState.update(status = "Fehler: " + (e.message ?: e.javaClass.simpleName).take(80))
            sleep(4000)
        } finally {
            try { mp.release() } catch (_: Exception) {}
            if (player === mp) player = null
        }
    }

    private fun updateNotification(now: Radio.Now) {
        val title = now.title.ifEmpty { now.show.ifEmpty { "Live" } }
        val sub = listOf(now.artist, now.album).filter { it.isNotEmpty() }.joinToString(" · ")
        Thread {
            val bmp = Radio.image(now.cover.ifEmpty { Radio.LOGO })
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(title, sub, bmp))
        }.start()
    }

    override fun onDestroy() {
        running = false
        try { player?.release() } catch (_: Exception) {}
        try { wake?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
