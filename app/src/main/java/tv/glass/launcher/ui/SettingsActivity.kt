package tv.glass.launcher.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import tv.glass.launcher.apps.AppRepository
import tv.glass.launcher.apps.IconLoader
import tv.glass.launcher.media.MediaMonitor
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.screensaver.PhotoSources
import tv.glass.launcher.screensaver.ScreensaverActivity
import tv.glass.launcher.search.LocalMedia
import tv.glass.launcher.settings.GlobalPrefs
import tv.glass.launcher.settings.PhotoSource
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.sleep.SleepTimer
import tv.glass.launcher.utils.dp
import tv.glass.launcher.wallpaper.WallpaperStore

class SettingsActivity : Activity() {
    companion object {
        const val SEC_GENERAL = 0
        const val SEC_APPEARANCE = 1
        const val SEC_PROFILES = 2
        const val SEC_WALLPAPERS = 3
        const val SEC_SCREENSAVER = 4
        const val SEC_AUDIO_DISPLAY = 5
        const val SEC_APPS = 6
        const val SEC_BEHAVIOR = 7
        const val SEC_SEARCH_MEDIA = 8
        const val SEC_SYSTEM = 9
        const val SEC_ABOUT = 10
        private const val REQ_PICK = 42
        private const val REQ_TREE = 43
        private const val REQ_PERM = 44
    }

    private lateinit var prefs: Prefs
    private lateinit var global: GlobalPrefs
    private lateinit var repo: AppRepository
    private lateinit var wallpapers: WallpaperStore
    private lateinit var panel: FrameLayout
    private lateinit var menu: LinearLayout
    private var curCol: LinearLayout? = null
    private var current = -1
    private var pendingWallpaper = ""

    private val sections = listOf(
        "General", "Appearance", "Profiles", "Wallpapers", "Screensaver", "Audio & Display",
        "Application Management", "Launcher Behavior", "Search & Media", "System Information", "About"
    )

    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(UiScale.wrap(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        global = GlobalPrefs(this)
        Theme.apply(prefs)
        repo = AppRepository(this, prefs)
        wallpapers = WallpaperStore(this, prefs.profileId)
        IconLoader.init(this)
        pendingWallpaper = prefs.wallpaperId

        val root = FrameLayout(this)
        root.setBackgroundColor(if (Theme.light) 0xFFF4F5F7.toInt() else Color.BLACK)
        val bg = ImageView(this)
        bg.scaleType = ImageView.ScaleType.CENTER_CROP
        bg.setImageBitmap(wallpapers.load(wallpapers.resolve(prefs.wallpaperId, 0), 960, 540))
        root.addView(bg, FrameLayout.LayoutParams(-1, -1))
        val dim = View(this)
        dim.setBackgroundColor(if (Theme.light) 0xDDF4F5F7.toInt() else 0xCC000000.toInt())
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
        root.addView(Glass.text(this, "Settings", 38f, Glass.WHITE, "sans-serif-medium"),
            FrameLayout.LayoutParams(-2, -2).apply { setMargins(dp(72), dp(44), 0, 0) })

        menu = LinearLayout(this)
        menu.orientation = LinearLayout.VERTICAL
        menu.setPadding(dp(14), dp(14), dp(14), dp(14))
        sections.forEachIndexed { i, s ->
            val t = Glass.text(this, s, 19f, Glass.WHITE, "sans-serif-medium")
            t.setPadding(dp(20), dp(12), dp(20), dp(12))
            t.isFocusable = true
            t.isClickable = true
            t.setOnFocusChangeListener { v, has ->
                v.background = if (has) Glass.pill(Glass.WHITE, dp(16)) else null
                (v as TextView).setTextColor(if (has) Glass.DARK else Glass.WHITE)
                if (has) show(i, -1)
            }
            t.setOnClickListener { curCol?.requestFocus(View.FOCUS_DOWN) }
            menu.addView(t, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) })
        }
        val menuScroll = ScrollView(this)
        menuScroll.isVerticalScrollBarEnabled = false
        menuScroll.background = Glass.panel(this, 28, 0x99121316.toInt())
        menuScroll.addView(menu)
        root.addView(menuScroll, FrameLayout.LayoutParams(dp(330), -1).apply { setMargins(dp(72), dp(120), 0, dp(48)) })

