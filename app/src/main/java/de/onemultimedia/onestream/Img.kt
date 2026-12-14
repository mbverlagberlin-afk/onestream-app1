package de.onemultimedia.onestream

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Bilder: verkleinert geladen, im Speicher und auf dem Gerät zwischengespeichert, damit nichts doppelt geholt wird. */
object Img {
    private lateinit var dir: File
    private val pool = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())
    private val mem = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun init(ctx: Context) {
        if (!::dir.isInitialized) { dir = File(ctx.applicationContext.cacheDir, "img"); dir.mkdirs() }
    }

    private fun name(url: String): String =
        MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Blockierend (für Hintergrund-Threads): holt das Bild höchstens maxPx breit. */
    fun get(url: String, maxPx: Int): Bitmap? {
        if (url.isEmpty() || !::dir.isInitialized) return null
        val key = "$url@$maxPx"
        synchronized(mem) { mem.get(key)?.let { return it } }
        return try {
            val f = File(dir, name(url))
            if (!f.exists() || f.length() == 0L) {
                val tmp = File(dir, name(url) + ".tmp")
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 10000
                c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                tmp.renameTo(f)
            }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= maxPx && o.outHeight / (s * 2) >= maxPx) s *= 2
            val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            if (b != null) synchronized(mem) { mem.put(key, b) }
            b
        } catch (_: Exception) { null }
    }

    fun load(view: ImageView, url: String, maxPx: Int = 400, done: (() -> Unit)? = null) {
        view.tag = url
        if (url.isEmpty()) { view.setImageDrawable(null); return }
        synchronized(mem) { mem.get("$url@$maxPx") }?.let { view.setImageBitmap(it); done?.invoke(); return }
        view.setImageDrawable(null)
        pool.execute {
            val b = get(url, maxPx) ?: return@execute
            main.post { if (view.tag == url) { view.setImageBitmap(b); done?.invoke() } }
        }
    }
}
