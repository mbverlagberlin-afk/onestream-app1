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
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val navy = Color.parseColor("#07122C")
    private val card = Color.parseColor("#0F2147")
    private val teal = Color.parseColor("#2EC4B6")
    private val soft = Color.parseColor("#9FB0CC")

    private lateinit var body: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var mini: LinearLayout
    private lateinit var miniTitle: TextView
    private lateinit var miniSub: TextView
    private lateinit var miniBtn: TextView
    private lateinit var miniCover: ImageView
    private lateinit var miniBar: SeekBar
    private val tabs = ArrayList<TextView>()
    private var tab = 0
    private var update: Updater.Update? = null
    private val ui = Handler(Looper.getMainLooper())

    // Radio-Ansicht
    private lateinit var playBtn: Button
    private lateinit var statusView: TextView
    private lateinit var showView: TextView
    private lateinit var coverView: ImageView
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var nextView: TextView
    private lateinit var scheduleBox: LinearLayout
    private var shownCover = ""
    private var radioView = false

    private var adCounter = 0
    private var lastFull = 0L

    private val showAds: Boolean get() = !Session.isPremium(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(navy) }
        root.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
        body = FrameLayout(this)
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(buildMini(), LinearLayout.LayoutParams(-1, -2))
        root.addView(buildTabs(), LinearLayout.LayoutParams(-1, dp(58)))
        setContentView(root)
        RadioState.onChange = { onPlayerChange() }
        TrackState.onChange = { onPlayerChange() }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Thread { Ads.refresh(this) }.start()
        Thread {
            val u = Updater.check(this)
            if (u != null) runOnUiThread { update = u; if (tab == 3) select(3) }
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

    private var detail = false

    // ---------- Gerüst: Mini-Player und Tabs ----------

    private fun buildMini(): View {
        mini = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = round(card, 0); visibility = View.GONE
        }
        miniBar = SeekBar(this).apply {
            setPadding(0, 0, 0, 0); max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && TrackState.active && TrackState.duration() > 0) TrackService.send(this@MainActivity, TrackService.SEEK, (p / 1000.0 * TrackState.duration()).toInt())
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        mini.addView(miniBar, LinearLayout.LayoutParams(-1, dp(14)))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(4), dp(12), dp(8)) }
        miniCover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(navy, 8); clipToOutline = true }
        row.addView(miniCover, LinearLayout.LayoutParams(dp(46), dp(46)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        miniTitle = TextView(this).apply { textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }
        miniSub = TextView(this).apply { textSize = 12f; setTextColor(soft); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }
        col.addView(miniTitle); col.addView(miniSub)
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val prev = TextView(this).apply { text = "⏮"; textSize = 22f; setTextColor(Color.WHITE); setPadding(dp(10), 0, dp(10), 0); setOnClickListener { if (TrackState.active) TrackService.send(this@MainActivity, TrackService.PREV) } }
        miniBtn = TextView(this).apply { textSize = 28f; setTextColor(teal); setPadding(dp(10), 0, dp(10), 0); setOnClickListener { miniToggle() } }
        val nxt = TextView(this).apply { text = "⏭"; textSize = 22f; setTextColor(Color.WHITE); setPadding(dp(10), 0, dp(4), 0); setOnClickListener { if (TrackState.active) TrackService.send(this@MainActivity, TrackService.NEXT) } }
        row.addView(prev); row.addView(miniBtn); row.addView(nxt)
        mini.addView(row)
        mini.setOnClickListener { }
        return mini
    }

    private fun buildTabs(): View {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.parseColor("#0B1B3F")) }
        val labels = listOf("📻\nRadio", "💿\nAlben", "🔍\nSuche", "👤\nKonto")
        labels.forEachIndexed { i, l ->
            val t = TextView(this).apply {
                text = l; textSize = 12f; gravity = Gravity.CENTER; setTextColor(soft)
                setOnClickListener { detail = false; select(i) }
            }
            tabs.add(t)
            bar.addView(t, LinearLayout.LayoutParams(0, -1, 1f))
        }
        return bar
    }

    private fun select(i: Int) {
        tab = i; radioView = false
        tabs.forEachIndexed { k, t -> t.setTextColor(if (k == i) teal else soft); t.setTypeface(null, if (k == i) Typeface.BOLD else Typeface.NORMAL) }
        val sv = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(24)) }
        sv.addView(content)
        body.removeAllViews(); body.addView(sv)
        when (i) {
            0 -> showRadio()
            1 -> showAlbums()
            2 -> showSearch()
            3 -> showAccount()
        }
    }

    private fun onPlayerChange() {
        if (radioView) refreshRadio()
        refreshMini()
    }

    private fun tick() {
        if (TrackState.active && TrackState.duration() > 0) {
            miniBar.progress = (TrackState.position() * 1000L / TrackState.duration()).toInt()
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
                miniBtn.text = if (TrackState.playing) "⏸" else "▶"
                miniBar.visibility = View.VISIBLE
                loadInto(miniCover, t.cover)
            }
            RadioState.playing -> {
                mini.visibility = View.VISIBLE
                miniTitle.text = RadioState.title.ifEmpty { "OneBerlinRadio" }
                miniSub.text = if (RadioState.title.isEmpty()) "live" else RadioState.artist.ifEmpty { "OneBerlinRadio – live" }
                miniBtn.text = "■"; miniBar.visibility = View.GONE
                loadInto(miniCover, RadioState.cover)
            }
            else -> mini.visibility = View.GONE
        }
    }

    // ---------- Radio ----------

    private fun showRadio() {
        radioView = true
        content.gravity = Gravity.CENTER_HORIZONTAL
        content.addView(TextView(this).apply { text = "OneStream"; textSize = 28f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER })
        content.addView(TextView(this).apply { text = "OneBerlinRadio – live"; textSize = 14f; setTextColor(soft); gravity = Gravity.CENTER })
        coverView = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(card, 18); clipToOutline = true; visibility = View.GONE }
        content.addView(coverView, LinearLayout.LayoutParams(dp(250), dp(250)).apply { topMargin = dp(22) })
        titleView = TextView(this).apply { textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }
        content.addView(titleView)
        artistView = TextView(this).apply { textSize = 15f; setTextColor(soft); gravity = Gravity.CENTER }
        content.addView(artistView)
        playBtn = Button(this).apply {
            textSize = 38f; setTextColor(navy); isAllCaps = false
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(teal) }
            setOnClickListener { toggleRadio() }
        }
        content.addView(playBtn, LinearLayout.LayoutParams(dp(104), dp(104)).apply { topMargin = dp(18); bottomMargin = dp(10) })
        showView = TextView(this).apply { textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(teal); gravity = Gravity.CENTER }
        content.addView(showView)
        statusView = TextView(this).apply { textSize = 14f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(4)) }
        content.addView(statusView)
        nextView = TextView(this).apply { textSize = 13f; setTextColor(soft); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
        content.addView(nextView)
        if (showAds) addAd()
        scheduleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(scheduleBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        shownCover = ""
        refreshRadio()
        Thread {
            if (!RadioState.playing) {
                val n = Radio.fetchNow()
                if (n != null) { RadioState.show = n.show; RadioState.track(n.title, n.artist, n.album, n.cover, n.next) }
            }
            val slots = Radio.schedule()
            runOnUiThread { if (radioView) renderSchedule(slots) }
        }.start()
    }

    private fun toggleRadio() {
        if (RadioState.playing) RadioService.stop(this)
        else {
            RadioState.update(playing = true, status = "Verbinde …")
            RadioService.start(this)
            maybeFullAd()
        }
    }

    private fun refreshRadio() {
        if (!radioView) return
        playBtn.text = if (RadioState.playing) "■" else "▶"
        showView.text = RadioState.show
        titleView.text = RadioState.title
        artistView.text = listOf(RadioState.artist, RadioState.album).filter { it.isNotEmpty() }.joinToString(" · ")
        statusView.text = if (RadioState.playing) RadioState.status else "Tippe auf Play und hör das Programm live."
        nextView.text = if (RadioState.next.isEmpty()) "" else "Als Nächstes: " + RadioState.next.joinToString("  •  ")
        val c = RadioState.cover
        if (c.isEmpty()) { coverView.visibility = View.GONE; shownCover = "" }
        else if (c != shownCover) { shownCover = c; loadInto(coverView, c) { coverView.visibility = View.VISIBLE } }
    }

    private fun renderSchedule(slots: List<Radio.Slot>) {
        scheduleBox.removeAllViews()
        if (slots.isEmpty()) return
        scheduleBox.addView(label("SENDEPLAN"))
        val cal = java.util.Calendar.getInstance()
        val today = ((cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7) + 1
        val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        fun min(t: String) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        for (s in slots.sortedBy { it.start }) {
            val live = today in s.days && nowMin >= min(s.start) && nowMin < min(s.end)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(if (live) Color.parseColor("#12394F") else card, 14)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            row.addView(TextView(this).apply { text = s.title + if (live) "  ● live" else ""; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(if (live) teal else Color.WHITE) })
            row.addView(TextView(this).apply {
                text = Radio.dayLabel(s.days) + " · " + s.start + "–" + s.end + " Uhr" + if (s.host.isNotEmpty()) " · mit ${s.host}" else ""
                textSize = 13f; setTextColor(soft)
            })
            scheduleBox.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    // ---------- Alben ----------

    private fun needLogin(): Boolean {
        if (Session.loggedIn(this)) return false
        content.addView(heading("Alben"))
        content.addView(para("Melde dich kostenlos an und höre die Alben von OneBerlinRecords: ganze Alben, nach Künstlern und Genres sortiert."))
        content.addView(bigButton("Anmelden oder registrieren") { select(3) })
        return true
    }

    private fun loadLibrary(done: () -> Unit) {
        if (Library.loaded) { done(); return }
        content.addView(para("Alben werden geladen …"))
        Thread {
            val r = Library.load(this)
            runOnUiThread {
                if (!r.ok) { content.removeAllViews(); content.addView(heading("Alben")); content.addView(para(r.message)); if (!Session.loggedIn(this)) content.addView(bigButton("Anmelden") { select(3) }) }
                else { content.removeAllViews(); done() }
            }
        }.start()
    }

    private fun showAlbums() {
        if (needLogin()) return
        loadLibrary { renderAlbums(null) }
    }

    private fun renderAlbums(genre: String?) {
        content.removeAllViews()
        content.addView(heading("Alben"))
        if (Library.genres.isNotEmpty()) {
            val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fun chip(text: String, g: String?) {
                row.addView(TextView(this).apply {
                    this.text = text; textSize = 14f; setPadding(dp(14), dp(8), dp(14), dp(8))
                    setTextColor(if (genre == g) navy else Color.WHITE)
                    background = round(if (genre == g) teal else card, 20)
                    setOnClickListener { renderAlbums(g) }
                }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            }
            chip("Alle", null)
            Library.genres.forEach { chip(it, it) }
            hs.addView(row); content.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        }
        val list = Library.albums.filter { genre == null || genre in it.genres }
        if (list.isEmpty()) content.addView(para("Keine Alben gefunden."))
        if (showAds) addAd()
        var n = 0
        list.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { a -> row.addView(albumTile(a), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(8), dp(4), dp(8)) }) }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            content.addView(row)
            n++
            if (showAds && n % 3 == 0) addAd()
        }
    }

    private fun albumTile(a: Album): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setOnClickListener { openAlbum(a) } }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(card, 14); clipToOutline = true }
        box.addView(img, LinearLayout.LayoutParams(-1, dp(160)))
        loadInto(img, a.cover)
        box.addView(TextView(this).apply { text = a.name; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); maxLines = 2; setPadding(0, dp(6), 0, 0) })
        box.addView(TextView(this).apply { text = listOf(a.artist, a.year).filter { it.isNotEmpty() }.joinToString(" · "); textSize = 12f; setTextColor(soft) })
        return box
    }

    private fun openAlbum(a: Album) {
        detail = true
        content.removeAllViews()
        content.addView(TextView(this).apply { text = "‹ Zurück"; textSize = 15f; setTextColor(teal); setTypeface(null, Typeface.BOLD); setPadding(0, 0, 0, dp(12)); setOnClickListener { detail = false; select(tab) } })
        val cv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(card, 18); clipToOutline = true }
        content.addView(cv, LinearLayout.LayoutParams(dp(240), dp(240)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        loadInto(cv, a.cover)
        content.addView(TextView(this).apply { text = a.name; textSize = 24f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, dp(14), 0, 0) })
        content.addView(TextView(this).apply {
            text = listOf(a.artist, a.year, "${a.tracks.size} Titel").filter { it.isNotEmpty() }.joinToString(" · ")
            textSize = 14f; setTextColor(soft)
        })
        content.addView(bigButton("▶  Album abspielen") { playFrom(a.tracks, 0) })
        if (showAds) addAd()
        a.tracks.forEachIndexed { i, t ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(12), dp(4), dp(12)); setOnClickListener { playFrom(a.tracks, i) }
            }
            row.addView(TextView(this).apply { text = (i + 1).toString(); textSize = 14f; setTextColor(soft); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(32), -2))
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply { text = t.title; textSize = 16f; setTextColor(if (TrackState.current?.id == t.id) teal else Color.WHITE) })
            if (t.artist.isNotEmpty() && t.artist != a.artist) col.addView(TextView(this).apply { text = t.artist; textSize = 12f; setTextColor(soft) })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            if (t.length > 0) row.addView(TextView(this).apply { text = "%d:%02d".format(t.length / 60, t.length % 60); textSize = 13f; setTextColor(soft) })
            content.addView(row)
        }
        maybeFullAd()
    }

    private fun playFrom(tracks: List<Track>, i: Int) {
        TrackService.play(this, tracks, i)
    }

    // ---------- Suche ----------

    private fun showSearch() {
        if (needLoginSearch()) return
        loadLibrary { renderSearch("") }
    }

    private fun needLoginSearch(): Boolean {
        if (Session.loggedIn(this)) return false
        content.addView(heading("Suche"))
        content.addView(para("Melde dich kostenlos an, um nach Künstlern, Alben, Songs und Genres zu suchen."))
        content.addView(bigButton("Anmelden oder registrieren") { select(3) })
        return true
    }

    private fun renderSearch(q: String) {
        content.removeAllViews()
        content.addView(heading("Suche"))
        val input = EditText(this).apply {
            hint = "Künstler, Album, Song oder Genre"; setHintTextColor(soft); setTextColor(Color.WHITE); setSingleLine()
            background = round(card, 14); setPadding(dp(16), dp(14), dp(16), dp(14)); setText(q); setSelection(q.length)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        content.addView(input, LinearLayout.LayoutParams(-1, -2))
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(results)
        fun run(text: String) {
            results.removeAllViews()
            val s = text.trim().lowercase()
            if (s.length < 2) { results.addView(para("Gib mindestens zwei Buchstaben ein.")); return }
            val albums = Library.albums.filter { it.name.lowercase().contains(s) || it.artist.lowercase().contains(s) || it.genres.any { g -> g.lowercase().contains(s) } }
            val tracks = Library.albums.flatMap { it.tracks }.filter { it.title.lowercase().contains(s) || it.artist.lowercase().contains(s) || it.genres.any { g -> g.lowercase().contains(s) } }
            if (albums.isEmpty() && tracks.isEmpty()) { results.addView(para("Nichts gefunden.")); return }
            if (albums.isNotEmpty()) {
                results.addView(label("ALBEN"))
                albums.forEach { a -> results.addView(resultRow(a.cover, a.name, listOf(a.artist, a.year).filter { it.isNotEmpty() }.joinToString(" · ")) { openAlbum(a) }) }
            }
            if (tracks.isNotEmpty()) {
                results.addView(label("SONGS"))
                tracks.take(30).forEach { t ->
                    val alb = Library.albums.first { it.name == t.album }
                    results.addView(resultRow(t.cover, t.title, listOf(t.artist, t.album).filter { it.isNotEmpty() }.joinToString(" · ")) { playFrom(alb.tracks, alb.tracks.indexOfFirst { it.id == t.id }.coerceAtLeast(0)) })
                }
            }
            if (showAds) addAdTo(results)
        }
        input.setOnEditorActionListener { _, _, _ -> run(input.text.toString()); true }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) { run(e.toString()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        run(q)
    }

    private fun resultRow(cover: String, title: String, sub: String, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)); setOnClickListener { onClick() } }
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(card, 10); clipToOutline = true }
        row.addView(img, LinearLayout.LayoutParams(dp(52), dp(52)))
        loadInto(img, cover)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        col.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Color.WHITE); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END })
        col.addView(TextView(this).apply { text = sub; textSize = 12f; setTextColor(soft); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END })
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    // ---------- Konto ----------

    private fun showAccount() {
        content.addView(heading("Konto"))
        update?.let { u ->
            content.addView(bigButton("⬆  Update ${u.version} jetzt installieren") {
                Updater.begin(this, u, { toast(it) }) { toast("Das Update konnte nicht geladen werden.") }
            })
        }
        if (Session.loggedIn(this)) {
            content.addView(para("Angemeldet als ${Session.name(this)}"))
            content.addView(para(if (Session.isPremium(this)) "Premium: ohne Werbung, mit Hörbüchern." else "Free: alle Alben hören, mit Werbung."))
            if (!Session.isPremium(this)) content.addView(bigButton("Premium ohne Werbung") { open("https://oneberlinmedia.de/premium/") })
            content.addView(bigButton("Abmelden") { Session.logout(this); select(3) })
        } else {
            content.addView(para("Das Radio hörst du ohne Konto. Für die Alben meldest du dich kostenlos an."))
            val user = EditText(this).apply { hint = "Benutzername oder E-Mail"; setHintTextColor(soft); setTextColor(Color.WHITE); setSingleLine(); background = round(card, 14); setPadding(dp(16), dp(14), dp(16), dp(14)) }
            val pass = EditText(this).apply { hint = "Passwort"; setHintTextColor(soft); setTextColor(Color.WHITE); setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; background = round(card, 14); setPadding(dp(16), dp(14), dp(16), dp(14)) }
            content.addView(user, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            content.addView(pass, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            val msg = para("")
            content.addView(bigButton("Anmelden") {
                msg.text = "Anmeldung läuft …"
                Thread {
                    val r = Library.login(this, user.text.toString().trim(), pass.text.toString())
                    runOnUiThread { if (r.ok) { Library.clear(); select(1) } else msg.text = r.message }
                }.start()
            })
            content.addView(msg)
            content.addView(bigButton("Kostenlos registrieren") { open("https://oneberlinmedia.de/mein-konto/") })
        }
        content.addView(TextView(this).apply {
            text = "Datenschutz"; textSize = 14f; setTextColor(teal); setTypeface(null, Typeface.BOLD); setPadding(0, dp(24), 0, dp(4))
            setOnClickListener { open("https://oneberlinmedia.de/datenschutz/") }
        })
        content.addView(TextView(this).apply { text = "Version ${Updater.currentVersion(this@MainActivity)}"; textSize = 12f; setTextColor(soft) })
    }

    // ---------- Werbung (Awin) ----------

    private fun addAd() = addAdTo(content)

    private fun addAdTo(parent: LinearLayout) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; visibility = View.GONE }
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

    /** Vollbild-Anzeige bei jeder zweiten Aktion (Radio starten, Album öffnen), nie mit Premium, sofort schließbar. */
    private fun maybeFullAd() {
        if (!showAds) return
        adCounter++
        if (adCounter % 2 != 0) return
        if (System.currentTimeMillis() - lastFull < 15_000L) return
        lastFull = System.currentTimeMillis()
        Thread {
            val ad = Ads.pickBig()
            val bmp = Ads.bitmap(ad) ?: return@Thread
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val d = Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(navy); setPadding(dp(16), dp(16), dp(16), dp(16)) }
                col.addView(TextView(this).apply { text = "Anzeige"; textSize = 12f; setTextColor(soft); gravity = Gravity.CENTER })
                col.addView(ImageView(this).apply {
                    setImageBitmap(bmp); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "Anzeige: ${ad.alt}"; setOnClickListener { open(ad.click) }
                }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8); bottomMargin = dp(12) })
                col.addView(Button(this).apply { text = "✕  Schließen"; isAllCaps = false; textSize = 16f; setTextColor(navy); background = round(teal, 14); setOnClickListener { d.dismiss() } }, LinearLayout.LayoutParams(-1, -2))
                d.setContentView(col); d.show()
            }
        }.start()
    }

    // ---------- Bausteine ----------

    private fun open(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {} }

    private fun loadInto(img: ImageView, url: String, done: (() -> Unit)? = null) {
        if (url.isEmpty()) { img.setImageDrawable(null); return }
        img.tag = url
        Thread {
            val b = Radio.image(url) ?: return@Thread
            runOnUiThread { if (img.tag == url) { img.setImageBitmap(b); done?.invoke() } }
        }.start()
    }

    private fun heading(t: String) = TextView(this).apply { text = t; textSize = 28f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); setPadding(0, 0, 0, dp(10)) }
    private fun para(t: String) = TextView(this).apply { text = t; textSize = 15f; setTextColor(soft); setPadding(0, dp(6), 0, dp(6)); setLineSpacing(0f, 1.15f) }
    private fun label(t: String) = TextView(this).apply { text = t; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(teal); letterSpacing = 0.08f; setPadding(dp(4), dp(16), 0, dp(6)) }

    private fun bigButton(t: String, onClick: () -> Unit): View = Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f; setTextColor(navy); setTypeface(null, Typeface.BOLD)
        background = round(teal, 14); setPadding(dp(18), dp(14), dp(18), dp(14)); setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}
