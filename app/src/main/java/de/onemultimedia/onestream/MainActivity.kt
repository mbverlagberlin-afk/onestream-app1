package de.onemultimedia.onestream

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val navy = Color.parseColor("#07122C")
    private val teal = Color.parseColor("#2EC4B6")
    private val soft = Color.parseColor("#9FB0CC")

    private lateinit var content: LinearLayout
    private lateinit var playBtn: Button
    private lateinit var statusView: TextView
    private lateinit var showView: TextView
    private lateinit var coverView: ImageView
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var nextView: TextView
    private var shownCover = ""
    private lateinit var scheduleBox: LinearLayout
    private var update: Updater.Update? = null
    private var playCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(32))
        }
        scroll.addView(content)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)
        build()
        RadioState.onChange = { refresh() }
        refresh()
        loadProgram()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Thread { Ads.refresh(this) }.start()
        Thread {
            val u = Updater.check(this)
            if (u != null) runOnUiThread { update = u; build(); refresh() }
        }.start()
    }

    override fun onDestroy() {
        RadioState.onChange = null
        super.onDestroy()
    }

    private fun build() {
        content.removeAllViews()
        content.addView(TextView(this).apply {
            text = "OneStream"; textSize = 30f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        content.addView(TextView(this).apply {
            text = "OneBerlinRadio – live"; textSize = 15f; setTextColor(soft); gravity = Gravity.CENTER
        })
        update?.let { u ->
            content.addView(Button(this).apply {
                text = "⬆  Update ${u.version} jetzt installieren"; isAllCaps = false; setTextColor(Color.WHITE)
                background = round(Color.parseColor("#12295A"), 14)
                setOnClickListener {
                    Updater.begin(this@MainActivity, u, { s -> statusView.text = s }) { toast("Das Update konnte nicht geladen werden.") }
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        }
        coverView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = round(Color.parseColor("#12295A"), 18)
            clipToOutline = true
            visibility = View.GONE
        }
        content.addView(coverView, LinearLayout.LayoutParams(dp(260), dp(260)).apply { topMargin = dp(28) })
        titleView = TextView(this).apply { textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }
        content.addView(titleView)
        artistView = TextView(this).apply { textSize = 15f; setTextColor(soft); gravity = Gravity.CENTER }
        content.addView(artistView)
        playBtn = Button(this).apply {
            textSize = 40f; setTextColor(navy); isAllCaps = false
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { toggle() }
        }
        content.addView(playBtn, LinearLayout.LayoutParams(dp(110), dp(110)).apply { topMargin = dp(20); bottomMargin = dp(14) })
        showView = TextView(this).apply { textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(teal); gravity = Gravity.CENTER }
        content.addView(showView)
        statusView = TextView(this).apply { textSize = 14f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(4)) }
        content.addView(statusView)
        nextView = TextView(this).apply { textSize = 13f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
        content.addView(nextView)
        scheduleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(scheduleBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(28) })
        adSlot()
        content.addView(TextView(this).apply {
            text = "Datenschutz"; textSize = 14f; setTextColor(teal); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, dp(4))
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://oneberlinmedia.de/datenschutz/"))) }
        })
        content.addView(TextView(this).apply {
            text = "Version ${Updater.currentVersion(this@MainActivity)}"; textSize = 12f; setTextColor(soft); gravity = Gravity.CENTER
        })
    }

    private fun refresh() {
        if (!::playBtn.isInitialized) return
        playBtn.text = if (RadioState.playing) "■" else "▶"
        showView.text = RadioState.show
        titleView.text = RadioState.title
        artistView.text = listOf(RadioState.artist, RadioState.album).filter { it.isNotEmpty() }.joinToString(" · ")
        statusView.text = if (RadioState.playing) RadioState.status else "Tippe auf Play und hör das Programm live."
        nextView.text = if (RadioState.next.isEmpty()) "" else "Als Nächstes: " + RadioState.next.joinToString("  •  ")
        val c = RadioState.cover
        if (c.isEmpty()) { coverView.visibility = View.GONE; shownCover = "" }
        else if (c != shownCover) {
            shownCover = c
            Thread {
                val b = Radio.image(c)
                runOnUiThread { if (b != null && shownCover == c) { coverView.setImageBitmap(b); coverView.visibility = View.VISIBLE } }
            }.start()
        }
    }

    /** Zeigt schon beim Öffnen, was gerade läuft, und lädt den Sendeplan. */
    private fun loadProgram() {
        Thread {
            if (!RadioState.playing) {
                val n = Radio.fetchNow()
                if (n != null) {
                    RadioState.show = n.show
                    RadioState.track(n.title, n.artist, n.album, n.cover, n.next)
                }
            }
            val slots = Radio.schedule()
            runOnUiThread { renderSchedule(slots) }
        }.start()
    }

    private fun renderSchedule(slots: List<Radio.Slot>) {
        scheduleBox.removeAllViews()
        if (slots.isEmpty()) return
        scheduleBox.addView(TextView(this).apply {
            text = "SENDEPLAN"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(teal); letterSpacing = 0.08f
            setPadding(dp(4), 0, 0, dp(6))
        })
        val cal = java.util.Calendar.getInstance()
        val today = ((cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        fun min(t: String) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        for (s in slots.sortedBy { it.start }) {
            val live = today in s.days && nowMin >= min(s.start) && nowMin < min(s.end)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(if (live) Color.parseColor("#12394F") else Color.parseColor("#0B1B3F"), 14)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            row.addView(TextView(this).apply {
                text = s.title + if (live) "  ● live" else ""
                textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(if (live) teal else Color.WHITE)
            })
            row.addView(TextView(this).apply {
                text = Radio.dayLabel(s.days) + " · " + s.start + "–" + s.end + " Uhr" + if (s.host.isNotEmpty()) " · mit ${s.host}" else ""
                textSize = 13f; setTextColor(soft)
            })
            scheduleBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    private fun toggle() {
        if (RadioState.playing) {
            RadioService.stop(this)
        } else {
            RadioState.update(playing = true, status = "Verbinde …")
            RadioService.start(this)
            playCount++
            if (playCount % 2 == 0) fullScreenAd()
        }
    }

    /** Gekennzeichnete Partnerwerbung (Awin) unter dem Player. */
    private fun adSlot() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; visibility = View.GONE }
        box.addView(TextView(this).apply { text = "Anzeige"; textSize = 11f; setTextColor(soft); gravity = Gravity.CENTER })
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        box.addView(img, LinearLayout.LayoutParams(dp(300), dp(250)).apply { topMargin = dp(4) })
        content.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(28) })
        Thread {
            val ad = Ads.pick()
            val bmp = Ads.bitmap(ad) ?: return@Thread
            runOnUiThread {
                if (box.parent == null) return@runOnUiThread
                img.setImageBitmap(bmp)
                img.contentDescription = "Anzeige: ${ad.alt}"
                img.setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.click))) } catch (_: Exception) {} }
                box.visibility = View.VISIBLE
            }
        }.start()
    }

    /** Vollbild-Anzeige bei jedem zweiten Start des Radios, sofort schließbar. */
    private fun fullScreenAd() {
        Thread {
            val ad = Ads.pickBig()
            val bmp = Ads.bitmap(ad) ?: return@Thread
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val d = Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    setBackgroundColor(navy); setPadding(dp(16), dp(16), dp(16), dp(16))
                }
                col.addView(TextView(this).apply { text = "Anzeige"; textSize = 12f; setTextColor(soft); gravity = Gravity.CENTER })
                col.addView(ImageView(this).apply {
                    setImageBitmap(bmp); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "Anzeige: ${ad.alt}"
                    setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ad.click))) } catch (_: Exception) {} }
                }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8); bottomMargin = dp(12) })
                col.addView(Button(this).apply {
                    text = "✕  Schließen"; isAllCaps = false; textSize = 16f; setTextColor(navy)
                    background = round(teal, 14); setOnClickListener { d.dismiss() }
                }, LinearLayout.LayoutParams(-1, -2))
                d.setContentView(col)
                d.show()
            }
        }.start()
    }

    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}
