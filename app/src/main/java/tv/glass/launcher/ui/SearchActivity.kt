package tv.glass.launcher.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import tv.glass.launcher.adapters.AppAdapter
import tv.glass.launcher.apps.AppRepository
import tv.glass.launcher.apps.IconLoader
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.search.LocalMedia
import tv.glass.launcher.search.TmdbClient
import tv.glass.launcher.settings.GlobalPrefs
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.Fmt
import tv.glass.launcher.utils.dp
import tv.glass.launcher.wallpaper.WallpaperStore
import java.util.concurrent.Executors

/** Search installed apps and categories, local media files and (with a user key) movie and TV metadata. */
class SearchActivity : Activity(), AppAdapter.Callbacks {
    companion object {
        const val REQ_VOICE = 51
        const val REQ_PERM = 52
        const val EXTRA_VOICE = "voice"
    }

    private lateinit var prefs: Prefs
    private lateinit var repo: AppRepository
    private lateinit var global: GlobalPrefs
    private val query = StringBuilder()
    private lateinit var queryView: TextView
    private lateinit var apps: RowView
    private lateinit var catBox: LinearLayout
    private lateinit var catTitle: TextView
    private lateinit var localBox: LinearLayout
    private lateinit var tmdbBox: LinearLayout
    private lateinit var results: ScrollView
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var gen = 0
    private val deepRunnable = Runnable { deepSearch() }

    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(UiScale.wrap(newBase)) }

    private fun voiceAvailable(): Boolean =
        packageManager.resolveActivity(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0) != null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Theme.apply(prefs)
        IconLoader.init(this)
        repo = AppRepository(this, prefs)
        global = GlobalPrefs(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(if (Theme.light) 0xFFF4F5F7.toInt() else 0xFF000000.toInt())
        val bg = ImageView(this)
        bg.scaleType = ImageView.ScaleType.CENTER_CROP
        val store = WallpaperStore(this, prefs.profileId)
        bg.setImageBitmap(store.load(store.resolve(prefs.wallpaperId, 0), 960, 540))
        root.addView(bg, FrameLayout.LayoutParams(-1, -1))
        val scrim = ScrimView(this)
        scrim.dim = 0.4f
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val row = LinearLayout(this)
        row.setPadding(dp(64), dp(48), dp(56), dp(40))
        row.clipChildren = false

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(Glass.text(this, "Search", 36f, Glass.WHITE, "sans-serif-medium"))
        queryView = Glass.text(this, "", 28f, Glass.WHITE)
        queryView.setPadding(dp(20), dp(14), dp(20), dp(14))
        queryView.background = Glass.pill(Glass.HILITE, dp(18))
        queryView.maxLines = 1
        left.addView(queryView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16); bottomMargin = dp(18) })
        val kb = TvKeyboard(this, prefs, "Results", voiceAvailable())
        kb.onChar = { query.append(it); update() }
        kb.onBackspace = { if (query.isNotEmpty()) { query.deleteCharAt(query.length - 1); update() } }
        kb.onClear = { query.setLength(0); update() }
        kb.onSubmit = { results.requestFocus(View.FOCUS_DOWN) }
        kb.onVoice = { startVoice() }
        left.addView(kb)
        row.addView(left, LinearLayout.LayoutParams(dp(640), -2))

        results = ScrollView(this)
        results.isVerticalScrollBarEnabled = false
        results.clipChildren = false
        results.clipToPadding = false
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.clipChildren = false
        apps = RowView(this, prefs, "Apps", this, 124, 124, false, 24)
        content.addView(apps, LinearLayout.LayoutParams(-1, -2))
        catTitle = Glass.text(this, "Categories", 24f, Glass.WHITE, "sans-serif-medium")
        catTitle.setPadding(dp(24), dp(8), 0, dp(8))
        content.addView(catTitle)
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        hs.clipChildren = false
        catBox = LinearLayout(this)
        catBox.setPadding(dp(14), dp(6), dp(14), dp(10))
        catBox.clipChildren = false
        hs.addView(catBox)
        content.addView(hs, LinearLayout.LayoutParams(-1, -2))
        localBox = LinearLayout(this)
        localBox.orientation = LinearLayout.VERTICAL
        content.addView(localBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        tmdbBox = LinearLayout(this)
        tmdbBox.orientation = LinearLayout.VERTICAL
        content.addView(tmdbBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        results.addView(content, FrameLayout.LayoutParams(-1, -2))
        row.addView(results, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(20) })
        root.addView(row, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        repo.refresh { update() }
        update()
        if (intent.getBooleanExtra(EXTRA_VOICE, false) && voiceAvailable()) startVoice()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

    private fun update() {
        val q = query.toString().trim()
        queryView.text = if (query.isEmpty()) "Type or say what you want to find" else query.toString()
        queryView.setTextColor(if (query.isEmpty()) Glass.DIM else Glass.WHITE)
        apps.set(if (q.isEmpty()) emptyList() else repo.search(q),
            if (q.isEmpty()) null else "No installed app matches \"$q\".", true)
        catBox.removeAllViews()
        val ql = q.lowercase()
        val groups = repo.groups().filter { ql.isEmpty() || it.lowercase().contains(ql) }
        catTitle.visibility = if (groups.isEmpty()) View.GONE else View.VISIBLE
        groups.forEach { g ->
            val n = repo.visible().count { it.group == g }
            val p = makePill(this, prefs, "$g  ($n)", 17f)
            p.setOnClickListener { query.setLength(0); query.append(g); update() }
            catBox.addView(p, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(12) })
        }
        handler.removeCallbacks(deepRunnable)
        handler.postDelayed(deepRunnable, 350)
    }

    private fun header(t: String): TextView {
        val h = Glass.text(this, t, 24f, Glass.WHITE, "sans-serif-medium")
        h.setPadding(dp(24), dp(8), 0, dp(8))
        return h
    }

    private fun note(t: String): TextView {
        val n = Glass.text(this, t, 16f, Glass.DIM)
        n.setPadding(dp(24), dp(4), dp(12), dp(10))
        return n
    }

    private fun deepSearch() {
        val q = query.toString().trim()
        val my = ++gen
        if (q.length < 2) { localBox.removeAllViews(); tmdbBox.removeAllViews(); return }
        io.execute {
            val local = if (LocalMedia.hasPermission(this)) LocalMedia.search(this, q) else null
            val key = global.tmdbKey
            var tm: List<TmdbClient.Result>? = null
            var err: String? = null
            if (key.isNotEmpty()) {
                try { tm = TmdbClient.search(key, q) } catch (e: Exception) { err = "Couldn't reach the metadata provider. Check the key and the network." }
            }
            runOnUiThread { if (my == gen) showDeep(local, tm, err, key.isEmpty()) }
        }
    }

    private fun showDeep(local: List<LocalMedia.Item>?, tm: List<TmdbClient.Result>?, err: String?, noKey: Boolean) {
        localBox.removeAllViews()
        localBox.addView(header("On this device"))
        if (local == null) {
            localBox.addView(listRow(this, "Allow access to local media", "Search videos, music and photos stored on this box") {
                requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQ_PERM)
            })
        } else if (local.isEmpty()) {
            localBox.addView(note("No matching files."))
        } else {
            local.forEach { it0 ->
                localBox.addView(listRow(this, it0.title, it0.kind + "  \u2022  " + Fmt.size(it0.size)) {
                    if (!LocalMedia.open(this, it0)) Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show()
                })
            }
        }
        tmdbBox.removeAllViews()
        tmdbBox.addView(header("Movies and TV"))
        when {
            noKey -> tmdbBox.addView(note("Add a TMDB key in Settings, Search & Media, to see movie and show details here."))
            err != null -> tmdbBox.addView(note(err))
            tm == null || tm.isEmpty() -> tmdbBox.addView(note("No matches."))
            else -> tm.forEach { r ->
                val sub = r.type + (if (r.year.isNotEmpty()) "  \u2022  " + r.year else "") +
                    (if (r.rating > 0) "  \u2022  rated " + String.format("%.1f", r.rating) else "")
                tmdbBox.addView(listRow(this, r.title, sub) { showMetadata(r) })
            }
        }
    }

    private fun showMetadata(r: TmdbClient.Result) {
        val d = GlassDialog(this, r.title, r.type + (if (r.year.isNotEmpty()) "  \u2022  " + r.year else ""))
        d.addInfo(if (r.overview.isEmpty()) "No description available." else r.overview)
        d.addInfo("Metadata from TMDB. Availability in your apps is not known to the launcher.")
        d.addAction("Show video apps") { query.setLength(0); query.append("Video"); update() }
        d.addAction("Close") {}
        d.show()
    }

    private fun startVoice() {
        try {
            startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you want to find"), REQ_VOICE)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice search is not available on this device", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!t.isNullOrBlank()) { query.setLength(0); query.append(t.trim()); update() }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM) deepSearch()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            if (query.isNotEmpty()) { query.deleteCharAt(query.length - 1); update() }
            return true
        }
        val u = event.unicodeChar
        if (u >= 32 && !event.isCtrlPressed && query.length < 60) {
            query.append(u.toChar()); update(); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---- AppAdapter.Callbacks
    override fun onOpen(a: AppEntry) {
        if (!repo.launch(a)) Toast.makeText(this, "Can't open " + a.label, Toast.LENGTH_SHORT).show()
    }

    override fun onMenu(a: AppEntry) {
        showAppMenu(this, repo, a, { update() }, { onOpen(a) })
    }

    override fun onFocused(a: AppEntry, source: AppAdapter) { }
}
