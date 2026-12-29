package de.onemultimedia.onestream

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Der eine Abspieler für alles: Titel und Alben, OneBerlinRadio und andere Sender.
 * Alle Aufrufe im UI-Thread.
 */
@OptIn(UnstableApi::class)
object Playback {
    enum class Mode { NONE, MUSIC, RADIO, STATION }

    var mode = Mode.NONE
        private set
    var queue: List<Track> = emptyList()
        private set
    var station: Radio.Station? = null
        private set
    /** Was der Hörer wissen muss, zum Beispiel „Verbinde …“ oder ein Fehler. */
    var status = ""
        private set
    var icyTitle = ""
        private set
    var onChange: (() -> Unit)? = null
    /** Der Dienst hört getrennt von der Oberfläche mit. */
    var onService: (() -> Unit)? = null

    private var player: ExoPlayer? = null
    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    /** Zählt hoch, sobald etwas anderes gespielt wird. Späte Antworten aus dem Netz werden damit verworfen. */
    private var session = 0
    private var failures = 0
    private var pausedAt = 0L

    val playing: Boolean get() = player?.let { it.playWhenReady && it.playbackState != Player.STATE_ENDED && it.playbackState != Player.STATE_IDLE } ?: false || connecting
    val shuffle: Boolean get() = player?.shuffleModeEnabled ?: false
    val repeat: Int get() = player?.repeatMode ?: Player.REPEAT_MODE_OFF
    val position: Long get() = player?.currentPosition ?: 0
    val duration: Long get() = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
    val track: Track? get() = if (mode == Mode.MUSIC) queue.getOrNull(player?.currentMediaItemIndex ?: -1) else null
    /** Radio: die Verbindung wird aufgebaut, der Abspieler hat noch nichts zu tun. */
    var connecting = false
        private set

    val title: String get() = when (mode) {
        Mode.MUSIC -> track?.title ?: ""
        Mode.RADIO -> Radio.now?.title?.ifEmpty { null } ?: Radio.NAME
        Mode.STATION -> station?.name ?: ""
        Mode.NONE -> ""
    }
    val subtitle: String get() = when (mode) {
        Mode.MUSIC -> track?.artist?.ifEmpty { null } ?: track?.album ?: ""
        Mode.RADIO -> Radio.now?.artist?.ifEmpty { null } ?: Radio.NAME
        Mode.STATION -> icyTitle.ifEmpty { station?.desc ?: "" }
        Mode.NONE -> ""
    }
    val cover: String get() = when (mode) {
        Mode.MUSIC -> track?.cover ?: ""
        Mode.RADIO -> Radio.now?.cover?.ifEmpty { null } ?: Radio.LOGO
        Mode.STATION -> station?.logo ?: ""
        Mode.NONE -> ""
    }