        panel = FrameLayout(this)
        panel.background = Glass.panel(this, 28, 0x99121316.toInt())
        root.addView(panel, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(430), dp(120), dp(72), dp(48)) })

        setContentView(root)
        repo.refresh { if (current == SEC_APPS) show(SEC_APPS, -1) }
        menu.getChildAt(intent.getIntExtra("section", 0).coerceIn(0, sections.size - 1)).requestFocus()
    }

    /** Rebuilds the screen (needed after theme, scale or profile changes), staying on this section. */
    internal fun recreateKeep() {
        intent.putExtra("section", current)
        recreate()
    }

    // ------------------------------------------------------------------ framework

    private fun show(i: Int, focusChild: Int) {
        current = i
        panel.removeAllViews()
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(28), dp(24), dp(28), dp(28))
        sv.addView(col, FrameLayout.LayoutParams(-1, -2))
        panel.addView(sv, FrameLayout.LayoutParams(-1, -1))
        curCol = col
        heading(col, sections[i])
        when (i) {
            SEC_GENERAL -> buildGeneral(col)
            SEC_APPEARANCE -> buildAppearance(col)
            SEC_PROFILES -> buildProfiles(col)
            SEC_WALLPAPERS -> buildWallpapers(col)
            SEC_SCREENSAVER -> buildScreensaver(col)
            SEC_AUDIO_DISPLAY -> buildAudioDisplay(col)
            SEC_APPS -> buildApps(col)
            SEC_BEHAVIOR -> buildBehavior(col)
            SEC_SEARCH_MEDIA -> buildSearchMedia(col)
            SEC_SYSTEM -> buildSystem(col)
            else -> buildAbout(col)
        }
        if (focusChild >= 0) col.post { col.getChildAt(focusChild)?.requestFocus() }
    }

    private fun heading(col: LinearLayout, s: String) {
        val t = Glass.text(this, s, 28f, Glass.WHITE, "sans-serif-medium")
        t.setPadding(dp(4), 0, 0, dp(18))
        col.addView(t)
    }

    private fun body(col: LinearLayout, s: String, sp: Float = 17f) {
        val t = Glass.text(this, s, sp, Glass.DIM)
        t.setLineSpacing(0f, 1.2f)
        t.setPadding(dp(6), dp(4), dp(6), dp(8))
        col.addView(t)
    }

    private fun rowBackground(): StateListDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), Glass.pill(Glass.HILITE, dp(16)))
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    private fun row(
        col: LinearLayout, title: String, sub: String?, value: (() -> String)?, onClick: (() -> Unit)?
    ): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(dp(22), dp(14), dp(22), dp(14))
        r.isFocusable = true
        r.isClickable = true
        r.background = rowBackground()
        val tc = LinearLayout(this)
        tc.orientation = LinearLayout.VERTICAL
        tc.addView(Glass.text(this, title, 20f, Glass.WHITE, "sans-serif-medium"))
        if (sub != null) {
            val s = Glass.text(this, sub, 14f, Glass.DIM)
            s.setPadding(0, dp(3), 0, 0)
            tc.addView(s)
        }
        r.addView(tc, LinearLayout.LayoutParams(0, -2, 1f))
        var vt: TextView? = null
        if (value != null) {
            vt = Glass.text(this, value(), 18f, Glass.DIM)
            r.addView(vt)
        }
        r.setOnClickListener {
            onClick?.invoke()
            vt?.text = value?.invoke()
        }
        col.addView(r, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        return r
    }

    private fun onOff(b: Boolean) = if (b) "On" else "Off"

    private fun toggle(col: LinearLayout, title: String, sub: String?, get: () -> Boolean, set: (Boolean) -> Unit) =
        row(col, title, sub, { onOff(get()) }, { set(!get()) })

    private fun <T> cycle(col: LinearLayout, title: String, sub: String?, options: List<T>, label: (T) -> String, get: () -> T, set: (T) -> Unit) =
        row(col, title, sub, { label(get()) }, {
            val i = options.indexOf(get())
            set(options[(i + 1) % options.size])
        })

    // ------------------------------------------------------------------ general / appearance

    private fun buildGeneral(col: LinearLayout) {
        toggle(col, "Automatic background transitions", "Cross-fade wallpapers and cycle the Dynamic wallpaper",
            { prefs.autoTransitions }, { prefs.autoTransitions = it })
        toggle(col, "Featured carousel", "Rotate the featured app every few seconds. Left and right on the buttons also change it",
            { prefs.carousel }, { prefs.carousel = it })
        val names = mapOf(0 to "Home", 3 to "Apps", 4 to "Games")
        cycle(col, "Default home screen", "Which tab opens first", listOf(0, 3, 4), { names[it] ?: "Home" },
            { prefs.startTab }, { prefs.startTab = it })
        toggle(col, "Return to start tab on Home press", "Pressing HOME while the launcher is open resets the view",
            { prefs.resetOnHome }, { prefs.resetOnHome = it })
    }

    private fun buildAppearance(col: LinearLayout) {
        val themes = listOf("Dark", "Pure Black", "Light")
        row(col, "Theme", "Applies to this profile", { themes[prefs.theme.coerceIn(0, 2)] }, {
            prefs.theme = (prefs.theme + 1) % 3
            recreateKeep()
        })
        row(col, "Interface size", "Makes everything smaller or larger. Use a smaller size on 720p screens",
            { prefs.uiScale.toString() + "%" }, {
                val l = listOf(85, 100, 115, 130)
                prefs.uiScale = l[(l.indexOf(prefs.uiScale) + 1) % l.size]
                recreateKeep()
            })
        cycle(col, "Animation intensity", "Lower it on slow boxes for the smoothest navigation",
            listOf(0, 1, 2), { listOf("Off", "Subtle", "Full")[it] }, { prefs.animLevel.coerceIn(0, 2) }, { prefs.animLevel = it })
    }

    // ------------------------------------------------------------------ profiles

    private fun buildProfiles(col: LinearLayout) {
        body(col, "Each profile keeps its own favorites, hidden apps, wallpaper, recently used apps and interface settings.")
        global.profiles().forEach { p ->
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(22), dp(10), dp(22), dp(10))
            r.isFocusable = true
            r.isClickable = true
            r.background = rowBackground()
            r.addView(Avatar.make(this, p, 44))
            val name = Glass.text(this, p.name, 20f, Glass.WHITE, "sans-serif-medium")
            name.setPadding(dp(16), 0, 0, 0)
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(Glass.text(this, if (p.id == global.currentProfile) "Active" else "", 16f, Glass.DIM))
            val idx = col.childCount
            r.setOnClickListener { profileMenu(p.id, idx) }
            col.addView(r, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
        }
        row(col, "Add profile", "Create a new profile with its own home screen", null) {
            TextInputDialog(this, prefs, "Profile name", "", 20) { n ->
                if (n.isNotBlank()) {
                    val count = global.profiles().size
                    global.addProfile(n, count % Avatar.colors.size)
                    show(SEC_PROFILES, -1)
                }
            }.show()
        }
    }

    private fun profileMenu(id: String, focusIdx: Int) {
        val p = global.profile(id)
        val d = GlassDialog(this, p.name, if (id == global.currentProfile) "Active profile" else null)
        if (id != global.currentProfile) d.addAction("Switch to this profile") {
            global.currentProfile = id
            recreateKeep()
        }
        d.addAction("Rename") {
            TextInputDialog(this, prefs, "Profile name", p.name, 20) { n ->
                if (n.isNotBlank()) { global.update(id, n, null); show(SEC_PROFILES, focusIdx) }
            }.show()
        }
        d.addAction("Change avatar color") {
            val cd = GlassDialog(this, "Avatar color", null)
            Avatar.names.forEachIndexed { i, nm -> cd.addAction(nm) { global.update(id, null, i); show(SEC_PROFILES, focusIdx) } }
            cd.show()
        }
        if (global.profiles().size > 1) d.addAction("Delete profile") {
            GlassDialog(this, "Delete " + p.name + "?", "Its favorites, hidden apps, history and wallpaper are removed.")
                .addAction("Delete") {
                    val wasActive = id == global.currentProfile
                    global.delete(id)
                    if (wasActive) recreateKeep() else show(SEC_PROFILES, -1)
                }
                .addAction("Cancel") {}
                .show()
        }
        d.show()
    }

    // ------------------------------------------------------------------ audio & display

    private fun buildAudioDisplay(col: LinearLayout) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun volText(): String {
            if (am.isVolumeFixed) return "Fixed by device"
            val max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            return if (am.isStreamMute(AudioManager.STREAM_MUSIC)) "Muted" else (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max).toString() + "%"
        }
        val vol = row(col, "Volume", "Left and right change it. OK mutes", { volText() }, {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0) } catch (e: Exception) { }
        })
        vol.setOnKeyListener { v, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN || (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT)) false
            else {
                if (am.isVolumeFixed) {
                    Toast.makeText(this, "Volume is fixed on this output. Use the TV's own volume.", Toast.LENGTH_SHORT).show()
                } else {
                    val d = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    try { am.setStreamVolume(AudioManager.STREAM_MUSIC, (am.getStreamVolume(AudioManager.STREAM_MUSIC) + d).coerceIn(0, max), 0) } catch (e: Exception) { }
                    ((v as LinearLayout).getChildAt(1) as TextView).text = volText()
                }
                true
            }
        }
        row(col, "Audio output", "Open Android's sound settings (HDMI, Bluetooth, surround)", null) {
            openSystem(this, "sound settings", Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS)
        }

        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay
        val modes = try { display.supportedModes.toList() } catch (e: Exception) { emptyList() }
        fun modeLabel(id: Int): String {
            if (id == 0) return "System default"
            val m = modes.firstOrNull { it.modeId == id } ?: return "System default"
            return m.physicalWidth.toString() + " x " + m.physicalHeight + "  " + m.refreshRate.toInt() + " Hz"
        }
        val cur = try { display.mode } catch (e: Exception) { null }
        row(col, "Current display", "Reported by Android", { if (cur != null) cur.physicalWidth.toString() + " x " + cur.physicalHeight + "  " + cur.refreshRate.toInt() + " Hz" else "Unknown" }, null)
        if (modes.size > 1) {
            cycle(col, "Launcher display mode", "Asks the system for this mode while the launcher is on screen. Other apps keep the system mode",
                listOf(0) + modes.map { it.modeId }, { modeLabel(it) }, { prefs.displayModeId }, { prefs.displayModeId = it })
        }
        row(col, "System display settings", "Resolution, HDMI and picture settings", null) {
            openSystem(this, "display settings", Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS)
        }

        fun timeoutLabel(): String {
            val ms = try { Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT) } catch (e: Exception) { -1 }
            return if (ms < 0) "Unknown" else if (ms >= 3600000) "Never or very long" else if (ms < 60000) (ms / 1000).toString() + " sec" else (ms / 60000).toString() + " min"
        }
        row(col, "Screen timeout", if (Settings.System.canWrite(this)) "Time before the screen turns off" else "Needs permission to change system settings",
            { timeoutLabel() }, {
                if (Settings.System.canWrite(this)) {
                    val opts = listOf(30000, 60000, 120000, 300000, 600000, 1800000)
                    val c = try { Settings.System.getInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT) } catch (e: Exception) { 0 }
                    val next = opts.firstOrNull { it > c } ?: opts[0]
                    try { Settings.System.putInt(contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, next) } catch (e: Exception) {
                        Toast.makeText(this, "This device does not allow changing the screen timeout", Toast.LENGTH_LONG).show()
                    }
                } else {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + packageName)))
                    } catch (e: Exception) {
                        GlassDialog(this, "Allow system settings", "This box has no screen for this setting")
                            .addInfo("Run once from a computer connected with adb:")
                            .addInfo("adb shell appops set tv.glass.launcher WRITE_SETTINGS allow")
                            .addAction("Close") {}.show()
                    }
                }
            })
        toggle(col, "Keep screen awake in launcher", "Stops the screen from turning off while the launcher is open",
            { prefs.keepAwake }, { prefs.keepAwake = it })
        row(col, "Sleep timer", "Stops playback and blacks out the screen after a set time", { SleepTimer.describe(this) }, {
            showSleepTimerDialog(this) { show(SEC_AUDIO_DISPLAY, -1) }
        })
        row(col, "Display over other apps", "Lets the sleep timer black out the screen while another app is open",
            { onOff(Settings.canDrawOverlays(this)) }, { requestOverlayPermission(this) })
    }

    // ------------------------------------------------------------------ behavior (sections and order)

    private val sectionNames = mapOf(
        "continue" to "Continue Watching", "recent" to "Recently Used Apps", "yours" to "Your Apps",
        "recommended" to "Recommended", "movies" to "Movies", "shows" to "TV Shows"
    )

    private fun buildBehavior(col: LinearLayout) {
        toggle(col, "Featured hero", "Large featured area at the top of Home", { prefs.section("hero") }, { prefs.setSection("hero", it) })
        toggle(col, "Dock", "Your favorite apps below the hero", { prefs.section("dock") }, { prefs.setSection("dock", it) })
        body(col, "Rows on Home. Select a row to show, hide or move it.")
        val order = prefs.sectionOrder
        order.forEachIndexed { i, id ->
            val idx = col.childCount
            row(col, sectionNames[id] ?: id, "Position " + (i + 1), { if (prefs.section(id)) "Shown" else "Hidden" }, {
                val d = GlassDialog(this, sectionNames[id] ?: id, null)
                d.addAction(if (prefs.section(id)) "Hide" else "Show") { prefs.setSection(id, !prefs.section(id)); show(SEC_BEHAVIOR, idx) }
                if (i > 0) d.addAction("Move up") { move(id, -1); show(SEC_BEHAVIOR, idx - 1) }
                if (i < order.size - 1) d.addAction("Move down") { move(id, 1); show(SEC_BEHAVIOR, idx + 1) }
                d.show()
            })
        }
        row(col, "Default launcher", "Open Android's Home app settings", null) {
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } catch (e: Exception) {
                Toast.makeText(this, "Press HOME on your remote and choose Glass Launcher, then \"Always\".", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun move(id: String, d: Int) {
        val l = prefs.sectionOrder.toMutableList()
        val i = l.indexOf(id)
        val j = i + d
        if (i < 0 || j < 0 || j >= l.size) return
        l[i] = l[j].also { l[j] = l[i] }
        prefs.sectionOrder = l
    }

    // ------------------------------------------------------------------ search & media

    private fun buildSearchMedia(col: LinearLayout) {
        row(col, "Media access", "Lets the launcher read what is playing. It never reads notifications",
            { if (MediaMonitor.hasAccess(this)) "Allowed" else "Not allowed" }, { requestMediaAccess(this) })
        row(col, "Movie and TV metadata key", "Optional TMDB key for details in Search",
            { if (global.tmdbKey.isEmpty()) "Not set" else "Set" }, {
                val d = GlassDialog(this, "TMDB key", "Use your own v3 API key or v4 read token from themoviedb.org")
                d.addAction(if (global.tmdbKey.isEmpty()) "Enter key" else "Change key") {
                    TextInputDialog(this, prefs, "TMDB key", global.tmdbKey, 400) { k -> global.tmdbKey = k; show(SEC_SEARCH_MEDIA, 2) }.show()
                }
                if (global.tmdbKey.isNotEmpty()) d.addAction("Remove key") { global.tmdbKey = ""; show(SEC_SEARCH_MEDIA, 2) }
                d.show()
            })
        row(col, "Clear Continue Watching", "Removes saved playback positions for this profile", null) {
            prefs.clearContinue()
            Toast.makeText(this, "Continue Watching cleared", Toast.LENGTH_SHORT).show()
        }
        val media = repo.all.filter { it.media }
        body(col, if (media.isEmpty()) "No media apps detected yet."
        else "Media apps found on this box: " + media.take(10).joinToString(", ") { it.label } + if (media.size > 10) " and ${media.size - 10} more" else "")
    }

    private fun buildSystem(col: LinearLayout) {
        SysInfo.lines(this, repo.all.size).forEach { (k, v) -> row(col, k, null, { v }, null) }
    }

    private fun buildAbout(col: LinearLayout) {
        body(col, "Glass Launcher 2.0.0", 22f)
        body(col, "An independent Android TV home screen with a glass, cinematic look inspired by modern TV interfaces. " +
            "It is not affiliated with or endorsed by Apple. All artwork is generated by the app.")
        body(col, "It lists only apps installed on this device. Titles, posters and playback progress appear only when Android " +
            "or a provider you set up supplies real data. Nothing is invented.")
    }

    // ------------------------------------------------------------------ application management

    private fun buildApps(col: LinearLayout) {
        row(col, "Refresh app list", "Re-scan installed applications", null) { repo.refresh { show(SEC_APPS, 0) } }
        body(col, "Select an app to favorite, reorder, hide, inspect or uninstall it. Favorites are listed first, in Dock order.")
        val favs = repo.favorites().map { it.pkg }
        val order = ArrayList<AppEntry>()
        favs.forEach { p -> repo.entry(p)?.let { order.add(it) } }
        order.addAll(repo.all.filter { it.pkg !in favs })
        order.forEach { a ->
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(22), dp(10), dp(22), dp(10))
            r.isFocusable = true
            r.isClickable = true
            r.background = rowBackground()
            val icon = ImageView(this)
            IconLoader.bind(icon, a, false)
            r.addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)))
            val name = Glass.text(this, a.label, 19f, Glass.WHITE, "sans-serif-medium")
            name.setPadding(dp(16), 0, 0, 0)
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            val st = ArrayList<String>()
            if (repo.isFavorite(a.pkg)) st.add("\u2605 Favorite")
            if (repo.isHidden(a.pkg)) st.add("Hidden")
            r.addView(Glass.text(this, st.joinToString("  "), 16f, Glass.DIM))
            val rowIndex = col.childCount
            r.setOnClickListener {
                showAppMenu(this, repo, a, { show(SEC_APPS, Math.min(rowIndex, col.childCount - 1)) }, { repo.launch(a) })
            }
            col.addView(r, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
        }
    }

    // ------------------------------------------------------------------ wallpapers

    private fun buildWallpapers(col: LinearLayout) {
        val ids = ArrayList<String>()
        wallpapers.builtins.forEach { ids.add(it.id) }
        ids.add("dynamic")
        if (wallpapers.hasCustom()) ids.add("custom")

        val preview = ImageView(this)
        preview.scaleType = ImageView.ScaleType.CENTER_CROP
        preview.background = Glass.pill(0xFF15161A.toInt(), dp(20))
        preview.outlineProvider = ViewOutlineProvider.BACKGROUND
        preview.clipToOutline = true
        val caption = Glass.text(this, "", 17f, Glass.DIM)
        caption.setPadding(dp(4), dp(8), 0, dp(14))

        fun showPreview(id: String) {
            pendingWallpaper = id
            preview.setImageBitmap(wallpapers.load(wallpapers.resolve(id, 0), 640, 360))
            caption.text = "Preview: " + wallpapers.nameOf(id) + if (id == prefs.wallpaperId) "  (current)" else ""
        }

        col.addView(preview, LinearLayout.LayoutParams(dp(480), dp(270)))
        col.addView(caption)

        val strip = LinearLayout(this)
        strip.clipChildren = false
        ids.forEach { id ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER_HORIZONTAL
            item.isFocusable = true
            item.isClickable = true
            item.setPadding(dp(8), dp(8), dp(8), dp(8))
            val th = ImageView(this)
            th.scaleType = ImageView.ScaleType.CENTER_CROP
            th.background = Glass.pill(0xFF15161A.toInt(), dp(12))
            th.outlineProvider = ViewOutlineProvider.BACKGROUND
            th.clipToOutline = true
            th.foreground = Glass.ringSelector(this, 12)
            th.setImageBitmap(wallpapers.load(wallpapers.resolve(id, 0), 320, 180))
            item.addView(th, LinearLayout.LayoutParams(dp(160), dp(90)))
            val nm = Glass.text(this, wallpapers.nameOf(id), 14f, Glass.DIM)
            nm.setPadding(0, dp(6), 0, 0)
            item.addView(nm)
            item.setOnFocusChangeListener { _, has -> th.isActivated = has; if (has) showPreview(id) }
            item.setOnClickListener { showPreview(id) }
            strip.addView(item)
        }
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        hs.clipChildren = false
        hs.addView(strip)
        col.addView(hs, LinearLayout.LayoutParams(-1, -2))
        showPreview(pendingWallpaper.ifEmpty { prefs.wallpaperId })

        val applyRow = row(col, "Apply wallpaper", "Use the previewed wallpaper for this profile", null) {
            prefs.wallpaperId = pendingWallpaper
            Toast.makeText(this, wallpapers.nameOf(pendingWallpaper) + " applied", Toast.LENGTH_SHORT).show()
            showPreview(pendingWallpaper)
        }
        (applyRow.layoutParams as LinearLayout.LayoutParams).topMargin = dp(10)
        row(col, "Choose from storage\u2026", "Pick an image from USB or internal storage (cropped to 16:9)", null) { pickImage() }
    }

    private fun pickImage() {
        for (a in listOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT)) {
            try {
                startActivityForResult(Intent(a).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), REQ_PICK)
                return
            } catch (e: ActivityNotFoundException) { }
        }
        Toast.makeText(this, "This device has no file picker app. Install a file manager that can pick images.", Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------------ screensaver

    private fun buildScreensaver(col: LinearLayout) {
        toggle(col, "Start when idle", "Starts after no remote input while the launcher is open", { global.ssEnabled }, { global.ssEnabled = it })
        cycle(col, "Start after", null, listOf(1, 2, 5, 10, 15, 30), { "$it min" }, { global.ssMinutes }, { global.ssMinutes = it })
        cycle(col, "Seconds per photo", null, listOf(8, 12, 20, 30), { "$it s" }, { global.ssSeconds }, { global.ssSeconds = it })
        toggle(col, "Show clock", "Time and date that drift between corners to protect the screen", { global.ssClock }, { global.ssClock = it })
        toggle(col, "Original landscapes", "Artwork drawn by the launcher. Turn off to use only your photos", { global.ssBuiltin }, { global.ssBuiltin = it })
        row(col, "Preview now", "Any remote button closes it", null) { startActivity(Intent(this, ScreensaverActivity::class.java)) }
        body(col, "Photo collections")
        global.sources().forEachIndexed { i, s ->
            val idx = col.childCount
            row(col, s.name, if (s.kind == "tree") "Folder" else "Gallery folder", { if (s.enabled) "On" else "Off" }, {
                GlassDialog(this, s.name, null)
                    .addAction(if (s.enabled) "Turn off" else "Turn on") { saveSource(i, s.copy(enabled = !s.enabled)); show(SEC_SCREENSAVER, idx) }
                    .addAction("Remove collection") { val l = global.sources().toMutableList(); l.removeAt(i); global.saveSources(l); show(SEC_SCREENSAVER, -1) }
                    .show()
            })
        }
        row(col, "Add photo folder\u2026", "Choose a folder with the system picker (photos directly inside it)", null) {
            try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_TREE)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "No folder picker here. Try \"Add gallery folder\" instead.", Toast.LENGTH_LONG).show()
            }
        }
        row(col, "Add gallery folder\u2026", "Pick a picture folder from this device (needs storage permission)", null) {
            if (LocalMedia.hasPermission(this)) showBucketDialog()
            else requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQ_PERM)
        }
        row(col, "System screensaver", "Android settings. Pick Glass Screensaver there to use these photos system-wide", null) {
            openSystem(this, "screensaver", Settings.ACTION_DREAM_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    private fun saveSource(i: Int, s: PhotoSource) {
        val l = global.sources().toMutableList()
        if (i in l.indices) { l[i] = s; global.saveSources(l) }
    }

    private fun addSource(s: PhotoSource) {
        global.saveSources(global.sources().filter { !(it.kind == s.kind && it.key == s.key) } + s)
        show(SEC_SCREENSAVER, -1)
    }

    private fun showBucketDialog() {
        Thread {
            val b = PhotoSources.buckets(this)
            runOnUiThread {
                val d = GlassDialog(this, "Choose a gallery folder", null)
                if (b.isEmpty()) d.addInfo("No pictures were found on this device.")
                b.take(12).forEach { bk -> d.addAction(bk.name + "  (" + bk.count + ")") { addSource(PhotoSource("bucket", bk.id, bk.name, true)) } }
                d.addAction("Cancel") {}
                d.show()
            }
        }.start()
    }

    // ------------------------------------------------------------------ results

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        if (requestCode == REQ_PICK) {
            Toast.makeText(this, "Preparing wallpaper\u2026", Toast.LENGTH_SHORT).show()
            Thread {
                val ok = wallpapers.saveCustom(uri)
                runOnUiThread {
                    if (ok) {
                        pendingWallpaper = "custom"
                        show(SEC_WALLPAPERS, -1)
                        Toast.makeText(this, "Custom wallpaper ready. Choose Apply to use it.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this, "Could not read that image", Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        } else if (requestCode == REQ_TREE) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { }
            val raw = try { DocumentsContract.getTreeDocumentId(uri) } catch (e: Exception) { "Photos" }
            val name = raw.substringAfterLast('/').substringAfterLast(':').ifEmpty { "Photos" }
            addSource(PhotoSource("tree", uri.toString(), name, true))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM && grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            showBucketDialog()
        }
    }
}
