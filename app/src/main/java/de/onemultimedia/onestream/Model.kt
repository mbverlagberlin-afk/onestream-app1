package de.onemultimedia.onestream

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Net {
    class Status(val code: Int) : IOException("HTTP $code")

    fun open(url: String, token: String? = null): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12000; readTimeout = 20000
        setRequestProperty("User-Agent", "Klangblick/" + BuildConfig.VERSION_NAME)
        if (token != null) setRequestProperty("Authorization", "Bearer $token")
    }

    fun read(c: HttpURLConnection): String {
        try {
            if (c.responseCode !in 200..299) throw Status(c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Zwei Versuche, denn im Mobilfunk geht der erste gern verloren. */
    fun get(url: String): String = try { read(open(url)) } catch (e: Status) { throw e } catch (_: IOException) { read(open(url)) }
}

data class Track(val id: Int, val title: String, val artist: String, val album: String, val no: Int, val genres: List<String>, val cover: String, val url: String)

class Album(val name: String, val artist: String, val year: String, val cover: String, val tracks: List<Track>, val kind: String = "Album", val unit: String = "Titel", val text: String = "") {
    val genres get() = tracks.flatMap { it.genres }.distinct()
}

/** Anmeldung und Hörer-Stufe. */
object Session {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("onestream", Context.MODE_PRIVATE)
    private fun token(ctx: Context): String? = prefs(ctx).getString("token", null)?.takeIf { it.isNotEmpty() }
    fun name(ctx: Context): String = prefs(ctx).getString("name", "") ?: ""
    fun loggedIn(ctx: Context) = token(ctx) != null
    fun isPremium(ctx: Context) = loggedIn(ctx) && prefs(ctx).getString("plan", "free") == "premium"
    fun logout(ctx: Context) = prefs(ctx).edit().remove("token").remove("name").remove("plan").apply()

    /** null = angemeldet, sonst eine Meldung für den Hörer. */
    fun login(ctx: Context, user: String, pass: String): String? {
        if (user.isEmpty() || pass.isEmpty()) return "Bitte E-Mail und Passwort eingeben."
        return try {
            val c = Net.open(BuildConfig.LOGIN_API + "login")
            c.requestMethod = "POST"; c.doOutput = true
            c.outputStream.use { it.write(("user=" + URLEncoder.encode(user, "UTF-8") + "&pass=" + URLEncoder.encode(pass, "UTF-8")).toByteArray()) }
            val j = JSONObject(Net.read(c))
            prefs(ctx).edit().putString("token", j.getString("token")).putString("name", j.optString("name")).putString("plan", j.optString("plan", "free")).apply()
            refresh(ctx)
            null
        } catch (e: Net.Status) {
            if (e.code == 401) "Das hat nicht geklappt. Bitte E-Mail oder Benutzername und Passwort prüfen."
            else "Die Anmeldung ist gerade nicht erreichbar (Fehler ${e.code}). Bitte später noch einmal versuchen."
        } catch (_: Exception) { "Keine Verbindung. Bitte Internet prüfen und noch einmal versuchen." }
    }

    /** Fragt die Website, ob das Konto Premium hat. Nur ein abgelaufener Zugang meldet ab, kein Netzfehler. Gibt an, ob es geklappt hat. */
    fun refresh(ctx: Context): Boolean {
        val t = token(ctx) ?: return false
        return try {
            val j = JSONObject(Net.read(Net.open(BuildConfig.LOGIN_API + "me", t)))
            prefs(ctx).edit().putString("name", j.optString("name", name(ctx))).putString("plan", if (premium(j)) "premium" else "free").apply()
            true
        } catch (e: Net.Status) { if (e.code == 401) logout(ctx); false } catch (_: Exception) { false }
    }

    /** Premium laut Website, oder ein Premium-Ablaufdatum in den Kontodaten, das noch nicht vorbei ist. */
    private fun premium(j: JSONObject): Boolean {
        if (j.optString("plan") == "premium") return true
        val meta = j.optJSONObject("plan_meta") ?: return false
        return meta.keys().asSequence().filter { it.contains("premium", true) }.any { k ->
            val v = meta.optString(k).trim()
            val sec = v.toLongOrNull() ?: try { java.time.LocalDate.parse(v.take(10)).plusDays(1).toEpochDay() * 86400 } catch (_: Exception) { 0L }
            sec > System.currentTimeMillis() / 1000
        }
    }
}

/** Alles zum Hören, direkt aus dem Streaming-Katalog der Website. */
object Library {
    private const val URL = "https://oneberlinmedia.de/wp-json/onestream/v1/catalog"
    @Volatile var albums: List<Album> = emptyList()
    @Volatile var singles: List<Track> = emptyList()
    @Volatile var books: List<Album> = emptyList()
    @Volatile var podcasts: List<Track> = emptyList()
    @Volatile var genres: List<String> = emptyList()
    @Volatile var loaded = false
    val tracks: List<Track> get() = albums.flatMap { it.tracks } + singles

    private fun file(ctx: Context) = File(ctx.filesDir, "katalog.json")

    /** Letzter Stand vom Gerät, damit beim Start sofort etwas da ist. */
    fun loadCached(ctx: Context) {
        if (!loaded) try { parse(file(ctx).readText()) } catch (_: Exception) {}
    }

    /** null = geladen, sonst eine Meldung für den Hörer. */
    fun load(ctx: Context): String? = try {
        val text = Net.get(URL)
        parse(text)
        try { file(ctx).writeText(text) } catch (_: Exception) {}
        null
    } catch (_: Exception) { "Die Musik konnte nicht geladen werden. Bitte Internet prüfen." }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun parse(text: String) {
        val j = JSONObject(text)
        val items = j.getJSONObject("items")
        // Leere Listen kommen von PHP als [], gefüllte als {"1":"Pop"}
        val names = HashMap<String, String>()
        j.optJSONObject("genres")?.let { g -> g.keys().forEach { names[it] = g.optString(it) } }

        fun track(o: JSONObject): Track {
            val g = o.optJSONArray("genres")
            val gs = (0 until (g?.length() ?: 0)).map { g!!.optString(it) }.map { names[it] ?: it }.filter { it.isNotEmpty() && it.toIntOrNull() == null }
            return Track(o.optInt("id"), o.optString("title"), o.optString("artist"), o.optString("album"), o.optInt("trackno"), gs, o.optString("cover"), o.optString("src").takeIf { it.startsWith("https://") } ?: "")
        }

        val raw = items.optJSONArray("track").objects()
        val years = raw.associate { it.optInt("id") to it.optString("year") }
        val all = raw.map(::track)
        val byId = all.associateBy { it.id }
        val used = HashSet<Int>()
        val out = ArrayList<Album>()
        // Zuerst die auf der Website angelegten Alben, dann alle Titel mit gleichem Albumnamen
        for (a in j.optJSONArray("albums").objects()) {
            val ids = a.optJSONArray("tracks") ?: continue
            val ts = (0 until ids.length()).mapNotNull { byId[ids.optInt(it)] }
            if (ts.isEmpty()) continue
            used += ts.map { it.id }
            out += Album(a.optString("title"), a.optString("artist"), a.optString("year"), a.optString("cover").ifEmpty { ts.firstOrNull { it.cover.isNotEmpty() }?.cover ?: "" }, ts)
        }
        for ((name, ts) in all.filter { it.id !in used && it.album.isNotEmpty() }.groupBy { it.album }) {
            val sorted = ts.sortedBy { if (it.no == 0) 999 else it.no }
            used += ts.map { it.id }
            out += Album(
                name, ts.map { it.artist }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "",
                ts.firstNotNullOfOrNull { years[it.id]?.takeIf { y -> y.isNotEmpty() } } ?: "", sorted.firstOrNull { it.cover.isNotEmpty() }?.cover ?: "", sorted,
            )
        }
        albums = out
        singles = all.filter { it.id !in used }
        podcasts = items.optJSONArray("podcast").objects().map(::track)
        books = items.optJSONArray("audiobook").objects().map { b ->
            val chapters = b.optJSONArray("chapters").objects().mapIndexed { i, c ->
                Track(-(b.optInt("id") * 100 + i + 1), c.optString("title"), b.optString("artist"), b.optString("title"), i + 1, emptyList(), b.optString("cover"), c.optString("src").let { if (it.startsWith("/")) "https://oneberlinmedia.de$it" else it })
            }
            Album(b.optString("title"), b.optString("artist"), b.optString("year"), b.optString("cover"), chapters, "Hörbuch", "Kapitel", b.optString("text"))
        }.filter { it.tracks.isNotEmpty() }
        genres = all.flatMap { it.genres }.distinct()
        loaded = true
    }
}
