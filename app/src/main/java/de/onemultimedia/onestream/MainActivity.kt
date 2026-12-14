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
        playBtn = Button(this).apply {
            textSize = 54f; setTextColor(navy); isAllCaps = false
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { toggle() }
        }
        content.addView(playBtn, LinearLayout.LayoutParams(dp(170), dp(170)).apply { topMargin = dp(40); bottomMargin = dp(24) })
        showView = TextView(this).apply { textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        content.addView(showView)
        statusView = TextView(this).apply { textSize = 15f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(6)) }
        content.addView(statusView)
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
        showView.text = if (RadioState.playing) RadioState.show else ""
        statusView.text = if (RadioState.playing) RadioState.status else "Tippe auf Play und hör das Programm live."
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