    fun player(ctx: Context): ExoPlayer {
        player?.let { return it }
        app = ctx.applicationContext
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("OneBerlinMusic/" + BuildConfig.VERSION_NAME)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
        // Der Radio-Server liefert Dateien nur von Anfang an. Der Abspieler überspringt dann bis zur Live-Stelle.
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        val p = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(app, http), extractors).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        p.addListener(listener)
        player = p
        return p
    }

    fun release() {
        session++
        if (mode == Mode.MUSIC) remember()
        player?.release()
        player = null
        mode = Mode.NONE; queue = emptyList(); station = null; connecting = false; status = ""; icyTitle = ""
        changed()
    }

    private fun changed() { onChange?.invoke(); onService?.invoke(); if (::app.isInitialized) Widgets.update(app) }

    // ---------- Zuletzt gehört: damit das Widget dort weitermacht, wo Schluss war ----------

    class Last(val title: String, val cover: String, val ids: List<Int>, val index: Int, val position: Long)

    private var lastRead = false
    private var last: Last? = null

    fun last(ctx: Context): Last? {
        if (!lastRead) {
            lastRead = true
            last = try {
                val j = JSONObject(ctx.getSharedPreferences("zuletzt", Context.MODE_PRIVATE).getString("musik", "") ?: "")
                val a = j.getJSONArray("ids")
                Last(j.getString("title"), j.getString("cover"), (0 until a.length()).map { a.getInt(it) }, j.getInt("index"), j.getLong("position"))
            } catch (_: Exception) { null }
        }
        return last
    }

    private fun remember() {
        val t = track
        last = if (t != null) Last(t.title, t.cover, queue.map { it.id }, queue.indexOf(t), position) else null
        lastRead = true
        val text = last?.let { JSONObject().put("title", it.title).put("cover", it.cover).put("ids", JSONArray(it.ids)).put("index", it.index).put("position", it.position).toString() } ?: ""
        app.getSharedPreferences("zuletzt", Context.MODE_PRIVATE).edit().putString("musik", text).apply()
    }

    /** Vom Widget aus: das Letzte weiterspielen, ohne Musik das Radio. */
    fun resumeLast(ctx: Context) {
        val l = last(ctx)
        Library.loadCached(ctx)
        val all = (Library.tracks + Library.books.flatMap { it.tracks } + Library.podcasts).associateBy { it.id }
        val at = l?.ids?.getOrNull(l.index)
        val list = l?.ids?.mapNotNull { all[it] } ?: emptyList()
        val i = list.indexOfFirst { it.id == at }
        if (l == null || i < 0) playRadio(ctx) else playTracks(ctx, list, i, from = l.position)
    }

    private fun begin(ctx: Context, m: Mode): ExoPlayer {
        session++; failures = 0; icyTitle = ""; status = ""; pausedAt = 0
        mode = m
        val p = player(ctx)
        p.stop(); p.clearMediaItems()
        p.shuffleModeEnabled = false; p.repeatMode = Player.REPEAT_MODE_OFF
        // Der Dienst zeigt die Benachrichtigung und hält die Wiedergabe im Hintergrund am Leben
        ctx.startService(Intent(ctx, PlayerService::class.java))
        return p
    }

    private fun item(id: String, url: String, title: String, artist: String, album: String, cover: String) = MediaItem.Builder()
        .setMediaId(id).setUri(url)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
                .setArtworkUri(cover.takeIf { it.isNotEmpty() }?.let(Uri::parse)).build(),
        ).build()

    // ---------- Titel ----------

    fun playTracks(ctx: Context, tracks: List<Track>, index: Int, shuffled: Boolean = false, from: Long = 0) {
        val playable = tracks.filter { it.url.isNotEmpty() }
        if (playable.isEmpty()) return
        val p = begin(ctx, Mode.MUSIC)
        queue = playable
        val start = playable.indexOf(tracks[index]).coerceAtLeast(0)
        p.setMediaItems(playable.map { item(it.id.toString(), Downloads.source(it), it.title, it.artist, it.album, it.cover) }, start, from)
        p.shuffleModeEnabled = shuffled
        p.prepare(); p.play()
        remember()
        changed()
    }

    // ---------- Andere Sender ----------

    fun playStation(ctx: Context, s: Radio.Station) {
        val p = begin(ctx, Mode.STATION)
        remember()
        station = s; status = "Verbinde …"
        p.setMediaItem(item("sender", s.stream, s.name, s.desc, "", s.logo))
        p.prepare(); p.play()
        changed()
    }

    // ---------- OneBerlinRadio: alle hören dieselbe Stelle im Programm ----------

    fun playRadio(ctx: Context) {
        begin(ctx, Mode.RADIO)
        remember()
        sync()
    }

    private fun radioItem(i: Radio.Item) = item(i.id, i.src, i.title.ifEmpty { Radio.NAME }, i.artist.ifEmpty { Radio.NAME }, i.album, i.cover.ifEmpty { Radio.LOGO })

    private fun later(ms: Long, run: () -> Unit) {
        val s = session
        main.postDelayed({ if (s == session) run() }, ms)
    }

    private fun fetch(done: (Radio.Now?) -> Unit) {
        val s = session
        Thread {
            val n = Radio.fetchNow()
            main.post { if (s == session && mode == Mode.RADIO) done(n) }
        }.start()
    }

    /** Steigt an der aktuellen Stelle des Programms ein. */
    private fun sync(): Unit {
        session++
        connecting = true; pausedAt = 0; status = "Verbinde …"; changed()
        fetch { n ->
            val p = player ?: return@fetch
            when {
                n == null -> { status = "Keine Verbindung. Ich versuche es weiter."; changed(); later(5000) { sync() } }
                n.current == null -> { status = "Gerade läuft kein Programm."; changed(); later(15000) { sync() } }
                else -> {
                    connecting = false
                    p.setMediaItems((listOf(n.current) + n.next).map(::radioItem), 0, n.positionMs())
                    p.prepare(); p.play()
                    changed()
                    checkLater(n)
                }
            }
        }
    }

    private var check = 0

    /** Kurz nach jedem Wechsel beim Sender nachsehen. Dateien sind manchmal länger als im Programm angegeben, dann hinge die App sonst hinterher. */
    private fun checkLater(n: Radio.Now) {
        val c = ++check
        later(n.remainingMs() + 8000) { if (c == check) followUp() }
    }

    /** Nach jedem Stück: kommende Stücke anhängen und prüfen, ob die App noch im Takt mit dem Sender ist. */
    private fun followUp(): Unit = fetch { n ->
        val p = player ?: return@fetch
        val cur = p.currentMediaItem?.mediaId
        if (n?.current == null || cur == null) { later(15000) { followUp() }; return@fetch }
        val list = listOf(n.current) + n.next
        val at = list.indexOfFirst { it.id == cur }
        when {
            // Der Sender ist schon weiter: neu einsteigen
            at < 0 -> { sync(); return@fetch }
            at == 0 && abs(n.positionMs() - p.currentPosition) > 15000 -> { sync(); return@fetch }
        }
        n.shown = list[at]
        val known = p.currentMediaItemIndex + 1 until p.mediaItemCount
        val ids = known.map { p.getMediaItemAt(it).mediaId }
        val coming = list.drop(at + 1)
        if (ids != coming.map { it.id }) {
            if (!known.isEmpty()) p.removeMediaItems(known.first, p.mediaItemCount)
            p.addMediaItems(coming.map(::radioItem))
        }
        changed()
        if (at > 0) later(20000) { followUp() } else checkLater(n)
    }

    // ---------- Bedienung ----------

    fun toggle(ctx: Context) {
        val p = player
        when {
            p == null || mode == Mode.NONE -> resumeLast(ctx)
            mode == Mode.RADIO -> if (playing) pauseRadio() else playRadio(ctx)
            playing -> p.pause()
            mode == Mode.STATION -> station?.let { playStation(ctx, it) }
            else -> { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0, 0); p.prepare(); p.play() }
        }
        changed()
    }

    private fun pauseRadio() {
        session++; connecting = false; status = ""
        player?.pause()
    }

    fun next() { player?.takeIf { mode == Mode.MUSIC }?.seekToNextMediaItem() }
    fun prev() { player?.takeIf { mode == Mode.MUSIC }?.seekToPrevious() }
    fun seek(ms: Long) { if (mode == Mode.MUSIC) player?.seekTo(ms) }
    fun toggleShuffle() { player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        player?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun stop() {
        session++; connecting = false; status = ""
        if (mode == Mode.MUSIC) remember()
        player?.stop(); player?.clearMediaItems()
        mode = Mode.NONE; queue = emptyList(); station = null
        changed()
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) { failures = 0; status = "" }
            if (state == Player.STATE_BUFFERING && mode != Mode.MUSIC) status = "Verbinde …"
            if (state == Player.STATE_ENDED && mode == Mode.RADIO) sync()
            changed()
        }

        override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
            if (!ready) { pausedAt = System.currentTimeMillis(); if (mode == Mode.MUSIC) remember() }
            else if (pausedAt > 0) {
                // Weiterhören am Sperrbildschirm: bei Live-Programm wieder an der aktuellen Stelle einsteigen
                val gone = System.currentTimeMillis() - pausedAt
                pausedAt = 0
                if (gone > 3000 && !connecting) {
                    if (mode == Mode.RADIO) main.post { if (mode == Mode.RADIO) sync() }
                    if (mode == Mode.STATION) player?.let { it.seekToDefaultPosition(); it.prepare() }
                }
            }
            changed()
        }

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (mode == Mode.RADIO && item != null) {
                Radio.now?.let { n -> (listOfNotNull(n.current) + n.next).firstOrNull { it.id == item.mediaId } }?.let { Radio.show(it) }
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) followUp()
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) main.post { if (mode == Mode.RADIO) sync() }
            }
            if (mode == Mode.MUSIC && item != null) remember()
            changed()
        }

        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) (metadata.get(i) as? IcyInfo)?.title?.let { if (mode == Mode.STATION) { icyTitle = it.trim(' ', '-'); changed() } }
        }

        override fun onShuffleModeEnabledChanged(on: Boolean) = changed()
        override fun onRepeatModeChanged(mode: Int) = changed()

        override fun onPlayerError(e: PlaybackException) {
            failures++
            android.util.Log.w("OneBerlinMusic", "Wiedergabe: ${e.errorCodeName}", e)
            // Der Download wurde inzwischen gelöscht: denselben Titel aus dem Netz weiterspielen
            val p = player
            val t = track
            if (mode == Mode.MUSIC && p != null && t != null && e.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND && p.currentMediaItem?.localConfiguration?.uri?.scheme == "file") {
                val i = p.currentMediaItemIndex; val pos = p.currentPosition
                main.post { p.replaceMediaItem(i, item(t.id.toString(), t.url, t.title, t.artist, t.album, t.cover)); p.seekTo(i, pos); p.prepare() }
                return
            }
            when (mode) {
                Mode.RADIO -> { status = "Verbindung unterbrochen. Ich versuche es weiter."; connecting = true; later(minOf(3000L * failures, 20000)) { sync() } }
                Mode.STATION -> status = "${station?.name} ist gerade nicht erreichbar."
                Mode.MUSIC -> status = if (e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) "Keine Internetverbindung" else "Titel gerade nicht abspielbar"
                Mode.NONE -> {}
            }
            changed()
        }
    }
}
