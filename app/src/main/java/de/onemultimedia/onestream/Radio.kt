package de.onemultimedia.onestream

import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Zugriff auf die Website: laufendes Programm mit Metadaten, Sendeplan, Bilder. */
object Radio {
    private const val BASE = "https://oneberlinmedia.de/wp-json/"
    /** Logo von OneBerlinRadio (Mediathek), erscheint, wenn ein Titel kein eigenes Cover hat. */
    const val LOGO = "https://oneberlinmedia.de/wp-content/uploads/2026/12/OneBerlin-Radio-Bildmarke-sauber.png"

    class Now(
        val show: String, val src: String?, val offset: Double, val fetchedAt: Long,
        val title: String, val artist: String, val album: String, val cover: String, val next: List<String>,
    )

    class Station(val id: Int, val name: String, val stream: String, val desc: String, val logo: String)

    fun stations(): List<Station> = try {
        val arr = JSONArray(get("oneberlin-app/v1/stations"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Station(o.optInt("id"), o.optString("name"), o.optString("stream"), o.optString("desc"), o.optString("logo"))
        }
    } catch (_: Exception) { emptyList() }

    private fun get(path: String): String {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 8000
        c.setRequestProperty("Cache-Control", "no-cache")
        return c.inputStream.bufferedReader().readText()
    }

    fun fetchNow(): Now? {
        for (path in listOf("oneberlin-app/v1/now", "oneradio/v1/now")) {
            try {
                val j = JSONObject(get(path))
                val cur = j.optJSONObject("current")
                val meta = cur?.optJSONObject("meta")
                val nexts = ArrayList<String>()
                val arr = j.optJSONArray("next") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i).optJSONObject("meta") ?: continue
                    val t = m.optString("title"); val a = m.optString("artist")
                    if (t.isNotEmpty()) nexts.add(if (a.isNotEmpty()) "$t – $a" else t)
                }
                return Now(
                    j.optString("show", ""),
                    cur?.optString("src")?.takeIf { it.startsWith("https://") },
                    cur?.optDouble("offset", 0.0) ?: 0.0,
                    System.currentTimeMillis(),
                    meta?.optString("title") ?: "", meta?.optString("artist") ?: "",
                    meta?.optString("album") ?: "", meta?.optString("cover") ?: "", nexts,
                )
            } catch (_: Exception) {
            }
        }
        return null
    }

    class Slot(val title: String, val days: List<Int>, val start: String, val end: String, val host: String)

    fun schedule(): List<Slot> = try {
        val arr = JSONArray(get("oneradio/v1/schedule"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val d = o.optJSONArray("days") ?: JSONArray()
            Slot(o.optString("title"), (0 until d.length()).map { i -> d.getInt(i) }, o.optString("start"), o.optString("end"), o.optString("host"))
        }
    } catch (_: Exception) { emptyList() }

    fun image(url: String): Bitmap? = Img.get(url, 512)

    fun dayLabel(days: List<Int>): String {
        val names = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
        if (days.size == 7) return "täglich"
        return days.sorted().joinToString(", ") { names.getOrElse(it - 1) { "" } }
    }
}
