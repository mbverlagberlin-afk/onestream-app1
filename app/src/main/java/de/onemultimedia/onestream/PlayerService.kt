package de.onemultimedia.onestream

import android.app.PendingIntent
import android.content.Intent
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
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setChannelName(R.string.app_name).build().apply { setSmallIcon(R.drawable.ic_notify) })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, Playback.player(this)).setSessionActivity(open).build().also { addSession(it) }
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    /** App weggewischt: Musik läuft weiter, wenn gerade etwas spielt. Sonst wird aufgeräumt. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!Playback.playing) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        Playback.release()
        super.onDestroy()
    }
}
