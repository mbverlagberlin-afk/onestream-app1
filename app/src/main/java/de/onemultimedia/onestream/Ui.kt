package de.onemultimedia.onestream

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Farben, Formen und Bausteine der Oberfläche. */
class Ui(private val act: Activity) {
    val page = act.getColor(R.color.page)
    val card = act.getColor(R.color.card)
    val card2 = act.getColor(R.color.card2)
    val ink = act.getColor(R.color.ink)
    val muted = act.getColor(R.color.muted)
    val accent = act.getColor(R.color.accent)
    private val brandA = act.getColor(R.color.brand_a)
    private val brandB = act.getColor(R.color.brand_b)
    private val brandC = act.getColor(R.color.brand_c)
    private val brandD = act.getColor(R.color.brand_d)
    private val normal = act.resources.getFont(R.font.text)
    private val bold = act.resources.getFont(R.font.fett)
    private val italic = act.resources.getFont(R.font.kursiv)

    fun dp(v: Int) = (v * act.resources.displayMetrics.density + 0.5f).toInt()
    fun lp(w: Int, h: Int, weight: Float = 0f, top: Int = 0, end: Int = 0, start: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(if (w > 0) dp(w) else w, if (h > 0) dp(h) else h, weight).apply { topMargin = dp(top); marginEnd = dp(end); marginStart = dp(start); bottomMargin = dp(bottom) }

    fun bg(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    fun brand(radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(brandA, brandB, brandC)).apply { cornerRadius = dp(radius).toFloat() }
    /** Große Fläche für das Radio, mit Blau wie auf der Website. */
    fun stage(radius: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(brandA, brandB, brandC, brandD)).apply { cornerRadius = dp(radius).toFloat() }
    /** Zarter Farbschein hinter Seite und Player. */
    fun glow(vararg colors: String) = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors.map(Color::parseColor).toIntArray())
    fun ripple(under: GradientDrawable, radius: Int) = RippleDrawable(ColorStateList.valueOf(0x337A3CFF), under, bg(Color.WHITE, radius))

    fun col(gravity: Int = Gravity.NO_GRAVITY) = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; this.gravity = gravity }
    fun row() = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    fun text(t: String, size: Float, color: Int = ink, strong: Boolean = false, lines: Int = 0) = TextView(act).apply {
        text = t; textSize = size; setTextColor(color); typeface = if (strong) bold else normal
        if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
    }

    /** Schriftzug wie im Logo: OneBerlin in Tinte, Music kursiv im Farbverlauf. */
    fun wordmark(size: Float) = row().apply {
        contentDescription = "OneBerlinMusic"
        addView(text("OneBerlin", size, ink, true, 1).apply { letterSpacing = -.04f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
        addView(text("Music", size, brandB, true, 1).apply {
            typeface = italic; letterSpacing = -.04f; setPadding(0, 0, dp(3), 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            paint.shader = LinearGradient(0f, 0f, paint.measureText("Music"), 0f, intArrayOf(brandA, brandB, brandC), null, Shader.TileMode.CLAMP)
        })
    }

    fun heading(t: String) = text(t, 20f, ink, true).apply { setPadding(0, dp(28), 0, dp(12)); isAccessibilityHeading(this) }
    fun title(t: String) = text(t, 28f, ink, true).apply { isAccessibilityHeading(this) }
    private fun isAccessibilityHeading(v: View) { if (android.os.Build.VERSION.SDK_INT >= 28) v.isAccessibilityHeading = true }
    fun para(t: String) = text(t, 15f, muted).apply { setLineSpacing(0f, 1.2f); setPadding(0, dp(8), 0, dp(8)) }

    fun symbol(res: Int, color: Int) = ImageView(act).apply { setImageResource(res); imageTintList = ColorStateList.valueOf(color); scaleType = ImageView.ScaleType.FIT_CENTER }

    fun <T : View> asButton(v: T, desc: String? = null, click: () -> Unit): T = v.apply {
        if (desc != null) contentDescription = desc
        isFocusable = true
        setOnClickListener { click() }
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        }
    }

    fun iconButton(res: Int, desc: String, color: Int = ink, pad: Int = 12, click: () -> Unit) =
        asButton(symbol(res, color).apply { setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); background = ripple(bg(Color.TRANSPARENT, 40), 40) }, desc, click)

    fun roundButton(res: Int, desc: String, fill: Int, color: Int, pad: Int, click: () -> Unit) =
        asButton(symbol(res, color).apply { setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); background = ripple(bg(fill, 60), 60) }, desc, click)

    /** Großer Knopf über die ganze Breite: mit Farbverlauf für das Wichtigste, sonst ruhig. */
    fun button(t: String, primary: Boolean = true, click: () -> Unit) = asButton(text(t, 16f, if (primary) Color.WHITE else ink, true).apply {
        gravity = Gravity.CENTER; setPadding(dp(20), dp(15), dp(20), dp(15))
        background = ripple(if (primary) brand(28) else bg(card2, 28), 28)
    }, null, click)

    fun chip(t: String, on: Boolean, click: () -> Unit) = asButton(text(t, 14f, if (on) Color.WHITE else ink, true).apply {
        gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0); minHeight = dp(44)
        background = ripple(bg(if (on) ink else card2, 22), 22); isSelected = on
    }, null, click)

    /** Cover mit runden Ecken. Ohne Bild erscheint eine farbige Fläche mit Symbol, je Name in einer anderen Farbe. */
    fun cover(url: String, name: String, radius: Int, px: Int, icon: Int = R.drawable.i_music_note): FrameLayout {
        val box = FrameLayout(act).apply { background = gradientFor(name, radius); clipToOutline = true }
        val note = symbol(icon, 0xCCFFFFFF.toInt())
        box.addView(note, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        val img = ImageView(act).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        box.addView(img, FrameLayout.LayoutParams(-1, -1))
        Img.load(img, url, px) { note.visibility = View.GONE }
        return box
    }

    private val pairs = listOf("#7A3CFF" to "#D01C93", "#D01C93" to "#EE2A46", "#2F6BFF" to "#7A3CFF", "#B51FB0" to "#EE2A46", "#5B35F0" to "#C81FA0", "#1F6FE0" to "#8A3CFF")
    fun gradientFor(name: String, radius: Int): GradientDrawable {
        val (a, b) = pairs[(name.hashCode() and 0x7fffffff) % pairs.size]
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(a), Color.parseColor(b))).apply { cornerRadius = dp(radius).toFloat() }
    }

    /** Reihe zum seitlichen Wischen, bis an den Bildschirmrand. */
    fun strip(items: List<View>, gap: Int): View {
        val r = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(20), 0, dp(20) - dp(gap), 0) }
        items.forEach { v -> r.addView(v, (v.layoutParams as? LinearLayout.LayoutParams ?: lp(-2, -2)).apply { marginEnd = dp(gap) }) }
        return HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false; addView(r)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { marginStart = -dp(20); marginEnd = -dp(20) }
        }
    }
}
