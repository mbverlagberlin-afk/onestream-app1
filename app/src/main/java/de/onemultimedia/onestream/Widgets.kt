package de.onemultimedia.onestream

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/** Widgets für den Startbildschirm: der Player und ein Knopf für OneBerlinRadio. */
abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.update(ctx, true)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, size: Bundle) = Widgets.update(ctx, true)

    override fun onReceive(ctx: Context, i: Intent) {
        when (i.action) {
            Widgets.TOGGLE -> if (Playback.playing) Playback.toggle(ctx) else Widgets.start(ctx, Widgets.TOGGLE)
            Widgets.RADIO -> if (Playback.playing && Playback.mode == Playback.Mode.RADIO) Playback.toggle(ctx) else Widgets.start(ctx, Widgets.RADIO)
            Widgets.NEXT -> Playback.next()
            Widgets.PREV -> Playback.prev()
            else -> super.onReceive(ctx, i)
        }
    }
}

class PlayerWidget : BaseWidget()
class RadioWidget : BaseWidget()

object Widgets {
    const val TOGGLE = "klangblick.TOGGLE"
    const val RADIO = "klangblick.RADIO"
    const val NEXT = "klangblick.NEXT"
    const val PREV = "klangblick.PREV"
    private var shown = ""

    /** Startet die Wiedergabe, auch wenn die App gerade nicht offen ist. */
    fun start(ctx: Context, action: String) {
        ctx.startForegroundService(Intent(ctx, PlayerService::class.java).setAction(action))
    }

    private fun click(ctx: Context, action: String): PendingIntent = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, PlayerWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Zeichnet neu, aber nur wenn sich etwas Sichtbares geändert hat. */
    fun update(c: Context, force: Boolean = false) {
        val ctx = c.applicationContext
        val m = AppWidgetManager.getInstance(ctx) ?: return
        val last = if (Playback.mode == Playback.Mode.NONE) Playback.last(ctx) else null
        val title = Playback.title.ifEmpty { last?.title ?: Radio.NAME }
        val sub = Playback.status.ifEmpty { Playback.subtitle.ifEmpty { last?.let { "Weiterhören" } ?: "Live hören" } }
        val cover = Playback.cover.ifEmpty { last?.cover ?: Radio.LOGO }
        val station = Playback.station?.let { StationLogos.of(it.name) }
        val key = listOf(title, sub, cover, Playback.playing, Playback.mode).joinToString("|")
        if (key == shown && !force) return
        shown = key
        val players = m.getAppWidgetIds(ComponentName(ctx, PlayerWidget::class.java))
        val radios = m.getAppWidgetIds(ComponentName(ctx, RadioWidget::class.java))
        if (radios.isNotEmpty()) m.updateAppWidget(radios, radio(ctx))
        if (players.isEmpty()) return
        val own = station?.takeIf { cover.isEmpty() || Playback.mode == Playback.Mode.STATION }
        fun draw(pic: Bitmap?, logo: StationLogos.Logo?) = players.forEach { id ->
            val width = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            m.updateAppWidget(id, player(ctx, title, sub, pic, logo, width in 1..289))
        }
        draw(null, own)
        if (own == null) {
            Img.init(ctx)
            // Das Bild kommt später dazu, wenn dann noch dasselbe läuft
            Img.bitmap(cover, 240) { b -> if (b != null && shown == key) draw(round(b), null) }
        }
    }

    private fun player(ctx: Context, title: String, sub: String, pic: Bitmap?, logo: StationLogos.Logo?, narrow: Boolean) = RemoteViews(ctx.packageName, R.layout.widget_player).apply {
        setTextViewText(R.id.title, title); setTextViewText(R.id.sub, sub)
        if (pic != null) setImageViewBitmap(R.id.cover, pic) else setImageViewResource(R.id.cover, logo?.res ?: R.drawable.ic_notify)
        setInt(R.id.cover, "setBackgroundResource", if (logo == null) R.drawable.w_brand_small else if (logo.dark) R.drawable.w_black else R.drawable.w_white)
        val pad = if (pic != null) 0 else (6 * ctx.resources.displayMetrics.density).toInt()
        setViewPadding(R.id.cover, pad, pad, pad, pad)
        val music = if (Playback.mode == Playback.Mode.MUSIC) View.VISIBLE else View.GONE
        setViewVisibility(R.id.prev, if (narrow) View.GONE else music) // im schmalen Widget braucht der Titel den Platz
        setViewVisibility(R.id.next, music)
        setImageViewResource(R.id.play, if (Playback.playing) R.drawable.i_pause else R.drawable.i_play_arrow)
        setContentDescription(R.id.play, if (Playback.playing) "Pause" else "Abspielen")
        setOnClickPendingIntent(R.id.play, click(ctx, TOGGLE)); setOnClickPendingIntent(R.id.prev, click(ctx, PREV)); setOnClickPendingIntent(R.id.next, click(ctx, NEXT))
        setOnClickPendingIntent(R.id.box, open(ctx))
    }

    private fun radio(ctx: Context) = RemoteViews(ctx.packageName, R.layout.widget_radio).apply {
        val on = Playback.playing && Playback.mode == Playback.Mode.RADIO
        setTextViewText(R.id.sub, if (!on) "Live hören" else Playback.status.ifEmpty { Playback.title })
        setImageViewResource(R.id.play, if (on) R.drawable.i_pause else R.drawable.i_play_arrow)
        setContentDescription(R.id.play, if (on) "Radio anhalten" else "Radio abspielen")
        setOnClickPendingIntent(R.id.play, click(ctx, RADIO)); setOnClickPendingIntent(R.id.box, open(ctx))
    }

    private fun round(b: Bitmap): Bitmap {
        val s = 240
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val k = s.toFloat() / minOf(b.width, b.height)
        val shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate((s - b.width * k) / 2, (s - b.height * k) / 2) })
        Canvas(out).drawRoundRect(0f, 0f, s.toFloat(), s.toFloat(), s * .2f, s * .2f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
        return out
    }
}
