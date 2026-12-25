package de.onemultimedia.onestream

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Titel zum Hören ohne Internet. Die Dateien liegen im geschützten Speicher der App und verschwinden mit ihr.
 * Was unterbrochen wurde, bleibt vorgemerkt und wird beim nächsten Öffnen weitergeladen. Alle öffentlichen Aufrufe im UI-Thread.
 */
object Downloads {
    private lateinit var app: Context
    private lateinit var dir: File
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    /** Fertige Dateien nach Adresse des Titels, damit beim Zeichnen nichts vom Gerät gelesen wird. */
    private val done = HashSet<String>()
    /** Ein Auftrag mit Fortschritt in Prozent. Wird er abgebrochen, steht er nicht mehr in der Liste und hört von selbst auf. */
    private class Job(val url: String, val cover: String, val part: File) { var pct = 0 }
    private val active = HashMap<String, Job>()
    private var count = 0
    var onChange: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private fun prefs() = app.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private fun file(url: String) = File(dir, Img.name(url))

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        dir = File(app.noBackupFilesDir, "musik").apply { mkdirs() }
        dir.list()?.forEach { if (it.endsWith(".teil")) File(dir, it).delete() else done += it }
    }

    fun has(t: Track) = Img.name(t.url) in done
    fun progress(t: Track): Int? = active[t.url]?.pct
    /** Datei auf dem Gerät, sonst die Adresse im Netz. */
    fun source(t: Track): String = if (has(t)) Uri.fromFile(file(t.url)).toString() else t.url
    /** Nur was auf der Website noch freigegeben ist. */
    fun tracks(): List<Track> = (Library.tracks + Library.books.flatMap { it.tracks } + Library.podcasts).filter(::has)
    fun bytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0

    private fun wanted(): Set<String> = prefs().getStringSet("offen", emptySet()) ?: emptySet()
    private fun want(url: String, on: Boolean) = prefs().edit().putStringSet("offen", if (on) wanted() + url else wanted() - url).apply()

    fun add(list: List<Track>) {
        for (t in list) if (!has(t) && t.url !in active) {
            val j = Job(t.url, t.cover, File(dir, "${count++}.teil"))
            active[t.url] = j; want(t.url, true); pool.execute { load(j) }
        }
        onChange?.invoke()
    }

    fun remove(list: List<Track>) {
        for (t in list) { active.remove(t.url); want(t.url, false); if (done.remove(Img.name(t.url))) file(t.url).delete() }
        onChange?.invoke()
    }

    /** Nach dem Laden des Katalogs: Unterbrochenes fortsetzen, zurückgezogene Titel vom Gerät nehmen. */
    fun resume(catalogFresh: Boolean) {
        val all = Library.tracks + Library.books.flatMap { it.tracks } + Library.podcasts
        if (all.isEmpty()) return
        if (catalogFresh) {
            val names = all.mapTo(HashSet()) { Img.name(it.url) }
            for (n in done.filter { it !in names }) { done -= n; File(dir, n).delete() }
        }
        val open = wanted()
        if (open.isNotEmpty()) add(all.filter { it.url in open })
    }

    private fun running(j: Job) = active[j.url] === j

    private fun load(j: Job) {
        val url = j.url
        val part = j.part
        var error: Exception? = null
        for (attempt in 1..3) {
            if (!onMain { running(j) }) return
            try { fetch(j); error = null; break } catch (e: Exception) { error = e; part.delete() }
            if (attempt < 3) Thread.sleep(2000)
        }
        if (error == null && j.cover.isNotEmpty()) Img.keep(j.cover)
        main.post {
            if (!running(j)) { part.delete(); return@post }
            active.remove(url)
            if (error == null && part.renameTo(file(url))) { done += Img.name(url); want(url, false) }
            else {
                part.delete()
                val full = dir.usableSpace < 20_000_000
                if (full) want(url, false)
                onError?.invoke(if (full) "Der Speicher auf dem Handy ist voll." else "Download unterbrochen. Er geht weiter, wenn du die App wieder öffnest.")
            }
            onChange?.invoke()
        }
    }

    private fun onMain(check: () -> Boolean): Boolean {
        val f = java.util.concurrent.FutureTask(check)
        main.post(f)
        return f.get()
    }

    private fun fetch(j: Job) {
        val c = Net.open(j.url)
        try {
            if (c.responseCode != 200) throw Net.Status(c.responseCode)
            val size = c.contentLengthLong
            var got = 0L
            var shown = 0
            c.inputStream.use { i ->
                j.part.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n); got += n
                        val pct = if (size > 0) (got * 100 / size).toInt() else 0
                        if (pct >= shown + 5) {
                            shown = pct
                            if (!onMain { running(j).also { if (it) { j.pct = pct; onChange?.invoke() } } }) return
                        }
                    }
                }
            }
            if (got == 0L || (size > 0 && got != size)) throw IOException("unvollständig")
        } finally { c.disconnect() }
    }
}
