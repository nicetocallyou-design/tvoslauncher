package tv.glass.launcher.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import tv.glass.launcher.adapters.AppAdapter
import tv.glass.launcher.adapters.CardExtra
import tv.glass.launcher.apps.AppRepository
import tv.glass.launcher.apps.IconLoader
import tv.glass.launcher.media.MediaMonitor
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.screensaver.ScreensaverActivity
import tv.glass.launcher.settings.GlobalPrefs
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp
import tv.glass.launcher.wallpaper.WallpaperStore

class HomeActivity : Activity(), AppAdapter.Callbacks, ControlCenter.Host, MediaMonitor.Listener {
    companion object {
        const val T_HOME = 0
        const val T_MOVIES = 1
        const val T_SHOWS = 2
        const val T_APPS = 3
        const val T_GAMES = 4
        const val T_SETTINGS = 5
        private val TAB_NAMES = listOf("Home", "Movies", "TV Shows", "Apps", "Games", "Settings")
    }

    private lateinit var prefs: Prefs
    private lateinit var global: GlobalPrefs
    private lateinit var repo: AppRepository
    private lateinit var wallpapers: WallpaperStore
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var bgA: ImageView
    private lateinit var bgB: ImageView
    private lateinit var scrim: ScrimView
    private lateinit var nav: NavBar
    private lateinit var container: FrameLayout
    private lateinit var cluster: LinearLayout

    // Home page
    private lateinit var homePage: ScrollPage
    private lateinit var heroGroup: FrameLayout
    private lateinit var heroEyebrow: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroDesc: TextView
    private lateinit var heroPlay: TextView
    private lateinit var heroInfo: TextView
    private lateinit var heroArt: AppCardView
    private lateinit var heroDots: LinearLayout
    private lateinit var dockPanel: FrameLayout
    private lateinit var dockAdapter: AppAdapter
    private lateinit var dockHint: TextView
    private val rowViews = LinkedHashMap<String, RowView>()
    private var appliedOrder: List<String> = emptyList()

    // Other pages
    private lateinit var moviesApps: RowView
    private lateinit var moviesRecent: RowView
    private lateinit var showsApps: RowView
    private lateinit var showsRecent: RowView
    private lateinit var appsPage: GridPage
    private lateinit var gamesPage: GridPage
    private lateinit var pages: List<View>

    private var tab = T_HOME
    private var heroApp: AppEntry? = null
    private var heroItems: List<AppEntry> = emptyList()
    private var nowPlaying: MediaMonitor.Snapshot? = null
    private var shownWallpaper: String? = null
    private var dynamicTick = 0
    private var appsFilter = "All"
    private var resumed = false
    private var loadedProfile = ""
    private var loadedTheme = -1
    private var loadedScale = -1
    private var pendingHero: Runnable? = null

    private val dynamicRunnable = object : Runnable {
        override fun run() {
            if (prefs.wallpaperId == "dynamic" && prefs.autoTransitions) {
                dynamicTick++
                applyWallpaper(true)
            }
            handler.postDelayed(this, 45000)
        }
    }

    private val carouselRunnable = object : Runnable {
        override fun run() {
            val busy = heroPlay.hasFocus() || heroInfo.hasFocus() || !hasWindowFocus()
            if (resumed && tab == T_HOME && prefs.carousel && prefs.section("hero") && heroItems.size > 1 && !busy) advanceHero(1)
            handler.postDelayed(this, 8000)
        }
    }

