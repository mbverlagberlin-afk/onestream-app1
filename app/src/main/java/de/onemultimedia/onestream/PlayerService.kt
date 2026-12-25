package de.onemultimedia.onestream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Hält die Wiedergabe im Hintergrund am Leben: Benachrichtigung, Sperrbildschirm, Kopfhörertasten. */
@OptIn(UnstableApi::class)
class PlayerService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        Img.init(this); Downloads.init(this)
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.app_name).build().apply { setSmallIcon(R.drawable.ic_notify) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // Erst nach dem laufenden Aufruf prüfen, denn beim Wechseln steht der Abspieler kurz still
        Playback.onService = { if (starting) main.post { if (starting && !Playback.playing) { starting = false; stopForeground(STOP_FOREGROUND_REMOVE) } } }
        session = MediaSession.Builder(this, Playback.player(this)).setSessionActivity(open).build().also { addSession(it) }
    }

    /** Vom Widget gestartet: Android verlangt sofort eine Benachrichtigung, die richtige kommt erst mit der Verbindung. */
    private var starting = false
    private val main = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val r = super.onStartCommand(intent, flags, startId)
        val action = intent?.action
        if (action == Widgets.TOGGLE || action == Widgets.RADIO) {
            starting = true
            val id = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
            getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
            val n = Notification.Builder(this, id).setSmallIcon(R.drawable.ic_notify).setContentTitle(getString(R.string.app_name)).setContentText("Verbinde …").build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, n)
            if (action == Widgets.RADIO) Playback.playRadio(this) else if (!Playback.playing) Playback.toggle(this)
        }
        return r
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (starting && Playback.connecting) return // sonst nähme Media3 die Benachrichtigung weg, solange noch nichts spielt
        starting = false
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    /** App weggewischt: Musik läuft weiter, wenn gerade etwas spielt. Sonst wird aufgeräumt. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Playback.playing) stopSelf()
    }

    override fun onDestroy() {
        Playback.onService = null
        session?.release()
        session = null
        Playback.release()
        super.onDestroy()
    }
}
