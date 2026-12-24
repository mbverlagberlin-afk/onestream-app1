package de.onemultimedia.onestream

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

/** Website: laufendes Programm, Sendeplan und Senderliste. */
object Radio {
    const val NAME = "OneBerlinRadio"
    private const val BASE = "https://oneberlinmedia.de/wp-json/"
    /** Logo von OneBerlinRadio (Mediathek), erscheint, wenn ein Titel kein eigenes Cover hat. */
    const val LOGO = "https://oneberlinmedia.de/wp-content/uploads/2026/12/OneBerlin-Radio-Bildmarke-sauber.png"

    class Item(val id: String, val src: String, val title: String, val artist: String, val album: String, val cover: String)

    class Now(val showName: String, val current: Item?, val next: List<Item>, private val offset: Double, private val duration: Double) {
        private val at = SystemClock.elapsedRealtime()
        /** Stelle im laufenden Stück, einschließlich der Zeit seit der Antwort. */
        fun positionMs() = (offset * 1000).toLong() + SystemClock.elapsedRealtime() - at
        /** Zeit, bis der Sender zum nächsten Stück wechselt. */
        fun remainingMs() = ((duration * 1000).toLong() - positionMs()).coerceAtLeast(0)
        val title get() = shown?.title ?: current?.title ?: ""
        val artist get() = shown?.artist ?: current?.artist ?: ""
        val cover get() = shown?.cover ?: current?.cover ?: ""
        var shown: Item? = null
    }

    @Volatile var now: Now? = null

    fun show(i: Item) { now?.shown = i }

    class Station(val name: String, val stream: String, val desc: String, val logo: String)

    fun stations(): List<Station> {
        val arr = JSONArray(Net.get(BASE + "oneberlin-app/v1/stations"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Station(o.optString("name"), o.optString("stream"), o.optString("desc"), o.optString("logo"))
        }.filter { it.stream.startsWith("https://") }
    }

    fun fetchNow(): Now? {
        // Der Zwischenspeicher der Website liefert sonst minutenlang einen alten Stand, mit eigener Kennung kommt immer der aktuelle
        for (path in listOf("oneberlin-app/v1/now", "oneradio/v1/now")) {
            try {
                val j = JSONObject(Net.get(BASE + path + "?t=" + System.currentTimeMillis()))
                val cur = j.optJSONObject("current")
                val arr = j.optJSONArray("next") ?: JSONArray()
                val n = Now(j.optString("show"), item(cur), (0 until arr.length()).mapNotNull { item(arr.optJSONObject(it)) }, cur?.optDouble("offset", 0.0) ?: 0.0, cur?.optDouble("duration", 0.0) ?: 0.0)
                now = n
                return n
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun item(o: JSONObject?): Item? {
        val src = o?.optString("src") ?: return null
        if (!src.startsWith("https://")) return null
        val m = o.optJSONObject("meta") ?: JSONObject()
        // Startzeit gehört zur Kennung, damit dasselbe Stück später noch einmal laufen kann
        return Item(src.substringAfterLast('/') + "@" + o.optLong("start"), src, m.optString("title"), m.optString("artist"), m.optString("album"), m.optString("cover"))
    }

    class Slot(val title: String, val days: List<Int>, val start: String, val end: String, val host: String)

    fun schedule(): List<Slot> {
        val arr = JSONArray(Net.get(BASE + "oneradio/v1/schedule"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val d = o.optJSONArray("days") ?: JSONArray()
            Slot(o.optString("title"), (0 until d.length()).map { i -> d.getInt(i) }, o.optString("start"), o.optString("end"), o.optString("host"))
        }
    }

    fun dayLabel(days: List<Int>): String {
        val names = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
        if (days.size == 7) return "täglich"
        return days.sorted().joinToString(", ") { names.getOrElse(it - 1) { "" } }
    }
}