    private val idleRunnable = Runnable {
        if (resumed && hasWindowFocus()) startScreensaver() else rescheduleIdle()
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { refreshApps() }
    }

    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(UiScale.wrap(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        global = GlobalPrefs(this)
        Theme.apply(prefs)
        loadedProfile = prefs.profileId
        loadedTheme = prefs.theme
        loadedScale = prefs.uiScale
        repo = AppRepository(this, prefs)
        wallpapers = WallpaperStore(this, prefs.profileId)
        IconLoader.init(this)
        buildUi()
        setContentView(buildRoot())
        showTab(prefs.startTab)
        applyAppearance()
        applyWallpaper(false)
        refreshApps()
    }

    // ---------------------------------------------------------------- UI construction

    private fun buildRoot(): View {
        val root = FrameLayout(this)
        root.setBackgroundColor(if (Theme.light) 0xFFF4F5F7.toInt() else 0xFF000000.toInt())
        root.clipChildren = false
        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        val wc = ViewGroup.LayoutParams.WRAP_CONTENT
        root.addView(bgA, FrameLayout.LayoutParams(mp, mp))
        root.addView(bgB, FrameLayout.LayoutParams(mp, mp))
        root.addView(scrim, FrameLayout.LayoutParams(mp, mp))
        root.addView(container, FrameLayout.LayoutParams(mp, mp))
        root.addView(nav, FrameLayout.LayoutParams(wc, wc, Gravity.TOP or Gravity.START).apply { topMargin = dp(28); marginStart = dp(56) })
        root.addView(cluster, FrameLayout.LayoutParams(wc, wc, Gravity.TOP or Gravity.END).apply { topMargin = dp(34); marginEnd = dp(56) })
        return root
    }

    private fun buildUi() {
        bgA = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        bgB = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        scrim = ScrimView(this)
        container = FrameLayout(this)
        container.clipChildren = false

        nav = NavBar(this, prefs, TAB_NAMES)
        nav.onTabFocused = { i -> if (i != T_SETTINGS && i != tab) showTab(i) }
        nav.onTabClicked = { i -> if (i == T_SETTINGS) openSettings() else { showTab(i); focusContent() } }

        buildCluster()
        buildHomePage()
        buildOtherPages()
        pages = listOf(homePage, moviesPage(), showsPage(), appsPage, gamesPage)
        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        pages.forEach { container.addView(it, FrameLayout.LayoutParams(mp, mp)) }
    }

    private lateinit var moviesScroll: ScrollPage
    private lateinit var showsScroll: ScrollPage
    private fun moviesPage(): View = moviesScroll
    private fun showsPage(): View = showsScroll

    private fun buildCluster() {
        cluster = LinearLayout(this)
        cluster.gravity = Gravity.CENTER_VERTICAL
        cluster.clipChildren = false
        val search = makePill(this, prefs, "Search", 17f)
        search.setPadding(dp(20), dp(10), dp(20), dp(10))
        search.setOnClickListener { openSearch() }
        val ctl = makePill(this, prefs, "Control Center", 17f)
        ctl.setPadding(dp(20), dp(10), dp(20), dp(10))
        ctl.setOnClickListener { openControlCenter() }
        val av = Avatar.make(this, global.current(), 42)
        av.foreground = Glass.ringSelector(this, 21)
        av.isFocusable = true
        av.isClickable = true
        av.contentDescription = "Profile: " + global.current().name
        Anim.attachFocusScale(av, prefs, 1.12f) { av.isActivated = it }
        av.setOnClickListener { switchProfile() }
        cluster.addView(search)
        cluster.addView(ctl, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
        cluster.addView(av, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(14) })
    }

    private fun buildHomePage() {
        homePage = ScrollPage(this)
        homePage.scrolled = { y -> bgA.translationY = -y * 0.12f; bgB.translationY = -y * 0.12f }
        val c = homePage.content
        val heroH = (resources.displayMetrics.heightPixels * 0.52f).toInt()

        heroGroup = FrameLayout(this)
        heroGroup.clipChildren = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(72), 0, 0, dp(24))
        heroEyebrow = Glass.text(this, "", 16f, Glass.DIM, "sans-serif-medium")
        heroTitle = Glass.text(this, "", 46f, Glass.WHITE, "sans-serif-medium").apply { maxLines = 2 }
        heroDesc = Glass.text(this, "", 18f, Glass.DIM).apply { maxLines = 3; setLineSpacing(0f, 1.15f) }
        heroDesc.setPadding(0, dp(12), 0, 0)
        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.clipChildren = false
        heroPlay = makePill(this, prefs, "Open")
        heroInfo = makePill(this, prefs, "More Info")
        btns.addView(heroPlay)
        btns.addView(heroInfo, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(16) })
        btns.setPadding(0, dp(24), 0, 0)
        heroDots = LinearLayout(this)
        heroDots.gravity = Gravity.CENTER_VERTICAL
        col.addView(heroEyebrow)
        col.addView(heroTitle, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        col.addView(heroDesc)
        col.addView(btns)
        col.addView(heroDots, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(18) })
        val textW = (resources.displayMetrics.widthPixels * 0.5f).toInt()
        heroGroup.addView(col, FrameLayout.LayoutParams(textW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))

