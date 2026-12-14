package de.onemultimedia.onestream

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Track(
    val id: Int, val title: String, val artist: String, val album: String, val no: Int, val year: String,
    val genres: List<String>, val cover: String, val url: String, val length: Int, val albumCover: String = "",
)

class Chapter(val title: String, val src: String)
class Audiobook(val id: Int, val title: String, val artist: String, val cover: String, val text: String, val locked: Boolean, val chapters: List<Chapter>)

data class Album(val name: String, val artist: String, val year: String, val cover: String, val tracks: List<Track>, val genres: List<String>)

/** Anmeldung und Hörer-Stufe. */
object Session {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("onestream", Context.MODE_PRIVATE)
    fun token(ctx: Context): String? = prefs(ctx).getString("token", null)
    fun name(ctx: Context): String = prefs(ctx).getString("name", "") ?: ""
    fun plan(ctx: Context): String = prefs(ctx).getString("plan", "guest") ?: "guest"
    fun isPremium(ctx: Context) = plan(ctx) == "premium"
    fun loggedIn(ctx: Context) = token(ctx) != null
    fun save(ctx: Context, token: String, name: String, plan: String) {
        prefs(ctx).edit().putString("token", token).putString("name", name).putString("plan", plan).apply()
    }
    fun logout(ctx: Context) { prefs(ctx).edit().clear().apply(); Library.clear(ctx) }
}

object Library {
    private const val BASE = "https://oneberlinmedia.de/wp-json/oneberlin-app/v1/"
    @Volatile var albums: List<Album> = emptyList()
    @Volatile var genres: List<String> = emptyList()
    @Volatile var loaded = false
    @Volatile var books: List<Audiobook> = emptyList()

    fun clear(ctx: Context? = null) {
        albums = emptyList(); genres = emptyList(); books = emptyList(); loaded = false
        try { ctx?.let { File(it.filesDir, "catalog.json").delete() } } catch (_: Exception) {}
    }

    class Result(val ok: Boolean, val message: String = "")

    private fun post(path: String, body: String): HttpURLConnection {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 8000; c.readTimeout = 12000
        c.outputStream.use { it.write(body.toByteArray()) }
        return c
    }

    fun login(ctx: Context, user: String, pass: String): Result = try {
        val c = post("login", "user=" + URLEncoder.encode(user, "UTF-8") + "&pass=" + URLEncoder.encode(pass, "UTF-8"))
        if (c.responseCode == 200) {
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            Session.save(ctx, j.getString("token"), j.optString("name"), j.optString("plan", "free"))
            Result(true)
        } else Result(false, "Anmeldung fehlgeschlagen. Bitte Benutzername oder E-Mail und Passwort prüfen.")
    } catch (e: Exception) { Result(false, "Keine Verbindung. Bitte Internet prüfen und erneut versuchen.") }

    /** Zuerst der Zwischenspeicher (sofort sichtbar), danach frische Daten aus dem Netz. */
    fun loadCached(ctx: Context): Boolean {
        if (loaded) return true
        return try {
            val f = File(ctx.filesDir, "catalog.json")
            if (!f.exists()) false else { parse(f.readText()); true }
        } catch (_: Exception) { false }
    }

    /** Lädt den Katalog. Ohne Anmeldung nur zum Stöbern (ohne Abspiel-Adressen), mit Anmeldung zum Hören. */
    fun load(ctx: Context): Result {
        val t = Session.token(ctx)
        var last: Exception? = null
        repeat(2) {
            try {
                val c = URL(BASE + "catalog").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 15000
                if (t != null) c.setRequestProperty("Authorization", "Bearer $t")
                if (c.responseCode == 401) { Session.logout(ctx); return Result(false, "Bitte erneut anmelden.") }
                val text = c.inputStream.bufferedReader().readText()
                parse(text)
                try { File(ctx.filesDir, "catalog.json").writeText(text) } catch (_: Exception) {}
                return Result(true)
            } catch (e: Exception) { last = e }
        }
        return Result(false, "Keine Verbindung zum Katalog. Bitte Internet prüfen.")
    }

    /** Hörbücher mit Kapiteln. Ob jemand Premium hat, entscheidet dein Streaming-Plugin auf der Website. */
    fun loadBooks(ctx: Context): Boolean = try {
        val c = URL(BASE + "audiobooks").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 15000
        Session.token(ctx)?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val arr = j.getJSONArray("books")
        val list = ArrayList<Audiobook>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ch = o.optJSONArray("chapters")
            list.add(Audiobook(o.optInt("id"), o.optString("title"), o.optString("artist"), o.optString("cover"), o.optString("text"), o.optBoolean("locked", true),
                (0 until (ch?.length() ?: 0)).map { Chapter(ch!!.getJSONObject(it).optString("title"), ch.getJSONObject(it).optString("src")) }))
        }
        books = list
        if (j.optString("source") == "catalog" && Session.loggedIn(ctx)) {
            val prem = list.isNotEmpty() && list.any { !it.locked }
            if (prem != Session.isPremium(ctx)) Session.save(ctx, Session.token(ctx) ?: "", Session.name(ctx), if (prem) "premium" else "free")
        }
        true
    } catch (e: Exception) { false }

    private fun parse(text: String) {
        val j = JSONObject(text)
        val arr = j.getJSONArray("tracks")
        val tracks = ArrayList<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val g = o.optJSONArray("genres")
            tracks.add(Track(
                o.optInt("id"), o.optString("title"), o.optString("artist"), o.optString("album"), o.optInt("no"), o.optString("year"),
                (0 until (g?.length() ?: 0)).map { g!!.getString(it) }, o.optString("cover"), o.optString("url"), o.optInt("length"), o.optString("album_cover"),
            ))
        }
        // Reihenfolge der Alben: das neueste zuerst (der Katalog kommt nach Datum absteigend)
        val grouped = tracks.filter { it.album.isNotEmpty() }.groupBy { it.album }
        albums = grouped.map { (name, ts) ->
            val sorted = ts.sortedWith(compareBy({ if (it.no == 0) 999 else it.no }, { it.title }))
            Album(name, sorted.map { it.artist }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "",
                sorted.firstOrNull { it.year.isNotEmpty() }?.year ?: "", sorted.firstOrNull { it.albumCover.isNotEmpty() }?.albumCover ?: sorted.firstOrNull { it.cover.isNotEmpty() }?.cover ?: "", sorted,
                sorted.flatMap { it.genres }.distinct())
        }
        val gs = j.optJSONArray("genres")
        genres = (0 until (gs?.length() ?: 0)).map { gs!!.getString(it) }
        loaded = true
    }
}
