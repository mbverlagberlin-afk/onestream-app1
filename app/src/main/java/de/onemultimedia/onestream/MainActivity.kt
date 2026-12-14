package de.onemultimedia.onestream

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val bg = Color.parseColor("#081530")
    private val surface = Color.parseColor("#14213A")
    private val surface2 = Color.parseColor("#1E2A43")
    private val teal = Color.parseColor("#D4AF37")
    private val soft = Color.parseColor("#B9C6E3")
    private val white = Color.WHITE

    private lateinit var body: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var mini: LinearLayout
    private lateinit var miniTitle: TextView
    private lateinit var miniSub: TextView
    private lateinit var miniBtn: ImageView
    private lateinit var miniCover: ImageView
    private lateinit var miniBar: SeekBar
    private val navIcons = ArrayList<ImageView>()
    private val navLabels = ArrayList<TextView>()
    private var tab = 0
    private var update: Updater.Update? = null
    private val ui = Handler(Looper.getMainLooper())
    private var detail = false
    private var radioView = false
    private var homeView = false

    // Radio-Ansicht
    private var radioCover: ImageView? = null
    private var radioTitle: TextView? = null
    private var radioArtist: TextView? = null
    private var radioShow: TextView? = null
    private var radioStatus: TextView? = null
    private var radioNext: TextView? = null
    private var radioBtn: ImageView? = null
    private var shownCover = ""
    private var scheduleBox: LinearLayout? = null
    private var stationBox: LinearLayout? = null

    private fun radioImg(): String = RadioState.cover.ifEmpty { Radio.LOGO }

    private val showAds: Boolean get() = !Session.isPremium(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Img.init(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0B1F44"), Color.parseColor("#081530"))) }
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        body = FrameLayout(this)
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(buildMini(), LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(8), 0, dp(8), dp(4)) })
        root.addView(buildNav(), LinearLayout.LayoutParams(-1, dp(60)))
        setContentView(root)
        RadioState.onChange = { onPlayerChange() }
        TrackState.onChange = { onPlayerChange() }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Thread { Ads.refresh(this) }.start()
        Thread {
            val u = Updater.check(this)
            if (u != null) runOnUiThread { update = u; if (tab == 4) select(4) }
        }.start()
        select(0)
        ui.post(object : Runnable {
            override fun run() { tick(); ui.postDelayed(this, 500) }
        })
    }

    override fun onDestroy() {
        RadioState.onChange = null; TrackState.onChange = null
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (detail) { detail = false; select(tab) } else super.onBackPressed()
    }

    // ---------- Gerüst ----------

    private fun buildNav(): View {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.parseColor("#060F26")) }
        val items = listOf(Icon.Kind.HOME to "Start", Icon.Kind.SEARCH to "Suche", Icon.Kind.RADIO to "Radio", Icon.Kind.PODCAST to "Podcasts", Icon.Kind.PERSON to "Konto")
        items.forEachIndexed { i, (k, l) ->
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setOnClickListener { detail = false; select(i) } }
            val ic = ImageView(this).apply { setImageDrawable(Icon(k, soft)) }
            val tv = TextView(this).apply { text = l; textSize = 11f; setTextColor(soft); gravity = Gravity.CENTER }
            col.addView(ic, LinearLayout.LayoutParams(dp(24), dp(24)))
            col.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) })
            navIcons.add(ic); navLabels.add(tv)
            bar.addView(col, LinearLayout.LayoutParams(0, -1, 1f))
        }
        return bar
    }

    private val navKinds = listOf(Icon.Kind.HOME, Icon.Kind.SEARCH, Icon.Kind.RADIO, Icon.Kind.PODCAST, Icon.Kind.PERSON)

    private fun buildMini(): View {
        mini = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = round(surface2, 10); visibility = View.GONE }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(4)) }
        miniCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface, 6); clipToOutline = true }
        row.addView(miniCover, LinearLayout.LayoutParams(dp(44), dp(44)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(6), 0) }
        miniTitle = TextView(this).apply { textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
        miniSub = TextView(this).apply { textSize = 12f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END }
        col.addView(miniTitle); col.addView(miniSub)
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val prev = ImageView(this).apply { setImageDrawable(Icon(Icon.Kind.PREV, white)); setPadding(dp(8), dp(8), dp(8), dp(8)); setOnClickListener { if (TrackState.active) TrackService.send(this@MainActivity, TrackService.PREV) } }
        miniBtn = ImageView(this).apply { setPadding(dp(8), dp(8), dp(8), dp(8)); background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(white) }; setOnClickListener { miniToggle() } }
        val nxt = ImageView(this).apply { setImageDrawable(Icon(Icon.Kind.NEXT, white)); setPadding(dp(8), dp(8), dp(8), dp(8)); setOnClickListener { if (TrackState.active) TrackService.send(this@MainActivity, TrackService.NEXT) } }
        row.addView(prev, LinearLayout.LayoutParams(dp(40), dp(40)))
        row.addView(miniBtn, LinearLayout.LayoutParams(dp(42), dp(42)).apply { setMargins(dp(4), 0, dp(4), 0) })
        row.addView(nxt, LinearLayout.LayoutParams(dp(40), dp(40)))
        mini.addView(row)
        miniBar = SeekBar(this).apply {
            setPadding(dp(8), 0, dp(8), 0); max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && TrackState.active && TrackState.duration() > 0) TrackService.send(this@MainActivity, TrackService.SEEK, (p / 1000.0 * TrackState.duration()).toInt())
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        mini.addView(miniBar, LinearLayout.LayoutParams(-1, dp(16)))
        return mini
    }

    private fun select(i: Int) {
        tab = i; radioView = false; homeView = false
        navIcons.forEachIndexed { k, v -> v.setImageDrawable(Icon(navKinds[k], if (k == i) white else soft)) }
        navLabels.forEachIndexed { k, t -> t.setTextColor(if (k == i) white else soft); t.setTypeface(null, if (k == i) Typeface.BOLD else Typeface.NORMAL) }
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(24)) }
        sv.addView(content)
        body.removeAllViews(); body.addView(sv)
        when (i) {
            0 -> showHome()
            1 -> showSearch()
            2 -> showRadio()
            3 -> showPodcasts()
            4 -> showAccount()
        }
    }

    private fun onPlayerChange() {
        if (radioView) refreshRadio()
        refreshMini()
        if (detail || tab == 0 || tab == 1) { /* Titelmarkierung wird beim nächsten Öffnen aktualisiert */ }
    }

    private fun tick() {
        val d = TrackState.duration()
        if (TrackState.active) {
            miniBar.visibility = if (d > 0) View.VISIBLE else View.INVISIBLE
            if (d > 0) miniBar.progress = (TrackState.position() * 1000L / d).toInt()
        }
    }

    private fun miniToggle() {
        if (TrackState.active) TrackService.send(this, TrackService.TOGGLE)
        else if (RadioState.playing) RadioService.stop(this)
    }

    private fun refreshMini() {
        val t = TrackState.current
        when {
            TrackState.active && t != null -> {
                mini.visibility = View.VISIBLE
                miniTitle.text = t.title; miniSub.text = t.artist
                miniBtn.setImageDrawable(Icon(if (TrackState.playing) Icon.Kind.PAUSE else Icon.Kind.PLAY, bg))
                Img.load(miniCover, t.cover, 120)
            }
            RadioState.playing -> {
                mini.visibility = View.VISIBLE
                miniTitle.text = RadioState.title.ifEmpty { "OneBerlinRadio" }
                miniSub.text = if (RadioState.title.isEmpty()) "live" else RadioState.artist.ifEmpty { "OneBerlinRadio – live" }
                miniBtn.setImageDrawable(Icon(Icon.Kind.STOP, bg))
                miniBar.visibility = View.INVISIBLE
                Img.load(miniCover, radioImg(), 120)
            }
            else -> mini.visibility = View.GONE
        }
    }

    // ---------- Start ----------

    private fun showHome() {
        homeView = true
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val hello = when { hour < 5 -> "Gute Nacht"; hour < 11 -> "Guten Morgen"; hour < 18 -> "Guten Tag"; else -> "Guten Abend" }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = hello; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(white) }, LinearLayout.LayoutParams(0, -2, 1f))
        val av = TextView(this).apply {
            text = if (Session.loggedIn(this@MainActivity)) Session.name(this@MainActivity).take(1).uppercase().ifEmpty { "•" } else ""
            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(bg); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { select(4) }
        }
        if (!Session.loggedIn(this)) av.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
        head.addView(av, LinearLayout.LayoutParams(dp(38), dp(38)))
        content.addView(head)

        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sections = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(grid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(sections)

        fun render() {
            if (!homeView || detail) return
            renderQuick(grid)
            renderSections(sections)
        }
        val cached = Library.loadCached(this)
        render()
        Thread {
            val r = Library.load(this)
            runOnUiThread {
                if (r.ok) render()
                else if (!cached) { sections.removeAllViews(); sections.addView(para(r.message)); sections.addView(smallButton("Erneut versuchen") { select(0) }) }
            }
        }.start()
        Thread {
            val n = Radio.fetchNow()
            if (n != null && !RadioState.playing) { RadioState.show = n.show; RadioState.track(n.title, n.artist, n.album, n.cover, n.next) }
            runOnUiThread { if (homeView && !detail) renderQuick(grid) }
        }.start()
    }

    private fun renderQuick(grid: LinearLayout) {
        grid.removeAllViews()
        val tiles = ArrayList<View>()
        tiles.add(quickTile(radioImg(), "OneBerlinRadio live", true) { select(2) })
        Library.albums.take(5).forEach { a -> tiles.add(quickTile(a.cover, a.name, false) { openAlbum(a) }) }
        tiles.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { row.addView(it, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }) }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            grid.addView(row)
        }
    }

    private fun quickTile(cover: String, name: String, live: Boolean, onClick: () -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = round(surface2, 8); clipToOutline = true; setOnClickListener { onClick() } }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(surface) }
        box.addView(img, LinearLayout.LayoutParams(dp(48), dp(48)))
        if (live && cover.isEmpty()) img.setImageDrawable(Icon(Icon.Kind.RADIO, bg).also { img.setPadding(dp(14), dp(14), dp(14), dp(14)) })
        else Img.load(img, cover, 150)
        box.addView(TextView(this).apply { text = name; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(white); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(10), 0, dp(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        return box
    }

    private fun renderSections(box: LinearLayout) {
        box.removeAllViews()
        // Radio-Karte
        box.addView(sectionTitle("Jetzt im Radio"))
        box.addView(radioCard())
        if (showAds) addAdTo(box)
        if (Library.albums.isEmpty()) {
            if (!Library.loaded) box.addView(para("Alben werden geladen …"))
            return
        }
        box.addView(sectionTitle("Alben für dich"))
        box.addView(carousel(Library.albums))
        val shownGenres = Library.genres.filter { g -> Library.albums.any { g in it.genres } }
        shownGenres.forEachIndexed { i, g ->
            box.addView(sectionTitle(g))
            box.addView(carousel(Library.albums.filter { g in it.genres }))
            if (showAds && i == 1) addAdTo(box)
        }
        if (showAds && shownGenres.size < 2) addAdTo(box)
    }

    private fun radioCard(): View {
        val card = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = round(surface, 12); setPadding(dp(12), dp(12), dp(12), dp(12)); setOnClickListener { select(2) } }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface2, 8); clipToOutline = true }
        card.addView(img, LinearLayout.LayoutParams(dp(64), dp(64)))
        Img.load(img, radioImg(), 250)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(8), 0) }
        col.addView(TextView(this).apply { text = "● LIVE"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(teal); letterSpacing = 0.1f })
        col.addView(TextView(this).apply { text = RadioState.title.ifEmpty { "OneBerlinRadio" }; textSize = 17f; setTypeface(null, Typeface.BOLD); setTextColor(white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { text = RadioState.artist.ifEmpty { RadioState.show.ifEmpty { "Dein Programm, live" } }; textSize = 13f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
        card.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val play = ImageView(this).apply {
            setImageDrawable(Icon(if (RadioState.playing) Icon.Kind.STOP else Icon.Kind.PLAY, bg)); setPadding(dp(11), dp(11), dp(11), dp(11))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { toggleRadio() }
        }
        card.addView(play, LinearLayout.LayoutParams(dp(46), dp(46)))
        return card
    }

    private fun carousel(list: List<Album>): View {
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        list.forEach { a ->
            val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setOnClickListener { openAlbum(a) } }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface, 8); clipToOutline = true }
            c.addView(img, LinearLayout.LayoutParams(dp(120), dp(120)))
            Img.load(img, a.cover, 350)
            c.addView(TextView(this).apply { text = a.name; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(8), 0, 0) })
            c.addView(TextView(this).apply { text = listOf(a.artist, a.year).filter { it.isNotEmpty() }.joinToString(" · "); textSize = 12f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
            row.addView(c, LinearLayout.LayoutParams(dp(120), -2).apply { rightMargin = dp(12) })
        }
        hs.addView(row)
        return hs
    }

    // ---------- Album ----------

    private fun openAlbum(a: Album) {
        detail = true; homeView = false; radioView = false
        content.removeAllViews()
        val back = ImageView(this).apply { setImageDrawable(Icon(Icon.Kind.BACK, white)); setPadding(dp(6), dp(6), dp(6), dp(6)); setOnClickListener { detail = false; select(tab) } }
        content.addView(back, LinearLayout.LayoutParams(dp(40), dp(40)))
        val cv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface, 6); clipToOutline = true; elevation = dp(12).toFloat() }
        content.addView(cv, LinearLayout.LayoutParams(dp(170), dp(170)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(6) })
        Img.load(cv, a.cover, 600)
        content.addView(TextView(this).apply { text = a.name; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(white); setPadding(0, dp(14), 0, 0) })
        content.addView(TextView(this).apply { text = a.artist; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(white); setPadding(0, dp(4), 0, 0) })
        content.addView(TextView(this).apply {
            text = listOf("Album", a.year, "${a.tracks.size} Titel").filter { it.isNotEmpty() }.joinToString(" · ")
            textSize = 13f; setTextColor(soft)
        })
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, dp(8)) }
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val play = ImageView(this).apply {
            setImageDrawable(Icon(Icon.Kind.PLAY, bg)); setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { playFrom(a.tracks, 0) }
        }
        bar.addView(play, LinearLayout.LayoutParams(dp(58), dp(58)))
        content.addView(bar)
        if (!Session.loggedIn(this)) {
            content.addView(TextView(this).apply {
                text = "Zum Abspielen kostenlos anmelden"; textSize = 13f; setTextColor(teal); setTypeface(null, Typeface.BOLD); setPadding(0, 0, 0, dp(6))
                setOnClickListener { detail = false; select(4) }
            })
        }
        a.tracks.forEachIndexed { i, t ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(10)); setOnClickListener { playFrom(a.tracks, i) }
            }
            val playing = TrackState.active && TrackState.current?.id == t.id
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply { text = t.title; textSize = 16f; setTextColor(if (playing) teal else white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
            col.addView(TextView(this).apply { text = t.artist; textSize = 13f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            if (t.length > 0) row.addView(TextView(this).apply { text = "%d:%02d".format(t.length / 60, t.length % 60); textSize = 13f; setTextColor(soft) })
            content.addView(row)
            if (showAds && i == 3) addAd()
        }
        if (showAds && a.tracks.size <= 3) addAd()
    }

    private fun playFrom(tracks: List<Track>, i: Int) {
        if (tracks.getOrNull(i)?.url.isNullOrEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Kostenlos anmelden")
                .setMessage("Melde dich kostenlos an, dann kannst du alle Alben ganz hören.")
                .setPositiveButton("Anmelden") { _, _ -> detail = false; select(4) }
                .setNegativeButton("Später", null).show()
            return
        }
        TrackService.play(this, tracks, i)
    }

    // ---------- Suche ----------

    private val palette = listOf("#E13300", "#1E3264", "#8D67AB", "#BA5D07", "#477D95", "#148A08", "#DC148C", "#509BF5", "#AF2896", "#0D73EC")

    private fun showSearch() {
        content.addView(TextView(this).apply { text = "Suche"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(white) })
        val input = EditText(this).apply {
            hint = "Was möchtest du hören?"; setHintTextColor(Color.parseColor("#5B6275")); setTextColor(Color.parseColor("#111111")); setSingleLine()
            background = round(white, 8); setPadding(dp(16), dp(13), dp(16), dp(13)); textSize = 15f
            setCompoundDrawablesWithIntrinsicBounds(Icon(Icon.Kind.SEARCH, Color.parseColor("#111111")).also { it.setBounds(0, 0, dp(22), dp(22)) }, null, null, null)
            compoundDrawablePadding = dp(10)
        }
        content.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14); bottomMargin = dp(6) })
        val out = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(out)
        Library.loadCached(this)
        fun run(text: String) {
            out.removeAllViews()
            val s = text.trim().lowercase()
            if (s.length < 2) {
                out.addView(sectionTitle("Alle durchsuchen"))
                val gl = Library.genres
                gl.chunked(2).forEach { pair ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    pair.forEach { g ->
                        val col = Color.parseColor(palette[(g.hashCode() and 0x7fffffff) % palette.size])
                        row.addView(TextView(this).apply {
                            this.text = g; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(white); setPadding(dp(14), dp(12), dp(10), dp(10))
                            background = round(col, 8); setOnClickListener { input.setText(g); input.setSelection(g.length) }
                        }, LinearLayout.LayoutParams(0, dp(92), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                    }
                    if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                    out.addView(row)
                }
                if (gl.isEmpty()) {
                    out.addView(sectionTitle("Alben"))
                    out.addView(para(if (Library.loaded) "Keine Alben." else "Wird geladen …"))
                }
                if (showAds) addAdTo(out)
                return
            }
            val albums = Library.albums.filter { it.name.lowercase().contains(s) || it.artist.lowercase().contains(s) || it.genres.any { g -> g.lowercase().contains(s) } }
            val tracks = Library.albums.flatMap { it.tracks }.filter { it.title.lowercase().contains(s) || it.artist.lowercase().contains(s) || it.genres.any { g -> g.lowercase().contains(s) } }
            if (albums.isEmpty() && tracks.isEmpty()) { out.addView(para("Nichts gefunden.")); return }
            if (albums.isNotEmpty()) {
                out.addView(sectionTitle("Alben"))
                albums.forEach { a -> out.addView(resultRow(a.cover, a.name, "Album · " + a.artist) { openAlbum(a) }) }
            }
            if (tracks.isNotEmpty()) {
                out.addView(sectionTitle("Songs"))
                tracks.take(30).forEach { t ->
                    val alb = Library.albums.first { it.name == t.album }
                    out.addView(resultRow(t.cover, t.title, listOf(t.artist, t.album).filter { it.isNotEmpty() }.joinToString(" · ")) { playFrom(alb.tracks, alb.tracks.indexOfFirst { it.id == t.id }.coerceAtLeast(0)) })
                }
            }
            if (showAds) addAdTo(out)
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) { run(e.toString()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        run("")
        if (!Library.loaded) Thread {
            val r = Library.load(this)
            runOnUiThread { if (r.ok && tab == 1 && !detail) run(input.text.toString()) }
        }.start()
    }

    private fun resultRow(cover: String, title: String, sub: String, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(7)); setOnClickListener { onClick() } }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface, 6); clipToOutline = true }
        row.addView(img, LinearLayout.LayoutParams(dp(54), dp(54)))
        Img.load(img, cover, 160)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        col.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    // ---------- Radio ----------

    private fun showRadio() {
        radioView = true
        content.addView(TextView(this).apply { text = "Radio"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(white) })
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = round(surface, 14); setPadding(dp(18), dp(18), dp(18), dp(18)) }
        card.addView(TextView(this).apply { text = "● LIVE · OneBerlinRadio"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(teal); letterSpacing = 0.08f })
        radioCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(surface2, 10); clipToOutline = true }
        card.addView(radioCover, LinearLayout.LayoutParams(dp(170), dp(170)).apply { topMargin = dp(12) })
        radioTitle = TextView(this).apply { textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(white); gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }
        card.addView(radioTitle)
        radioArtist = TextView(this).apply { textSize = 14f; setTextColor(soft); gravity = Gravity.CENTER }
        card.addView(radioArtist)
        radioBtn = ImageView(this).apply {
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { toggleRadio() }
        }
        card.addView(radioBtn, LinearLayout.LayoutParams(dp(58), dp(58)).apply { topMargin = dp(16) })
        radioShow = TextView(this).apply { textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(teal); gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) }
        card.addView(radioShow)
        radioStatus = TextView(this).apply { textSize = 13f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(2), 0, 0) }
        card.addView(radioStatus)
        radioNext = TextView(this).apply { textSize = 13f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
        card.addView(radioNext)
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        if (showAds) addAd()
        stationBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(stationBox)
        scheduleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(scheduleBox)
        shownCover = ""
        refreshRadio()
        Thread {
            if (!RadioState.playing) {
                val n = Radio.fetchNow()
                if (n != null) { RadioState.show = n.show; RadioState.track(n.title, n.artist, n.album, n.cover, n.next) }
            }
            val stations = Radio.stations()
            val slots = Radio.schedule()
            runOnUiThread { if (radioView) { renderStations(stations); renderSchedule(slots) } }
        }.start()
    }

    private fun toggleRadio() {
        if (RadioState.playing) RadioService.stop(this)
        else {
            RadioState.update(playing = true, status = "Verbinde …")
            RadioService.start(this)
        }
    }

    private fun refreshRadio() {
        if (!radioView) return
        radioBtn?.setImageDrawable(Icon(if (RadioState.playing) Icon.Kind.STOP else Icon.Kind.PLAY, bg))
        radioShow?.text = RadioState.show
        radioTitle?.text = RadioState.title.ifEmpty { "OneBerlinRadio" }
        radioArtist?.text = listOf(RadioState.artist, RadioState.album).filter { it.isNotEmpty() }.joinToString(" · ")
        radioStatus?.text = if (RadioState.playing) RadioState.status else "Tippe auf Play und hör das Programm live."
        radioNext?.text = if (RadioState.next.isEmpty()) "" else "Als Nächstes: " + RadioState.next.joinToString("  •  ")
        val c = radioImg()
        if (c != shownCover) { shownCover = c; radioCover?.let { Img.load(it, c, 600) } }
    }

    private fun renderStations(list: List<Radio.Station>) {
        val box = stationBox ?: return
        box.removeAllViews()
        box.addView(sectionTitle("Sender"))
        data class Tile(val name: String, val sub: String, val logo: String, val go: () -> Unit)
        val tiles = ArrayList<Tile>()
        tiles.add(Tile("OneBerlinRadio", "Live · dein Programm", Radio.LOGO) { toggleRadio() })
        list.forEach { s -> tiles.add(Tile(s.name, s.desc.ifEmpty { "Live-Radio" }, s.logo) { playStation(s) }) }
        tiles.chunked(3).forEach { trio ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            trio.forEach { t ->
                val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setOnClickListener { t.go() } }
                val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; background = round(surface2, 10); setPadding(dp(10), dp(10), dp(10), dp(10)) }
                c.addView(img, LinearLayout.LayoutParams(-1, dp(96)))
                Img.load(img, t.logo, 300)
                c.addView(TextView(this).apply { text = t.name; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(white); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(6), 0, 0) })
                c.addView(TextView(this).apply { text = t.sub; textSize = 11f; setTextColor(soft); isSingleLine = true; ellipsize = TextUtils.TruncateAt.END })
                row.addView(c, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(8)) })
            }
            repeat(3 - trio.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) }) }
            box.addView(row)
        }
    }

    // ---------- Podcasts (vorbereitet) ----------

    private fun showPodcasts() {
        content.addView(TextView(this).apply { text = "Podcasts"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(white) })
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = round(surface, 12); setPadding(dp(20), dp(28), dp(20), dp(28)) }
        card.addView(ImageView(this).apply { setImageDrawable(Icon(Icon.Kind.PODCAST, soft)) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        card.addView(TextView(this).apply { text = "Hier erscheinen bald Podcasts"; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(white); gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(2)) })
        card.addView(TextView(this).apply { text = "Neue Sendungen findest du hier automatisch, sobald sie veröffentlicht sind."; textSize = 13f; setTextColor(soft); gravity = Gravity.CENTER })
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        if (showAds) addAd()
    }

    private fun playStation(s: Radio.Station) {
        TrackService.play(this, listOf(Track(-s.id, s.name, s.desc.ifEmpty { "Live-Radio" }, "", 0, "", emptyList(), s.logo, s.stream, 0)), 0)
    }

    private fun renderSchedule(slots: List<Radio.Slot>) {
        val box = scheduleBox ?: return
        box.removeAllViews()
        if (slots.isEmpty()) return
        box.addView(sectionTitle("Sendeplan"))
        val cal = java.util.Calendar.getInstance()
        val today = ((cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        fun min(t: String) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        for (s in slots.sortedBy { it.start }) {
            val live = today in s.days && nowMin >= min(s.start) && nowMin < min(s.end)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(if (live) Color.parseColor("#1C2F5C") else surface, 10)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            row.addView(TextView(this).apply { text = s.title + if (live) "  ● live" else ""; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(if (live) teal else white) })
            row.addView(TextView(this).apply {
                text = Radio.dayLabel(s.days) + " · " + s.start + "–" + s.end + " Uhr" + if (s.host.isNotEmpty()) " · mit ${s.host}" else ""
                textSize = 13f; setTextColor(soft)
            })
            box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    // ---------- Konto ----------

    private fun showAccount() {
        content.addView(TextView(this).apply { text = "Konto"; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(white) })
        update?.let { u ->
            content.addView(bigButton("Update ${u.version} jetzt installieren") {
                Updater.begin(this, u, { toast(it) }) { toast("Das Update konnte nicht geladen werden.") }
            })
        }
        if (Session.loggedIn(this)) {
            val prem = Session.isPremium(this)
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = round(surface, 12); setPadding(dp(18), dp(16), dp(18), dp(16)) }
            card.addView(TextView(this).apply { text = Session.name(this@MainActivity); textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(white) })
            card.addView(TextView(this).apply { text = if (prem) "Premium · ohne Werbung" else "Free · mit Werbung"; textSize = 14f; setTextColor(teal); setTypeface(null, Typeface.BOLD); setPadding(0, dp(4), 0, 0) })
            content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
            if (!prem) content.addView(bigButton("Werbefrei mit Premium", Color.parseColor("#5B4BFF"), white) { open("https://oneberlinmedia.de/premium/") })
            content.addView(smallButton("Abmelden") { Session.logout(this); select(4) })
        } else {
            content.addView(para("Das Radio hörst du ohne Konto. Für die Alben meldest du dich kostenlos an."))
            val user = field("Benutzername oder E-Mail", false)
            val pass = field("Passwort", true)
            content.addView(user, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            content.addView(pass, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            val msg = para("")
            content.addView(bigButton("Anmelden") {
                msg.text = "Anmeldung läuft …"
                Thread {
                    val r = Library.login(this, user.text.toString().trim(), pass.text.toString())
                    runOnUiThread { if (r.ok) { Library.clear(this); select(0) } else msg.text = r.message }
                }.start()
            })
            content.addView(msg)
            content.addView(smallButton("Kostenlos registrieren") { open("https://oneberlinmedia.de/mein-konto/") })
        }
        content.addView(TextView(this).apply {
            text = "Datenschutz"; textSize = 14f; setTextColor(teal); setTypeface(null, Typeface.BOLD); setPadding(0, dp(24), 0, dp(4))
            setOnClickListener { open("https://oneberlinmedia.de/datenschutz/") }
        })
        content.addView(TextView(this).apply { text = "Version ${Updater.currentVersion(this@MainActivity)}"; textSize = 12f; setTextColor(soft) })
    }

    private fun field(hintText: String, password: Boolean) = EditText(this).apply {
        hint = hintText; setHintTextColor(soft); setTextColor(white); setSingleLine(); background = round(surface, 8); setPadding(dp(16), dp(14), dp(16), dp(14))
        if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    // ---------- Werbung (Awin), Banner im Inhalt wie bei Spotify Free ----------

    private fun addAd() = addAdTo(content)

    private fun addAdTo(parent: LinearLayout) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; visibility = View.GONE; background = round(surface, 12); setPadding(dp(8), dp(8), dp(8), dp(10)) }
        box.addView(TextView(this).apply { text = "Anzeige"; textSize = 11f; setTextColor(soft); gravity = Gravity.CENTER })
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        box.addView(img, LinearLayout.LayoutParams(dp(300), dp(250)).apply { topMargin = dp(4) })
        parent.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16); bottomMargin = dp(8) })
        Thread {
            val ad = Ads.pick()
            val bmp = Ads.bitmap(ad) ?: return@Thread
            runOnUiThread {
                if (box.parent == null) return@runOnUiThread
                img.setImageBitmap(bmp); img.contentDescription = "Anzeige: ${ad.alt}"
                img.setOnClickListener { open(ad.click) }
                box.visibility = View.VISIBLE
            }
        }.start()
    }

    // ---------- Bausteine ----------

    private fun open(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {} }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t; textSize = 17f; setTypeface(null, Typeface.BOLD); setTextColor(white); setPadding(dp(2), dp(18), 0, dp(8))
    }
    private fun para(t: String) = TextView(this).apply { text = t; textSize = 15f; setTextColor(soft); setPadding(0, dp(6), 0, dp(6)); setLineSpacing(0f, 1.15f) }

    private fun bigButton(t: String, fill: Int = teal, ink: Int = bg, onClick: () -> Unit): View = TextView(this).apply {
        text = t; textSize = 16f; setTextColor(ink); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
        background = round(fill, 26); setPadding(dp(18), dp(14), dp(18), dp(14)); setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun smallButton(t: String, onClick: () -> Unit): View = TextView(this).apply {
        text = t; textSize = 15f; setTextColor(white); setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
        background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setStroke(dp(1), soft); setColor(Color.TRANSPARENT) }
        setPadding(dp(18), dp(12), dp(18), dp(12)); setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
    }

    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}
