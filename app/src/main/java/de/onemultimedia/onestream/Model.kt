package de.onemultimedia.onestream

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Track(
    val id: Int, val title: String, val artist: String, val album: String, val no: Int, val year: String,
    val genres: List<String>, val cover: String, val url: String, val length: Int,
)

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
    fun logout(ctx: Context) { prefs(ctx).edit().clear().apply(); Library.clear() }
}

object Library {
    private const val BASE = "https://oneberlinmedia.de/wp-json/oneberlin-app/v1/"
    @Volatile var albums: List<Album> = emptyList()
    @Volatile var genres: List<String> = emptyList()
    @Volatile var loaded = false

    fun clear() { albums = emptyList(); genres = emptyList(); loaded = false }

    class Result(val ok: Boolean, val message: String = "")

    fun login(ctx: Context, user: String, pass: String): Result = try {
        val c = URL(BASE + "login").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 10000; c.readTimeout = 10000
        c.outputStream.use { it.write(("user=" + URLEncoder.encode(user, "UTF-8") + "&pass=" + URLEncoder.encode(pass, "UTF-8")).toByteArray()) }
        if (c.responseCode == 200) {
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            Session.save(ctx, j.getString("token"), j.optString("name"), j.optString("plan", "free"))
            Result(true)
        } else Result(false, "Anmeldung fehlgeschlagen. Bitte Benutzername oder E-Mail und Passwort prüfen.")
    } catch (e: Exception) { Result(false, "Keine Verbindung. Bitte später erneut versuchen.") }

    /** Lädt den Katalog. Es erscheinen nur Titel, die einem Album zugeordnet sind. */
    fun load(ctx: Context): Result {
        val t = Session.token(ctx) ?: return Result(false, "Bitte anmelden.")
        return try {
            val c = URL(BASE + "catalog").openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 20000
            c.setRequestProperty("Authorization", "Bearer $t")
            if (c.responseCode == 401) { Session.logout(ctx); return Result(false, "Bitte erneut anmelden.") }
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val arr = j.getJSONArray("tracks")
            val tracks = ArrayList<Track>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val g = o.optJSONArray("genres")
                tracks.add(Track(
                    o.optInt("id"), o.optString("title"), o.optString("artist"), o.optString("album"), o.optInt("no"), o.optString("year"),
                    (0 until (g?.length() ?: 0)).map { g!!.getString(it) }, o.optString("cover"), o.optString("url"), o.optInt("length"),
                ))
            }
            val grouped = tracks.filter { it.album.isNotEmpty() }.groupBy { it.album }
            albums = grouped.map { (name, ts) ->
                val sorted = ts.sortedWith(compareBy({ if (it.no == 0) 999 else it.no }, { it.title }))
                Album(name, sorted.map { it.artist }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "",
                    sorted.firstOrNull { it.year.isNotEmpty() }?.year ?: "", sorted.firstOrNull { it.cover.isNotEmpty() }?.cover ?: "", sorted,
                    sorted.flatMap { it.genres }.distinct())
            }.sortedBy { it.name.lowercase() }
            val gs = j.optJSONArray("genres")
            genres = (0 until (gs?.length() ?: 0)).map { gs!!.getString(it) }
            loaded = true
            Result(true)
        } catch (e: Exception) { Result(false, "Der Katalog konnte nicht geladen werden.") }
    }
}