        heroArt = AppCardView(this, prefs, dp(384), dp(216), true, 14f, false)
        heroArt.label.visibility = View.GONE
        heroArt.elevation = dp(10).toFloat()
        heroGroup.addView(heroArt, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END).apply { marginEnd = dp(72); bottomMargin = dp(30) })

        heroPlay.setOnClickListener {
            val a = heroApp
            if (a == null) openSettings() else if (isNowPlaying(a)) openNowPlaying() else launch(a)
        }
        heroInfo.setOnClickListener { heroApp?.let { a -> showAppDetails(this, repo, a) { launch(a) } } }
        val heroKeys = View.OnKeyListener { v, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN || heroItems.size < 2) false
            else if (v === heroPlay && code == KeyEvent.KEYCODE_DPAD_LEFT) { advanceHero(-1); true }
            else if (v === heroInfo && code == KeyEvent.KEYCODE_DPAD_RIGHT) { advanceHero(1); true }
            else false
        }
        heroPlay.setOnKeyListener(heroKeys)
        heroInfo.setOnKeyListener(heroKeys)
        c.addView(heroGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heroH))

        // Dock
        dockPanel = FrameLayout(this)
        dockPanel.background = Glass.panel(this, 36, 0x80202328.toInt())
        dockPanel.clipChildren = false
        dockAdapter = AppAdapter(prefs, 124, 124, false, 14f, this)
        val dockList = RecyclerView(this)
        dockList.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        dockList.adapter = dockAdapter
        dockList.clipToPadding = false
        dockList.clipChildren = false
        dockList.isFocusable = false
        dockList.itemAnimator = null
        dockList.overScrollMode = View.OVER_SCROLL_NEVER
        dockList.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        dockList.setPadding(dp(18), dp(22), dp(18), dp(16))
        dockPanel.addView(dockList, FrameLayout.LayoutParams(-1, -2))
        c.addView(dockPanel, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(62), 0, dp(62), 0) })
        dockHint = Glass.text(this, "", 15f, Glass.DIM)
        dockHint.setPadding(dp(80), dp(10), dp(72), dp(14))
        c.addView(dockHint)
        c.addView(View(this), LinearLayout.LayoutParams(-1, dp(80)))

        rowViews["continue"] = RowView(this, prefs, "Continue Watching", this)
        rowViews["recent"] = RowView(this, prefs, "Recently Used Apps", this)
        rowViews["yours"] = RowView(this, prefs, "Your Apps", this)
        rowViews["recommended"] = RowView(this, prefs, "Recommended", this)
        rowViews["movies"] = RowView(this, prefs, "Movies", this)
        rowViews["shows"] = RowView(this, prefs, "TV Shows", this)
        applyOrder()
    }

    /** Places the home rows in the user's chosen order (rows sit between the dock hint and the bottom spacer). */
    private fun applyOrder() {
        val order = prefs.sectionOrder
        if (order == appliedOrder) return
        val c = homePage.content
        rowViews.values.forEach { c.removeView(it) }
        var idx = 3
        order.forEach { id -> rowViews[id]?.let { c.addView(it, idx++, LinearLayout.LayoutParams(-1, -2)) } }
        appliedOrder = order
    }

    private fun buildOtherPages() {
        fun rowsPage(title: String, note: String, vararg rows: RowView): ScrollPage {
            val p = ScrollPage(this)
            val h = Glass.text(this, title, 36f, Glass.WHITE, "sans-serif-medium")
            h.setPadding(dp(72), dp(118), dp(72), 0)
            p.content.addView(h)
            val n = Glass.text(this, note, 16f, Glass.DIM)
            n.setPadding(dp(72), dp(8), dp(72), dp(22))
            p.content.addView(n)
            rows.forEach { p.content.addView(it, LinearLayout.LayoutParams(-1, -2)) }
            p.content.addView(View(this), LinearLayout.LayoutParams(-1, dp(80)))
            return p
        }
        val note = "These rows list real apps installed on this box. Titles and posters need a media provider, which Android does not give to launchers."
        moviesApps = RowView(this, prefs, "Video Apps", this)
        moviesRecent = RowView(this, prefs, "Recently Opened", this)
        moviesScroll = rowsPage("Movies", note, moviesApps, moviesRecent)
        showsApps = RowView(this, prefs, "Live & TV Apps", this)
        showsRecent = RowView(this, prefs, "Recently Opened", this)
        showsScroll = rowsPage("TV Shows", note, showsApps, showsRecent)
        appsPage = GridPage(this, prefs, this)
        gamesPage = GridPage(this, prefs, this)
    }

    // ---------------------------------------------------------------- data binding

    private fun refreshApps() {
        repo.refresh { bindAll(); ensureFocus() }
    }

    private fun bindAll() {
        applyOrder()
        val vis = repo.visible()
        val fav = repo.favorites()
        val hist = repo.history()
        val histPkgs = hist.map { it.pkg }.toSet()
        val hidden = prefs.hidden

        heroGroup.visibility = if (prefs.section("hero")) View.VISIBLE else View.GONE
        dockPanel.visibility = if (prefs.section("dock")) View.VISIBLE else View.GONE
        homePage.content.setPadding(0, if (prefs.section("hero")) 0 else dp(112), 0, 0)

        val dock = if (fav.isNotEmpty()) fav else vis.take(12)
        dockAdapter.submit(dock)
        dockHint.visibility = if (vis.isEmpty() || fav.isNotEmpty() || !prefs.section("dock")) View.GONE else View.VISIBLE
        dockHint.text = "Press MENU or hold OK on any app to add it to your Dock."

        val videos = vis.filter { it.isVideo }
        val movies = when {
            videos.isNotEmpty() -> videos
            vis.any { it.media && !it.isGame } -> vis.filter { it.media && !it.isGame }
            else -> vis.filter { it.leanback && !it.isGame }
        }
        val movieSet = movies.map { it.pkg }.toSet()
        val shows = vis.filter { it.leanback && !it.isGame && it.pkg !in movieSet }

        // Continue Watching: only from real playback data saved by the media monitor.
        val cont = prefs.continueItems()
            .filter { it.pkg !in hidden && repo.entry(it.pkg) != null && it.dur > 0 }
            .distinctBy { it.pkg }
        val contApps = cont.mapNotNull { repo.entry(it.pkg) }
        val contExtras = HashMap<String, CardExtra>()
        cont.forEach { contExtras[it.pkg] = CardExtra(it.title, (it.pos.toFloat() / it.dur).coerceIn(0f, 1f)) }
        val contHint = if (MediaMonitor.hasAccess(this)) "Nothing to continue yet. Titles appear here when a video app reports real playback progress."
        else "Continue Watching needs media access. Open Control Center, then Now Playing, to allow it."

        rowViews["continue"]?.set(contApps, contHint, prefs.section("continue"), contExtras)
        rowViews["recent"]?.set(hist.take(15), "Apps you open will appear here.", prefs.section("recent"))
        rowViews["yours"]?.set(vis, null, prefs.section("yours"))
        rowViews["recommended"]?.set(vis.filter { it.pkg !in histPkgs }.sortedByDescending { it.leanback }.take(12), null, prefs.section("recommended"))
        rowViews["movies"]?.set(movies, "No video apps found on this device.", prefs.section("movies"))
        rowViews["shows"]?.set(shows, null, prefs.section("shows"))

        moviesApps.set(movies, "No video apps found on this device.", true)
        moviesRecent.set(hist.filter { it.pkg in movieSet }.take(15), null, true)
        showsApps.set(shows, "No additional TV apps found.", true)
        showsRecent.set(hist.filter { !it.isGame }.take(15), null, true)

        val games = vis.filter { it.isGame }
        gamesPage.set(games, "Games", "${games.size} games", "No games installed.")
        bindApps()

        nowPlaying = if (MediaMonitor.hasAccess(this)) MediaMonitor.current() else null
        val list = ArrayList<AppEntry>()
        nowPlaying?.let { s -> repo.entry(s.pkg)?.let { if (it.pkg !in hidden) list.add(it) } }
        (hist.take(4) + fav.take(3) + listOfNotNull(vis.firstOrNull { it.isVideo })).forEach { if (list.none { x -> x.pkg == it.pkg }) list.add(it) }
        if (list.isEmpty()) vis.firstOrNull()?.let { list.add(it) }
        heroItems = list.take(6)

        val cur = heroApp
        if (cur == null || vis.none { it.pkg == cur.pkg }) setHero(heroItems.firstOrNull(), false) else setHero(cur, false)
    }

    private fun bindApps() {
        val vis = repo.visible()
        val fav = repo.favorites()
        val hist = repo.history()
        val hiddenApps = repo.hiddenApps()
        val labels = ArrayList<String>()
        labels.add("All"); labels.add("Favorites"); labels.add("Recent")
        labels.addAll(repo.groups())
        if (hiddenApps.isNotEmpty()) labels.add("Hidden")
        if (appsFilter !in labels) appsFilter = "All"
        val items = when (appsFilter) {
            "All" -> vis
            "Favorites" -> fav
            "Recent" -> hist
            "Hidden" -> hiddenApps
            else -> vis.filter { it.group == appsFilter }
        }
        appsPage.setChips(labels, appsFilter, { f -> appsFilter = f; bindApps() }, { refreshApps() })
        val title = if (appsFilter == "All") "All Apps" else appsFilter
        val empty = when (appsFilter) {
            "Favorites" -> "No favorites yet. Press MENU or hold OK on an app to add one."
            "Recent" -> "Apps you open will appear here."
            else -> "No apps here."
        }
        appsPage.set(items, title, "${items.size} apps. Press MENU on an app for options.", empty)
    }

    private fun isNowPlaying(a: AppEntry): Boolean = nowPlaying?.pkg == a.pkg

    private fun setHero(a: AppEntry?, animate: Boolean) {
        heroApp = a
        val np = if (a != null && isNowPlaying(a)) nowPlaying else null
        val render = {
            if (a == null) {
                heroEyebrow.text = "Welcome"
                heroTitle.text = "Glass Launcher"
                heroDesc.text = "Apps you install will appear here. Open Settings to choose a wallpaper and arrange the home screen."
                heroPlay.text = "Open Settings"
                heroInfo.visibility = View.GONE
                heroArt.visibility = View.INVISIBLE
            } else if (np != null) {
                heroEyebrow.text = if (np.playing) "Now playing" else "Paused"
                heroTitle.text = np.title ?: a.label
                heroDesc.text = listOfNotNull(np.artist, np.album, a.label).joinToString("  \u2022  ")
                heroPlay.text = "Now Playing"
                heroInfo.visibility = View.VISIBLE
                heroArt.visibility = View.VISIBLE
                heroArt.bind(a)
            } else {
                heroEyebrow.text = if (repo.history().firstOrNull()?.pkg == a.pkg) "Continue" else a.categoryLabel
                heroTitle.text = a.label
                heroDesc.text = repo.blurb(a)
                heroPlay.text = if (a.isVideo) "\u25B6  Watch Now" else "Open"
                heroInfo.visibility = View.VISIBLE
                heroArt.visibility = View.VISIBLE
                heroArt.bind(a)
            }
            updateDots()
        }
        if (a != null) {
            IconLoader.get(a, false) {
                if (heroApp?.pkg == a.pkg) scrim.setAccent(IconLoader.accentOf(a.pkg), prefs.animLevel > 0)
            }
        }
        if (animate && prefs.animLevel > 0) {
            heroGroup.animate().alpha(0f).setDuration(110).withEndAction {
                render()
                heroGroup.animate().alpha(1f).setDuration(200).start()
            }.start()
        } else {
            heroGroup.animate().cancel()
            render()
            heroGroup.alpha = 1f
        }
    }

    private fun updateDots() {
        heroDots.removeAllViews()
        if (heroItems.size < 2) { heroDots.visibility = View.GONE; return }
        heroDots.visibility = View.VISIBLE
        val cur = heroItems.indexOfFirst { it.pkg == heroApp?.pkg }
        for (i in heroItems.indices) {
            val d = View(this)
            d.background = Glass.pill(if (i == cur) Glass.WHITE else Glass.DIM, dp(4))
            heroDots.addView(d, LinearLayout.LayoutParams(if (i == cur) dp(22) else dp(8), dp(8)).apply { marginEnd = dp(6) })
        }
    }

    private fun advanceHero(d: Int) {
        if (heroItems.isEmpty()) return
        val i = heroItems.indexOfFirst { it.pkg == heroApp?.pkg }
        val n = Math.floorMod(i + d, heroItems.size)
        setHero(heroItems[n], true)
    }

    // ---------------------------------------------------------------- tabs, focus, actions

    private fun showTab(t: Int) {
        tab = t
        pages.forEachIndexed { i, v -> v.visibility = if (i == t) View.VISIBLE else View.GONE }
        nav.select(t)
        val up = nav.tabView(t).id
        heroPlay.nextFocusUpId = up
        heroInfo.nextFocusUpId = up
        if (prefs.animLevel > 0) {
            val p = pages[t]
            p.alpha = 0f
            p.animate().alpha(1f).setDuration(160).start()
        }
        bgA.translationY = 0f
        bgB.translationY = 0f
        if (t == T_HOME) homePage.scrollTo(0, 0)
    }

    private fun focusContent() {
        if (!container.requestFocus(View.FOCUS_DOWN)) nav.tabView(tab).requestFocus()
    }

    private fun ensureFocus() {
        window.decorView.post {
            if (currentFocus == null) {
                if (!container.requestFocus(View.FOCUS_DOWN)) nav.tabView(tab).requestFocus()
            }
        }
    }

    private fun launch(a: AppEntry) {
        if (!repo.launch(a)) Toast.makeText(this, "Can't open " + a.label, Toast.LENGTH_SHORT).show()
    }

    private fun openControlCenter() { ControlCenter(this, prefs, this).show() }

    override fun openSettings() { startActivity(Intent(this, SettingsActivity::class.java)) }

    override fun openSearch() { startActivity(Intent(this, SearchActivity::class.java)) }

    override fun openNowPlaying() { startActivity(Intent(this, NowPlayingActivity::class.java)) }

    override fun startScreensaver() { startActivity(Intent(this, ScreensaverActivity::class.java)) }

    override fun switchProfile() { showProfileSwitcher(this) { recreate() } }

    override fun appCount(): Int = repo.all.size

    override fun onMediaChanged() {
        if (resumed) bindAll()
    }

    override fun onOpen(a: AppEntry) = launch(a)

    override fun onMenu(a: AppEntry) {
        val cont = prefs.continueItems().any { it.pkg == a.pkg }
        showAppMenu(this, repo, a, { bindAll(); ensureFocus() }, { launch(a) }) { dlg ->
            if (cont) dlg.addAction("Remove from Continue Watching") { prefs.removeContinue(a.pkg); bindAll(); ensureFocus() }
        }
    }

    override fun onFocused(a: AppEntry, source: AppAdapter) {
        if (source !== dockAdapter) return
        pendingHero?.let { handler.removeCallbacks(it) }
        val r = Runnable { if (heroApp?.pkg != a.pkg) setHero(a, true) }
        pendingHero = r
        handler.postDelayed(r, 160)
    }

    // ---------------------------------------------------------------- appearance / wallpaper / power

    private fun applyAppearance() {
        scrim.dim = when (prefs.theme) { 1 -> 0.45f; 2 -> 0.25f; else -> 0.12f }
    }

    private fun applySystemFlags() {
        if (prefs.keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window.attributes
        if (lp.preferredDisplayModeId != prefs.displayModeId) {
            lp.preferredDisplayModeId = prefs.displayModeId
            window.attributes = lp
        }
    }

    private fun applyWallpaper(animated: Boolean) {
        val id = wallpapers.resolve(prefs.wallpaperId, dynamicTick)
        if (id == shownWallpaper) return
        val dm = resources.displayMetrics
        val w = Math.min(1280, dm.widthPixels)
        val h = w * 9 / 16
        val bmp = wallpapers.load(id, w, h)
        val first = shownWallpaper == null
        shownWallpaper = id
        bgB.animate().cancel()
        if (animated && !first && prefs.autoTransitions && prefs.animLevel > 0) {
            bgB.setImageBitmap(bmp)
            bgB.alpha = 0f
            bgB.animate().alpha(1f).setDuration(700).withEndAction {
                bgA.setImageBitmap(bmp)
                bgB.alpha = 0f
            }.start()
        } else {
            bgA.setImageBitmap(bmp)
            bgB.alpha = 0f
        }
    }

    private fun rescheduleIdle() {
        handler.removeCallbacks(idleRunnable)
        val m = global.ssMinutes
        if (resumed && global.ssEnabled && m > 0) handler.postDelayed(idleRunnable, m * 60000L)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        rescheduleIdle()
    }

    // ---------------------------------------------------------------- lifecycle & keys

    override fun onStart() {
        super.onStart()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(pkgReceiver, f)
        MediaMonitor.start(this)
        MediaMonitor.addListener(this)
    }

    override fun onStop() {
        try { unregisterReceiver(pkgReceiver) } catch (e: Exception) { }
        MediaMonitor.removeListener(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (GlobalPrefs(this).currentProfile != loadedProfile || prefs.theme != loadedTheme || prefs.uiScale != loadedScale) {
            recreate()
            return
        }
        resumed = true
        applyAppearance()
        applySystemFlags()
        applyWallpaper(false)
        bindAll()
        handler.removeCallbacks(dynamicRunnable)
        handler.postDelayed(dynamicRunnable, 45000)
        handler.removeCallbacks(carouselRunnable)
        handler.postDelayed(carouselRunnable, 8000)
        rescheduleIdle()
        ensureFocus()
    }

    override fun onPause() {
        resumed = false
        handler.removeCallbacks(dynamicRunnable)
        handler.removeCallbacks(carouselRunnable)
        handler.removeCallbacks(idleRunnable)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // HOME pressed while we are already the foreground launcher.
        if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME) && prefs.resetOnHome) {
            showTab(prefs.startTab)
            homePage.scrollTo(0, 0)
            heroApp = null
            bindAll()
            window.decorView.post { container.requestFocus(View.FOCUS_DOWN) }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MENU -> { openControlCenter(); return true }
            KeyEvent.KEYCODE_SEARCH -> { openSearch(); return true }
            KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_VOICE_ASSIST -> {
                startActivity(Intent(this, SearchActivity::class.java).putExtra(SearchActivity.EXTRA_VOICE, true))
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Back is handled manually: a launcher never finishes")
    override fun onBackPressed() {
        when {
            tab != T_HOME -> { showTab(T_HOME); focusContent() }
            homePage.scrollY > 0 -> { homePage.smoothScrollTo(0, 0); heroPlay.requestFocus() }
            else -> { /* already home: stay */ }
        }
    }
}
