package de.onemultimedia.onestream

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.media3.common.Player
import java.util.Calendar

class MainActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var body: FrameLayout
    private lateinit var mini: FrameLayout
    private lateinit var playerBox: FrameLayout
    private val nav = ArrayList<Pair<ImageView, TextView>>()
    private val main = Handler(Looper.getMainLooper())

    /** Offene Seiten, die oberste ist zu sehen. Beim Zurückgehen bleibt die Seite darunter, wie sie war. */
    private class Page(val view: ScrollView, val box: LinearLayout) {
        /** Wird aufgerufen, wenn sich an der Wiedergabe etwas ändert. */
        val refresh = ArrayList<() -> Unit>()
    }

    private val pages = ArrayList<Page>()
    private var tab = 0
    private var filter = "Alles"
    private var stations: List<Radio.Station> = emptyList()
    private var slots: List<Radio.Slot> = emptyList()
    private var message: String? = null

    private var update: Updater.Update? = null
    private var updateText = ""
    private var updating = false
    private var askedPermission = false

    private var playerRefresh: (() -> Unit)? = null
    private var tick: (() -> Unit)? = null
    private var backCallback: Any? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        Img.init(this)
        ui = Ui(this)
        val root = FrameLayout(this).apply { setBackgroundColor(ui.page) }
        val col = ui.col()
        body = FrameLayout(this)
        mini = FrameLayout(this).apply { visibility = View.GONE }
        playerBox = FrameLayout(this).apply { visibility = View.GONE; isClickable = true }
        col.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        col.addView(mini, LinearLayout.LayoutParams(-1, -2))
        col.addView(buildNav(), LinearLayout.LayoutParams(-1, -2))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
        root.addView(playerBox, FrameLayout.LayoutParams(-1, -1))
        root.setOnApplyWindowInsetsListener { _, i ->
            if (Build.VERSION.SDK_INT >= 30) {
                val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val k = i.getInsets(WindowInsets.Type.ime())
                col.setPadding(s.left, s.top, s.right, maxOf(s.bottom, k.bottom)); playerBox.setPadding(s.left, s.top, s.right, s.bottom)
            } else @Suppress("DEPRECATION") {
                col.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
                playerBox.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
            }
            i
        }
        setContentView(root)
        Playback.onChange = { refreshPlayer() }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Library.loadCached(this)
        select(0)
        refreshPlayer()
        loadAll()
        checkUpdate(false)
        main.post(object : Runnable { override fun run() { tick?.invoke(); main.postDelayed(this, 1000) } })
    }

    override fun onResume() {
        super.onResume()
        // Zurück aus den Einstellungen: ist die Installation jetzt erlaubt, geht das Update von allein weiter
        if (askedPermission) { askedPermission = false; if (Updater.allowed(this)) startUpdate() }
        if (Session.loggedIn(this)) background({ Session.refresh(this) }) { if (tab == 3 && pages.size == 1) select(3) }
        if (Playback.mode != Playback.Mode.RADIO) background({ Radio.fetchNow() }) { refreshPlayer() }
    }

    override fun onDestroy() {
        Playback.onChange = null
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun <T> background(work: () -> T, done: (T) -> Unit) {
        Thread {
            val r = work()
            runOnUiThread { if (!isDestroyed) done(r) }
        }.start()
    }

    private fun loadAll() {
        background({
            val m = Library.load(this)
            val st = try { Radio.stations() } catch (_: Exception) { null }
            val sl = try { Radio.schedule() } catch (_: Exception) { null }
            Triple(m, st, sl)
        }) { (m, st, sl) ->
            message = m; st?.let { stations = it }; sl?.let { slots = it }
            if (pages.size == 1 && tab in intArrayOf(0, 2)) select(tab, keep = true)
        }
        background({ Ads.refresh(this) }) {}
    }

    // ---------- Zurück ----------

    private fun canGoBack() = playerBox.visibility == View.VISIBLE || pages.size > 1 || tab != 0

    private fun goBack() {
        when {
            playerBox.visibility == View.VISIBLE -> closePlayer()
            pages.size > 1 -> { pages.removeAt(pages.size - 1); showTop() }
            tab != 0 -> select(0)
        }
        updateBack()
    }

    /** Ab Android 13 meldet das System „Zurück“ über einen Rückruf. Auf der Startseite bleibt es beim normalen Verlassen. */
    private fun updateBack() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = backCallback as OnBackInvokedCallback?
        if (canGoBack() && cb == null) {
            backCallback = OnBackInvokedCallback { goBack() }.also { onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
        } else if (!canGoBack() && cb != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb); backCallback = null
        }
    }

    @Deprecated("Bis Android 12")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        if (canGoBack()) goBack() else super.onBackPressed()
    }

    // ---------- Gerüst ----------

    private fun buildNav(): View {
        val bar = ui.row().apply { setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4)) }
        listOf(R.drawable.i_home to "Start", R.drawable.i_search to "Suche", R.drawable.i_radio to "Radio", R.drawable.i_person to "Konto").forEachIndexed { i, (icon, name) ->
            val c = ui.asButton(ui.col(Gravity.CENTER)) { select(i) }
            val pic = ui.symbol(icon, ui.muted).apply { setPadding(0, ui.dp(4), 0, ui.dp(4)) }
            val t = ui.text(name, 12f, ui.muted, true).apply { gravity = Gravity.CENTER }
            c.addView(pic, ui.lp(56, 32)); c.addView(t, ui.lp(-2, -2, top = 3))
            nav += pic to t
            bar.addView(c, LinearLayout.LayoutParams(0, ui.dp(60), 1f))
        }
        return bar
    }

    private fun select(i: Int, keep: Boolean = false) {
        val scroll = if (keep) pages.lastOrNull()?.view?.scrollY ?: 0 else 0
        tab = i
        nav.forEachIndexed { k, (pic, t) ->
            val on = k == i
            pic.imageTintList = ColorStateList.valueOf(if (on) Color.WHITE else ui.muted)
            pic.background = if (on) ui.brand(16) else null
            t.setTextColor(if (on) ui.ink else ui.muted); t.isSelected = on
        }
        pages.clear()
        open {
            when (i) { 0 -> home(it); 1 -> search(it); 2 -> radio(it); else -> account(it) }
        }
        if (scroll > 0) pages.last().view.let { v -> v.post { v.scrollTo(0, scroll) } }
    }

    private fun open(fill: (Page) -> Unit) {
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true }
        val box = ui.col().apply { setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(28)); clipToPadding = false }
        sv.addView(box)
        val p = Page(sv, box)
        pages += p
        fill(p)
        showTop()
    }

    private fun showTop() {
        hideKeyboard()
        body.removeAllViews()
        val p = pages.last()
        body.addView(p.view)
        p.refresh.forEach { it() }
        updateBack()
    }

    private fun hideKeyboard() { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(body.windowToken, 0) }

    // ---------- Startseite ----------

    private fun home(p: Page) {
        val b = p.box
        val head = ui.row()
        head.addView(FrameLayout(this).apply {
            background = ui.brand(12)
            addView(ui.symbol(R.drawable.ic_notify, Color.WHITE), FrameLayout.LayoutParams(ui.dp(30), ui.dp(30), Gravity.CENTER))
        }, ui.lp(40, 40, end = 12))
        head.addView(ui.text("Klangblick", 26f, ui.ink, true), ui.lp(0, -2, 1f))
        b.addView(head)
        updateCard()?.let { b.addView(it, ui.lp(-1, -2, top = 16)) }

        val kinds = listOfNotNull("Alles", "Musik", "Hörbücher".takeIf { Library.books.isNotEmpty() }, "Podcasts".takeIf { Library.podcasts.isNotEmpty() })
        if (filter !in kinds) filter = "Alles"
        b.addView(ui.strip(kinds.map { k -> ui.chip(k, k == filter) { filter = k; select(0) } }, 8).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = ui.dp(18) })

        val all = filter == "Alles"
        if (all) b.addView(liveCard(p), ui.lp(-1, -2, top = 18))
        if (!Library.loaded) {
            b.addView(ui.para(message ?: "Musik wird geladen …"), ui.lp(-1, -2, top = 16))
            if (message != null) b.addView(ui.button("Noch einmal versuchen", false) { message = null; select(0); loadAll() })
        }
        if (all || filter == "Musik") {
            if (Library.albums.isNotEmpty()) {
                b.addView(ui.heading("Alben"))
                if (all) b.addView(ui.strip(Library.albums.map(::albumTile), 14))
                else grid(b, Library.albums.map(::albumTile))
            }
            if (Library.singles.isNotEmpty()) {
                b.addView(ui.heading("Einzelne Titel"))
                val n = if (all) 5 else Library.singles.size
                trackList(p, b, Library.singles, n)
                if (n < Library.singles.size) b.addView(ui.button("Alle ${Library.singles.size} Titel zeigen", false) { filter = "Musik"; select(0) }, ui.lp(-1, -2, top = 10))
            }
        }
        ad(b)
        if ((all || filter == "Hörbücher") && Library.books.isNotEmpty()) {
            b.addView(ui.heading("Hörbücher"))
            if (all) b.addView(ui.strip(Library.books.map(::albumTile), 14)) else grid(b, Library.books.map(::albumTile))
        }
        if ((all || filter == "Podcasts") && Library.podcasts.isNotEmpty()) {
            b.addView(ui.heading("Podcasts"))
            trackList(p, b, Library.podcasts, Library.podcasts.size)
        }
        if (all && stations.isNotEmpty()) {
            b.addView(ui.heading("Berliner Radiosender"))
            b.addView(ui.strip(stations.map { s ->
                ui.asButton(ui.col(Gravity.CENTER_HORIZONTAL), "${s.name} abspielen") { Playback.playStation(this, s) }.apply {
                    addView(stationLogo(s, 38), ui.lp(76, 76))
                    addView(ui.text(s.name, 13f, ui.ink, false, 2).apply { gravity = Gravity.CENTER }, ui.lp(84, -2, top = 8))
                }
            }, 12))
        }
    }

    private fun liveCard(p: Page): View {
        val c = ui.asButton(ui.col(), null) { if (Playback.mode == Playback.Mode.RADIO) openPlayer() else select(2) }
        c.background = ui.ripple(ui.brand(28), 28)
        c.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20))
        val r = ui.row()
        val t = ui.col()
        t.addView(livePill(), ui.lp(-2, -2))
        t.addView(ui.text(Radio.NAME, 23f, Color.WHITE, true, 1), ui.lp(-1, -2, top = 12))
        val song = ui.text("", 15f, Color.WHITE, false, 2)
        t.addView(song, ui.lp(-1, -2, top = 4))
        r.addView(t, ui.lp(0, -2, 1f, end = 14))
        val pic = FrameLayout(this)
        r.addView(pic, ui.lp(96, 96))
        c.addView(r)
        val label = ui.text("", 16f, ui.page, true)
        val icon = ui.symbol(R.drawable.i_play_arrow, ui.page)
        val play = ui.asButton(ui.row(), null) { radioToggle() }.apply {
            gravity = Gravity.CENTER; background = ui.ripple(ui.bg(Color.WHITE, 26), 26); minimumHeight = ui.dp(52)
            addView(icon, ui.lp(26, 26, end = 8)); addView(label)
        }
        c.addView(play, ui.lp(-1, 52, top = 18))
        var shown: String? = null
        p.refresh += {
            val on = Playback.mode == Playback.Mode.RADIO && Playback.playing
            icon.setImageResource(if (on) R.drawable.i_pause else R.drawable.i_play_arrow)
            label.text = if (on) "Pause" else "Live hören"
            val n = Radio.now
            song.text = when {
                on && Playback.status.isNotEmpty() -> Playback.status
                n == null || n.title.isEmpty() -> "Musik von OneBerlinRecords"
                else -> listOf(n.title, n.artist).filter { it.isNotEmpty() }.joinToString("\n")
            }
            val url = n?.cover?.ifEmpty { null } ?: Radio.LOGO
            if (url != shown) { shown = url; pic.removeAllViews(); pic.addView(ui.cover(url, Radio.NAME, 18, 300, R.drawable.i_radio), FrameLayout.LayoutParams(-1, -1)) }
        }
        return c
    }

    private fun livePill() = ui.text("●  LIVE", 12f, Color.WHITE, true).apply { background = ui.bg(0x59000000, 12); setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5)) }

    private fun radioToggle() { if (Playback.mode == Playback.Mode.RADIO) Playback.toggle(this) else Playback.playRadio(this) }

    private fun albumTile(a: Album): View = ui.asButton(ui.col(), null) { open { album(it, a) } }.apply {
        layoutParams = ui.lp(156, -2)
        addView(ui.cover(a.cover, a.name, 18, 400, if (a.kind == "Hörbuch") R.drawable.i_menu_book else R.drawable.i_music_note), ui.lp(-1, 156))
        addView(ui.text(a.name, 15f, ui.ink, true, 2), ui.lp(-1, -2, top = 10))
        if (a.artist.isNotEmpty()) addView(ui.text(a.artist, 13f, ui.muted, false, 1), ui.lp(-1, -2, top = 2))
    }

    /** Kacheln zu zweit nebeneinander, Cover immer quadratisch. */
    private fun grid(b: LinearLayout, tiles: List<View>) {
        val side = (resources.configuration.screenWidthDp - 40 - 14) / 2
        tiles.chunked(2).forEach { pair ->
            val r = ui.row().apply { gravity = Gravity.TOP }
            pair.forEachIndexed { i, v ->
                ((v as LinearLayout).getChildAt(0).layoutParams).height = ui.dp(side)
                r.addView(v, ui.lp(side, -2, end = if (i == 0) 14 else 0))
            }
            b.addView(r, ui.lp(-1, -2, bottom = 18))
        }
    }

    /** Titelliste. Antippen spielt ab hier die ganze Liste, der laufende Titel ist hervorgehoben. */
    private fun trackList(p: Page, b: LinearLayout, list: List<Track>, count: Int, numbers: Boolean = false, sub: (Track) -> String = { t -> t.artist.ifEmpty { t.album } }) {
        list.take(count).forEachIndexed { i, t ->
            val r = ui.asButton(ui.row(), null) { play(list, i) }.apply { background = ui.ripple(ui.bg(Color.TRANSPARENT, 14), 14); setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8)); minimumHeight = ui.dp(60) }
            if (numbers) r.addView(ui.text("${i + 1}", 15f, ui.muted, true).apply { gravity = Gravity.CENTER }, ui.lp(32, -2, end = 12))
            else r.addView(ui.cover(t.cover, t.title, 12, 160), ui.lp(52, 52, end = 14))
            val c = ui.col()
            val name = ui.text(t.title, 16f, ui.ink, true, 1)
            c.addView(name)
            sub(t).takeIf { it.isNotEmpty() }?.let { c.addView(ui.text(it, 13f, ui.muted, false, 1), ui.lp(-1, -2, top = 2)) }
            r.addView(c, ui.lp(0, -2, 1f, end = 8))
            val icon = ui.symbol(R.drawable.i_play_arrow, ui.muted)
            r.addView(icon, ui.lp(26, 26, end = 6))
            b.addView(r, ui.lp(-1, -2))
            p.refresh += {
                val on = Playback.track?.id == t.id
                name.setTextColor(if (on) ui.accent else ui.ink)
                icon.imageTintList = ColorStateList.valueOf(if (on) ui.accent else ui.muted)
                icon.setImageResource(if (on && Playback.playing) R.drawable.i_pause else R.drawable.i_play_arrow)
            }
        }
    }

    private fun play(list: List<Track>, i: Int, shuffled: Boolean = false) {
        val t = list.getOrNull(i) ?: return
        when {
            t.url.isEmpty() -> AlertDialog.Builder(this).setTitle("Dieser Titel ist gesperrt").setMessage("Auf der Website ist er gerade nur mit Konto oder Premium freigegeben.")
                .setPositiveButton("Zum Konto") { _, _ -> closePlayer(); select(3) }.setNegativeButton("Schließen", null).show()
            Playback.track?.id == t.id && !shuffled -> Playback.toggle(this)
            else -> Playback.playTracks(this, list, i, shuffled)
        }
    }

    // ---------- Album ----------

    private fun album(p: Page, a: Album) {
        val b = p.box
        b.addView(ui.iconButton(R.drawable.i_arrow_back, "Zurück") { goBack() }, ui.lp(48, 48).apply { marginStart = -ui.dp(12) })
        val pic = ui.cover(a.cover, a.name, 24, 700, if (a.kind == "Hörbuch") R.drawable.i_menu_book else R.drawable.i_music_note).apply { elevation = ui.dp(16).toFloat() }
        b.addView(pic, ui.lp(232, 232, top = 4).apply { gravity = Gravity.CENTER_HORIZONTAL })
        b.addView(ui.text(a.name, 24f, ui.ink, true).apply { gravity = Gravity.CENTER }, ui.lp(-1, -2, top = 20))
        if (a.artist.isNotEmpty()) b.addView(ui.text(a.artist, 16f, ui.accent, true).apply { gravity = Gravity.CENTER }, ui.lp(-1, -2, top = 4))
        b.addView(ui.text(listOf(a.kind, a.year, "${a.tracks.size} ${a.unit}").filter { it.isNotEmpty() }.joinToString(" · "), 14f, ui.muted).apply { gravity = Gravity.CENTER }, ui.lp(-1, -2, top = 4))
        val r = ui.row()
        r.addView(ui.button("Abspielen") { play(a.tracks, 0) }, ui.lp(0, -2, 1f))
        if (a.kind != "Hörbuch" && a.tracks.size > 1) r.addView(ui.button("Zufällig", false) { play(a.tracks, a.tracks.indices.random(), true) }, ui.lp(0, -2, 1f, start = 12))
        b.addView(r, ui.lp(-1, -2, top = 20, bottom = 12))
        if (a.text.isNotEmpty()) b.addView(ui.para(a.text))
        trackList(p, b, a.tracks, a.tracks.size, numbers = true) { t -> t.artist.takeIf { it != a.artist } ?: "" }
        ad(b)
    }

    // ---------- Suche ----------

    private fun search(p: Page) {
        val b = p.box
        b.addView(ui.title("Suche"))
        val out = ui.col()
        val input = field("Titel, Album, Künstler oder Sender").apply { imeOptions = EditorInfo.IME_ACTION_SEARCH }
        b.addView(input, ui.lp(-1, -2, top = 14)); b.addView(out)
        fun show(q: String) {
            out.removeAllViews(); p.refresh.clear()
            val s = q.trim().lowercase()
            fun hit(vararg v: String) = v.any { it.lowercase().contains(s) }
            if (s.isEmpty()) {
                if (Library.genres.size > 1) {
                    out.addView(ui.heading("Genres"))
                    Library.genres.chunked(2).forEach { pair ->
                        val r = ui.row()
                        pair.forEachIndexed { i, g ->
                            r.addView(ui.asButton(ui.text(g, 17f, Color.WHITE, true, 2), null) { input.setText(g); input.setSelection(g.length) }
                                .apply { background = ui.ripple(ui.gradientFor(g, 18), 18); setPadding(ui.dp(16), ui.dp(14), ui.dp(12), ui.dp(14)) }, ui.lp(0, 88, 1f, end = if (i == 0) 12 else 0))
                        }
                        if (pair.size == 1) r.addView(View(this), ui.lp(0, 1, 1f))
                        out.addView(r, ui.lp(-1, -2, bottom = 12))
                    }
                }
                out.addView(ui.heading("Alle Titel"))
                if (Library.loaded) trackList(p, out, Library.tracks, Library.tracks.size) else out.addView(ui.para("Musik wird geladen …"))
                return
            }
            val albums = (Library.albums + Library.books).filter { hit(it.name, it.artist, *it.genres.toTypedArray()) }
            val tracks = (Library.tracks + Library.podcasts).filter { hit(it.title, it.artist, it.album, *it.genres.toTypedArray()) }
            val st = stations.filter { hit(it.name, it.desc) }
            if (albums.isEmpty() && tracks.isEmpty() && st.isEmpty()) out.addView(ui.para("Nichts gefunden für „${q.trim()}“."), ui.lp(-1, -2, top = 16))
            if (albums.isNotEmpty()) { out.addView(ui.heading("Alben und Hörbücher")); out.addView(ui.strip(albums.map(::albumTile), 14)) }
            if (tracks.isNotEmpty()) { out.addView(ui.heading("Titel")); trackList(p, out, tracks, tracks.size) }
            if (st.isNotEmpty()) { out.addView(ui.heading("Sender")); st.forEach { stationRow(p, out, it) } }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable?) { show(e.toString()); p.refresh.forEach { it() } }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        input.setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
        show("")
    }

    private fun field(hintText: String, password: Boolean = false) = EditText(this).apply {
        hint = hintText; setHintTextColor(ui.muted); setTextColor(ui.ink); textSize = 16f; setSingleLine()
        background = ui.bg(ui.card2, 18); setPadding(ui.dp(18), ui.dp(15), ui.dp(18), ui.dp(15))
        if (password) { val f = typeface; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; typeface = f }
    }

    // ---------- Radio ----------

    private fun radio(p: Page) {
        val b = p.box
        b.addView(ui.title("Radio"))
        b.addView(liveCard(p), ui.lp(-1, -2, top = 16))
        ad(b)
        if (stations.isNotEmpty()) {
            b.addView(ui.heading("Berliner Radiosender"))
            stations.forEach { stationRow(p, b, it) }
        }
        if (slots.isEmpty()) return
        b.addView(ui.heading("Sendungen auf ${Radio.NAME}"))
        val cal = Calendar.getInstance()
        val today = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        fun min(t: String) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        slots.sortedBy { it.start }.forEach { s ->
            val live = today in s.days && now >= min(s.start) && now < min(s.end)
            val c = ui.col().apply { background = ui.bg(ui.card, 18); setPadding(ui.dp(18), ui.dp(14), ui.dp(18), ui.dp(14)) }
            c.addView(ui.text(s.title, 16f, ui.ink, true))
            c.addView(ui.text(Radio.dayLabel(s.days) + " · " + s.start + " bis " + s.end + " Uhr" + (if (s.host.isNotEmpty()) " · mit ${s.host}" else "") + if (live) " · läuft gerade" else "", 14f, if (live) ui.accent else ui.muted), ui.lp(-1, -2, top = 3))
            b.addView(c, ui.lp(-1, -2, bottom = 10))
        }
    }

    private fun stationLogo(s: Radio.Station, radius: Int): View {
        val box = ui.cover(s.logo, s.name, radius, 200, R.drawable.i_radio)
        if (s.logo.isEmpty()) {
            box.removeViewAt(0)
            val short = s.name.split(" ").filter { it.first().isLetterOrDigit() }.let { w -> if (w.size > 1) w.take(2).joinToString("") { it.take(1) } else s.name.take(2) }.uppercase()
            box.addView(ui.text(short, 18f, Color.WHITE, true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
        }
        return box
    }

    private fun stationRow(p: Page, b: LinearLayout, s: Radio.Station) {
        fun on() = Playback.mode == Playback.Mode.STATION && Playback.station?.stream == s.stream
        val r = ui.asButton(ui.row(), null) { if (on()) Playback.toggle(this) else Playback.playStation(this, s) }
            .apply { background = ui.ripple(ui.bg(ui.card, 18), 18); setPadding(ui.dp(12), ui.dp(10), ui.dp(14), ui.dp(10)) }
        r.addView(stationLogo(s, 14), ui.lp(52, 52, end = 14))
        val c = ui.col()
        c.addView(ui.text(s.name, 16f, ui.ink, true, 1))
        val sub = ui.text(s.desc, 13f, ui.muted, false, 1)
        c.addView(sub, ui.lp(-1, -2, top = 2))
        r.addView(c, ui.lp(0, -2, 1f, end = 8))
        val icon = ui.symbol(R.drawable.i_play_arrow, ui.ink)
        r.addView(icon, ui.lp(28, 28))
        b.addView(r, ui.lp(-1, -2, bottom = 10))
        p.refresh += {
            icon.setImageResource(if (on() && Playback.playing) R.drawable.i_pause else R.drawable.i_play_arrow)
            icon.imageTintList = ColorStateList.valueOf(if (on()) ui.accent else ui.ink)
            sub.text = if (on()) Playback.status.ifEmpty { Playback.subtitle } else s.desc
        }
    }

    // ---------- Konto ----------

    private fun account(p: Page) {
        val b = p.box
        b.addView(ui.title("Konto"))
        updateCard()?.let { b.addView(it, ui.lp(-1, -2, top = 16)) }
        val premium = Session.isPremium(this)
        if (Session.loggedIn(this)) {
            val r = ui.row().apply { background = ui.bg(ui.card, 22); setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18)) }
            r.addView(ui.text(Session.name(this).take(1).uppercase().ifEmpty { "?" }, 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = ui.brand(28) }, ui.lp(56, 56, end = 16))
            val c = ui.col()
            c.addView(ui.text(Session.name(this).ifEmpty { "Angemeldet" }, 19f, ui.ink, true, 1))
            c.addView(ui.text(if (premium) "Premium, ohne Werbung" else "Kostenlos, mit Werbung", 14f, ui.accent, true), ui.lp(-1, -2, top = 3))
            r.addView(c, ui.lp(0, -2, 1f))
            b.addView(r, ui.lp(-1, -2, top = 16))
        } else {
            b.addView(ui.para("Du kannst alles ohne Konto hören. Mit Premium verschwindet die Werbung, dafür meldest du dich hier an."))
            val user = field("E-Mail oder Benutzername").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS; setAutofillHints(View.AUTOFILL_HINT_USERNAME); imeOptions = EditorInfo.IME_ACTION_NEXT }
            val pass = field("Passwort", true).apply { setAutofillHints(View.AUTOFILL_HINT_PASSWORD); imeOptions = EditorInfo.IME_ACTION_DONE }
            b.addView(user, ui.lp(-1, -2, top = 8)); b.addView(pass, ui.lp(-1, -2, top = 10))
            val info = ui.text("", 14f, ui.accent)
            var busy = false
            fun go() {
                if (busy) return
                busy = true; hideKeyboard(); info.text = "Anmeldung läuft …"
                val u = user.text.toString().trim(); val pw = pass.text.toString()
                background({ Session.login(this, u, pw) }) { m -> busy = false; if (m == null) { toast("Angemeldet"); select(3) } else info.text = m }
            }
            pass.setOnEditorActionListener { _, _, _ -> go(); true }
            b.addView(ui.button("Anmelden") { go() }, ui.lp(-1, -2, top = 14))
            b.addView(info, ui.lp(-1, -2, top = 10))
            val links = ui.row()
            links.addView(ui.button("Konto anlegen", false) { web("https://oneberlinmedia.de/mein-konto/") }, ui.lp(0, -2, 1f, end = 10))
            links.addView(ui.button("Passwort neu", false) { web("https://oneberlinmedia.de/mein-konto/lost-password/") }, ui.lp(0, -2, 1f))
            b.addView(links, ui.lp(-1, -2, top = 4))
        }
        if (!premium) {
            val c = ui.col().apply { background = ui.brand(24); setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(20)) }
            c.addView(ui.text("Premium", 22f, Color.WHITE, true))
            c.addView(ui.text("Alles ohne Werbung hören. Keine automatische Abbuchung.", 15f, Color.WHITE), ui.lp(-1, -2, top = 4))
            listOf("1 Monat" to "4,99 €", "6 Monate" to "24,99 €", "12 Monate" to "44,99 €").forEach { (n, pr) ->
                val r = ui.row().apply { background = ui.bg(0x40000000, 14); setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12)) }
                r.addView(ui.text(n, 16f, Color.WHITE, true), ui.lp(0, -2, 1f)); r.addView(ui.text(pr, 16f, Color.WHITE, true))
                c.addView(r, ui.lp(-1, -2, top = 8))
            }
            c.addView(ui.asButton(ui.text("Premium auf der Website holen", 16f, ui.page, true), null) { web("https://oneberlinmedia.de/premium/") }
                .apply { gravity = Gravity.CENTER; background = ui.ripple(ui.bg(Color.WHITE, 26), 26); setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14)) }, ui.lp(-1, -2, top = 14))
            b.addView(c, ui.lp(-1, -2, top = 24))
        }
        val list = ui.col().apply { background = ui.bg(ui.card, 22); setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6)) }
        fun entry(icon: Int, t: String, click: () -> Unit) {
            val r = ui.asButton(ui.row(), null, click).apply { background = ui.ripple(ui.bg(Color.TRANSPARENT, 18), 18); setPadding(ui.dp(14), ui.dp(15), ui.dp(12), ui.dp(15)) }
            r.addView(ui.symbol(icon, ui.accent), ui.lp(24, 24, end = 16)); r.addView(ui.text(t, 16f), ui.lp(0, -2, 1f)); r.addView(ui.symbol(R.drawable.i_chevron_right, ui.muted), ui.lp(22, 22))
            list.addView(r)
        }
        if (Session.loggedIn(this) && !premium) entry(R.drawable.i_refresh, "Premium gekauft? Status prüfen") {
            background({ Session.refresh(this) }) { ok -> toast(if (!ok) "Keine Verbindung." else if (Session.isPremium(this)) "Premium ist aktiv." else "Für dieses Konto ist kein Premium eingetragen."); select(3) }
        }
        entry(R.drawable.i_system_update, "Nach Updates suchen") { checkUpdate(true) }
        entry(R.drawable.i_person, "Datenschutz") { web("https://oneberlinmedia.de/datenschutz/") }
        if (Session.loggedIn(this)) entry(R.drawable.i_logout, "Abmelden") { Session.logout(this); select(3) }
        b.addView(list, ui.lp(-1, -2, top = 24))
        b.addView(ui.text("Klangblick ${BuildConfig.VERSION_NAME} · früher OneStream", 13f, ui.muted).apply { gravity = Gravity.CENTER }, ui.lp(-1, -2, top = 18))
    }

    // ---------- Update ----------

    private fun checkUpdate(asked: Boolean) {
        if (asked) toast("Suche nach Updates …")
        background({ try { Result.success(Updater.check(this)) } catch (e: Exception) { Result.failure(e) } }) { r ->
            r.onSuccess { u ->
                update = u
                if (u != null) redraw() else if (asked) toast("Du hast die neueste Version.")
            }.onFailure { if (asked) toast("Der Update-Server ist gerade nicht erreichbar.") }
        }
    }

    private fun redraw() { if (pages.size == 1 && (tab == 0 || tab == 3)) select(tab, keep = true) }

    private fun updateCard(): View? {
        val u = update ?: return null
        val c = ui.col().apply { background = ui.bg(ui.card2, 22); setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16)) }
        val r = ui.row()
        r.addView(ui.symbol(R.drawable.i_system_update, ui.accent), ui.lp(26, 26, end = 12))
        r.addView(ui.text("Update ${u.version} ist da", 17f, ui.ink, true), ui.lp(0, -2, 1f))
        c.addView(r)
        if (updateText.isNotEmpty()) c.addView(ui.text(updateText, 14f, ui.muted).also { updateLine = it }, ui.lp(-1, -2, top = 8))
        if (!updating) c.addView(ui.button("Jetzt aktualisieren") { startUpdate() }, ui.lp(-1, -2, top = 12))
        return c
    }

    private var updateLine: TextView? = null

    private fun startUpdate() {
        val u = update ?: return
        if (updating) return
        if (!Updater.allowed(this)) {
            AlertDialog.Builder(this).setTitle("Einmal erlauben").setMessage("Android fragt, ob Klangblick Updates installieren darf. Schalte auf der nächsten Seite „Dieser Quelle vertrauen“ ein und geh zurück. Danach geht es von allein weiter.")
                .setPositiveButton("Weiter") { _, _ -> askedPermission = true; Updater.askPermission(this) }.setNegativeButton("Abbrechen", null).show()
            return
        }
        updating = true; updateText = "Wird geladen …"; redraw()
        fun finish(m: String) { updating = false; updateText = m; redraw() }
        Thread {
            try {
                var last = -1
                Updater.install(this, u, { pct -> if (pct != last) { last = pct; runOnUiThread { updateLine?.text = if (pct < 100) "Wird geladen … $pct %" else "Wird installiert …" } } }) { err ->
                    if (err != null) finish(if (err.isEmpty()) "Die Installation wurde abgebrochen." else "Android hat die Installation abgelehnt: $err")
                }
            } catch (e: Exception) {
                runOnUiThread { finish("Das Update konnte nicht geladen werden. Bitte noch einmal versuchen.") }
            }
        }.start()
    }

    // ---------- Player ----------

    private fun refreshPlayer() {
        pages.lastOrNull()?.refresh?.forEach { it() }
        if (Playback.mode == Playback.Mode.NONE) { mini.visibility = View.GONE; if (playerBox.visibility == View.VISIBLE) closePlayer() }
        else { if (mini.childCount == 0) buildMini(); mini.visibility = View.VISIBLE; miniRefresh?.invoke() }
        playerRefresh?.invoke()
        setTick()
    }

    private var miniRefresh: (() -> Unit)? = null
    private var miniLine: Progress? = null

    /** Schmaler Fortschrittsbalken. Zeichnet nur neu, damit Vorleseprogramme nicht jede Sekunde eine Änderung gemeldet bekommen. */
    private class Progress(act: Activity, private val fill: GradientDrawable) : View(act) {
        var part = 0f
            set(v) { if (v != field) { field = v; invalidate() } }
        override fun onDraw(c: android.graphics.Canvas) { fill.setBounds(0, 0, (width * part).toInt(), height); fill.draw(c) }
    }

    private fun buildMini() {
        val c = ui.asButton(ui.col(), null) { openPlayer() }.apply { background = ui.ripple(ui.bg(ui.card2, 20), 20); clipToOutline = true }
        val r = ui.row().apply { setPadding(ui.dp(10), ui.dp(8), ui.dp(6), ui.dp(8)) }
        val pic = FrameLayout(this)
        r.addView(pic, ui.lp(46, 46, end = 12))
        val t = ui.col()
        val name = ui.text("", 15f, ui.ink, true, 1); val sub = ui.text("", 13f, ui.muted, false, 1)
        t.addView(name); t.addView(sub)
        r.addView(t, ui.lp(0, -2, 1f))
        val btn = ui.iconButton(R.drawable.i_pause, "Pause", pad = 10) { Playback.toggle(this) }
        r.addView(btn, ui.lp(48, 48))
        val close = ui.iconButton(R.drawable.i_close, "Wiedergabe beenden", ui.muted, 13) { Playback.stop() }
        r.addView(close, ui.lp(48, 48))
        c.addView(r)
        val line = Progress(this, ui.brand(0))
        c.addView(line, LinearLayout.LayoutParams(-1, ui.dp(3)))
        miniLine = line
        mini.addView(c, FrameLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(2)) })
        var shown: String? = null
        miniRefresh = {
            name.text = Playback.title
            sub.text = Playback.status.ifEmpty { Playback.subtitle }
            btn.setImageResource(if (Playback.playing) R.drawable.i_pause else R.drawable.i_play_arrow)
            btn.contentDescription = if (Playback.playing) "Pause" else "Weiterspielen"
            val key = Playback.cover + Playback.mode + Playback.title
            if (key != shown) { shown = key; pic.removeAllViews(); pic.addView(ui.cover(Playback.cover, Playback.title, 12, 160, if (Playback.mode == Playback.Mode.MUSIC) R.drawable.i_music_note else R.drawable.i_radio), FrameLayout.LayoutParams(-1, -1)) }
        }
    }

    private var playerTick: (() -> Unit)? = null

    private fun setTick() {
        tick = {
            val d = Playback.duration
            miniLine?.part = if (Playback.mode == Playback.Mode.MUSIC && d > 0) (Playback.position.toFloat() / d).coerceIn(0f, 1f) else 0f
            playerTick?.invoke()
        }
    }

    private fun closePlayer() {
        playerBox.visibility = View.GONE; playerBox.removeAllViews(); playerRefresh = null; playerTick = null
        body.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        updateBack()
    }

    private fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    private fun openPlayer() {
        if (Playback.mode == Playback.Mode.NONE) return
        hideKeyboard()
        playerBox.removeAllViews()
        playerBox.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#4B1FA8"), Color.parseColor("#3A1450"), ui.page))
        val sv = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        val c = ui.col(Gravity.CENTER_HORIZONTAL).apply { setPadding(ui.dp(24), ui.dp(8), ui.dp(24), ui.dp(24)) }
        sv.addView(c)
        playerBox.addView(sv, FrameLayout.LayoutParams(-1, -1))
        val top = ui.row()
        top.addView(ui.iconButton(R.drawable.i_expand_more, "Player schließen", pad = 8) { closePlayer() }, ui.lp(48, 48))
        val from = ui.text("", 14f, ui.ink, true, 1).apply { gravity = Gravity.CENTER }
        top.addView(from, ui.lp(0, -2, 1f)); top.addView(View(this), ui.lp(48, 48))
        c.addView(top, ui.lp(-1, -2))
        val conf = resources.configuration
        val side = minOf(conf.screenWidthDp - 72, conf.screenHeightDp - 440, 360).coerceAtLeast(140)
        c.addView(View(this), ui.lp(1, 0, 1f))
        val pic = FrameLayout(this)
        c.addView(pic, ui.lp(side, side))
        c.addView(View(this), ui.lp(1, 0, 1f))
        val name = ui.text("", 24f, ui.ink, true, 2).apply { gravity = Gravity.CENTER }
        val sub = ui.text("", 16f, ui.muted, false, 2).apply { gravity = Gravity.CENTER }
        c.addView(name, ui.lp(-1, -2, top = 20)); c.addView(sub, ui.lp(-1, -2, top = 6))
        val pill = livePill()
        c.addView(pill, ui.lp(-2, -2, top = 14))
        val status = ui.text("", 14f, ui.accent).apply { gravity = Gravity.CENTER }
        c.addView(status, ui.lp(-1, -2, top = 8))

        val times = ui.row()
        val left = ui.text("0:00", 13f, ui.muted); val right = ui.text("0:00", 13f, ui.muted)
        var dragging = false
        val bar = SeekBar(this).apply {
            max = 1000; contentDescription = "Stelle im Titel"
            progressTintList = ColorStateList.valueOf(ui.accent); thumbTintList = ColorStateList.valueOf(Color.WHITE); progressBackgroundTintList = ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) {
                    if (!user) return
                    left.text = clock(Playback.duration * v / 1000)
                    if (!dragging) Playback.seek(Playback.duration * v / 1000)
                }
                override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(s: SeekBar) { dragging = false; Playback.seek(Playback.duration * s.progress / 1000) }
            })
        }
        c.addView(bar, ui.lp(-1, 36, top = 8))
        times.addView(left, ui.lp(0, -2, 1f)); times.addView(right)
        c.addView(times, ui.lp(-1, -2))

        val keys = ui.row().apply { gravity = Gravity.CENTER }
        val shuffle = ui.iconButton(R.drawable.i_shuffle, "Zufällige Reihenfolge") { Playback.toggleShuffle() }
        val prev = ui.iconButton(R.drawable.i_skip_previous, "Vorheriger Titel", pad = 8) { Playback.prev() }
        val play = ui.roundButton(R.drawable.i_pause, "Pause", Color.WHITE, ui.page, 18) { Playback.toggle(this) }
        val next = ui.iconButton(R.drawable.i_skip_next, "Nächster Titel", pad = 8) { Playback.next() }
        val repeat = ui.iconButton(R.drawable.i_repeat, "Wiederholen") { Playback.cycleRepeat() }
        keys.addView(shuffle, ui.lp(48, 48)); keys.addView(prev, ui.lp(56, 56, start = 6)); keys.addView(play, ui.lp(76, 76, start = 10, end = 10)); keys.addView(next, ui.lp(56, 56, end = 6)); keys.addView(repeat, ui.lp(48, 48))
        c.addView(keys, ui.lp(-1, -2, top = 14))
        val coming = ui.text("", 14f, ui.muted, false, 2).apply { gravity = Gravity.CENTER }
        c.addView(coming, ui.lp(-1, -2, top = 18))

        var shown: String? = null
        playerRefresh = {
            val music = Playback.mode == Playback.Mode.MUSIC
            from.text = when (Playback.mode) { Playback.Mode.MUSIC -> Playback.track?.album?.ifEmpty { null } ?: "Einzelne Titel"; Playback.Mode.RADIO -> Radio.NAME; else -> "Berliner Radiosender" }
            name.text = Playback.title; sub.text = Playback.subtitle
            status.text = Playback.status; status.visibility = if (Playback.status.isEmpty()) View.GONE else View.VISIBLE
            pill.visibility = if (music) View.GONE else View.VISIBLE
            for (v in listOf(bar, times, shuffle, prev, next, repeat)) v.visibility = if (music) View.VISIBLE else View.GONE
            play.setImageResource(if (Playback.playing) R.drawable.i_pause else R.drawable.i_play_arrow)
            play.contentDescription = if (Playback.playing) "Pause" else "Weiterspielen"
            shuffle.imageTintList = ColorStateList.valueOf(if (Playback.shuffle) ui.accent else ui.muted); shuffle.isSelected = Playback.shuffle
            repeat.setImageResource(if (Playback.repeat == Player.REPEAT_MODE_ONE) R.drawable.i_repeat_one else R.drawable.i_repeat)
            repeat.imageTintList = ColorStateList.valueOf(if (Playback.repeat == Player.REPEAT_MODE_OFF) ui.muted else ui.accent)
            repeat.contentDescription = when (Playback.repeat) { Player.REPEAT_MODE_OFF -> "Wiederholen aus"; Player.REPEAT_MODE_ONE -> "Diesen Titel wiederholen"; else -> "Alle wiederholen" }
            val follow = if (Playback.mode == Playback.Mode.RADIO) Radio.now?.let { n -> n.next.firstOrNull { it.title.isNotEmpty() && it.id != n.shown?.id } } else null
            coming.text = follow?.let { "Danach: " + listOf(it.title, it.artist).filter { s -> s.isNotEmpty() }.joinToString(", ") } ?: ""
            val key = Playback.cover + Playback.mode + Playback.title
            if (key != shown) { shown = key; pic.removeAllViews(); pic.addView(ui.cover(Playback.cover, Playback.title, 28, 800, if (music) R.drawable.i_music_note else R.drawable.i_radio), FrameLayout.LayoutParams(-1, -1)) }
        }
        playerTick = {
            val d = Playback.duration
            fun TextView.put(t: String) { if (text.toString() != t) text = t }
            if (!dragging) { bar.progress = if (d > 0) (Playback.position * 1000 / d).toInt() else 0; left.put(clock(Playback.position)) }
            right.put(if (d > 0) clock(d) else "")
        }
        playerRefresh?.invoke(); playerTick?.invoke(); setTick()
        playerBox.visibility = View.VISIBLE
        body.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        updateBack()
    }

    // ---------- Werbung (Awin) ----------

    private fun ad(parent: LinearLayout) {
        if (Session.isPremium(this)) return
        val box = ui.col(Gravity.CENTER_HORIZONTAL).apply { visibility = View.GONE; background = ui.bg(ui.card, 20); setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(12)) }
        box.addView(ui.text("Anzeige", 12f, ui.muted))
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        box.addView(img, ui.lp(300, 250, top = 6))
        parent.addView(box, ui.lp(-1, -2, top = 24))
        background({ Ads.pick().let { it to Ads.bitmap(it) } }) { (ad, bmp) ->
            if (bmp == null) return@background
            img.setImageBitmap(bmp)
            ui.asButton(img, "Anzeige: ${ad.alt}") { web(ad.click) }
            box.visibility = View.VISIBLE
        }
    }

    private fun web(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { toast("Kein Browser gefunden.") } }
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}
