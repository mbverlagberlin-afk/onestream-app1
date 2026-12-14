package de.onemultimedia.onestream

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** Eigene Symbole, gezeichnet in einem 24x24-Raster (keine Emojis, wirkt wie bei den großen Apps). */
class Icon(private val kind: Kind, private var tint: Int) : Drawable() {
    enum class Kind { HOME, SEARCH, RADIO, PERSON, PLAY, PAUSE, NEXT, PREV, DOWN, BACK, LOCK, STOP, PODCAST, STAR }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        fill.color = tint; line.color = tint
        c.save()
        c.translate(b.left.toFloat(), b.top.toFloat())
        val sc = minOf(b.width(), b.height()) / 24f
        c.scale(sc, sc)
        line.strokeWidth = 2.2f
        when (kind) {
            Kind.HOME -> {
                val p = Path()
                p.moveTo(12f, 3f); p.lineTo(2.5f, 11.5f); p.lineTo(5.5f, 11.5f); p.lineTo(5.5f, 20f)
                p.lineTo(10f, 20f); p.lineTo(10f, 14f); p.lineTo(14f, 14f); p.lineTo(14f, 20f)
                p.lineTo(18.5f, 20f); p.lineTo(18.5f, 11.5f); p.lineTo(21.5f, 11.5f); p.close()
                c.drawPath(p, fill)
            }
            Kind.SEARCH -> {
                line.strokeWidth = 2.5f
                c.drawCircle(10.5f, 10.5f, 6.3f, line)
                c.drawLine(15.3f, 15.3f, 20.5f, 20.5f, line)
            }
            Kind.RADIO -> {
                c.drawCircle(12f, 12f, 2.4f, fill)
                line.strokeWidth = 2f
                c.drawArc(RectF(6.5f, 6.5f, 17.5f, 17.5f), -45f, 90f, false, line)
                c.drawArc(RectF(6.5f, 6.5f, 17.5f, 17.5f), 135f, 90f, false, line)
                c.drawArc(RectF(2.5f, 2.5f, 21.5f, 21.5f), -45f, 90f, false, line)
                c.drawArc(RectF(2.5f, 2.5f, 21.5f, 21.5f), 135f, 90f, false, line)
            }
            Kind.PERSON -> {
                c.drawCircle(12f, 8f, 4.2f, fill)
                c.drawArc(RectF(4f, 14f, 20f, 30f), 180f, 180f, true, fill)
            }
            Kind.PLAY -> {
                val p = Path(); p.moveTo(7f, 4f); p.lineTo(7f, 20f); p.lineTo(20f, 12f); p.close(); c.drawPath(p, fill)
            }
            Kind.PAUSE -> {
                c.drawRoundRect(RectF(6f, 4.5f, 10.5f, 19.5f), 1.2f, 1.2f, fill)
                c.drawRoundRect(RectF(13.5f, 4.5f, 18f, 19.5f), 1.2f, 1.2f, fill)
            }
            Kind.PODCAST -> {
                c.drawRoundRect(RectF(9f, 3f, 15f, 13.5f), 3f, 3f, fill)
                line.strokeWidth = 2f
                c.drawArc(RectF(5.5f, 7.5f, 18.5f, 18f), 0f, 180f, false, line)
                c.drawLine(12f, 18f, 12f, 21.5f, line)
                c.drawLine(8.5f, 21.5f, 15.5f, 21.5f, line)
            }
            Kind.STAR -> {
                val p = Path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 10f else 4.4f
                    val a = Math.toRadians(-90.0 + i * 36.0)
                    val x = (12 + r * Math.cos(a)).toFloat(); val y = (12.5 + r * Math.sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close(); c.drawPath(p, fill)
            }
            Kind.STOP -> c.drawRoundRect(RectF(6f, 6f, 18f, 18f), 2f, 2f, fill)
            Kind.NEXT -> {
                val p = Path(); p.moveTo(5f, 5.5f); p.lineTo(5f, 18.5f); p.lineTo(15f, 12f); p.close(); c.drawPath(p, fill)
                c.drawRoundRect(RectF(16.5f, 5.5f, 19f, 18.5f), 1f, 1f, fill)
            }
            Kind.PREV -> {
                val p = Path(); p.moveTo(19f, 5.5f); p.lineTo(19f, 18.5f); p.lineTo(9f, 12f); p.close(); c.drawPath(p, fill)
                c.drawRoundRect(RectF(5f, 5.5f, 7.5f, 18.5f), 1f, 1f, fill)
            }
            Kind.DOWN -> {
                line.strokeWidth = 2.6f
                val p = Path(); p.moveTo(5f, 9f); p.lineTo(12f, 16f); p.lineTo(19f, 9f); c.drawPath(p, line)
            }
            Kind.BACK -> {
                line.strokeWidth = 2.6f
                val p = Path(); p.moveTo(15f, 4.5f); p.lineTo(7.5f, 12f); p.lineTo(15f, 19.5f); c.drawPath(p, line)
            }
            Kind.LOCK -> {
                c.drawRoundRect(RectF(5.5f, 10.5f, 18.5f, 21f), 2.2f, 2.2f, fill)
                line.strokeWidth = 2.2f
                c.drawArc(RectF(8f, 3f, 16f, 14f), 180f, 180f, false, line)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
