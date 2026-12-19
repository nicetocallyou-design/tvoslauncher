package tv.glass.launcher.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import tv.glass.launcher.media.MediaMonitor
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp
import tv.glass.launcher.wallpaper.WallpaperStore

/** Shows the real active media session: artwork, title, progress and transport controls. */
class NowPlayingActivity : Activity(), MediaMonitor.Listener {
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var art: ImageView
    private lateinit var appLabel: TextView
    private lateinit var titleV: TextView
    private lateinit var artistV: TextView
    private lateinit var strip: StripView
    private lateinit var elapsed: TextView
    private lateinit var total: TextView
    private lateinit var bPrev: TextView
    private lateinit var bPlay: TextView
    private lateinit var bNext: TextView
    private lateinit var bOpen: TextView
    private lateinit var bAccess: TextView
    private lateinit var playingBox: LinearLayout
    private lateinit var emptyBox: LinearLayout
    private lateinit var emptyText: TextView
    private var lastArt: Bitmap? = null

    private val tick = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 1000) }
    }

    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(UiScale.wrap(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        Theme.apply(prefs)
        MediaMonitor.start(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(if (Theme.light) 0xFFF4F5F7.toInt() else 0xFF000000.toInt())
        val bg = ImageView(this)
        bg.scaleType = ImageView.ScaleType.CENTER_CROP
        val store = WallpaperStore(this, prefs.profileId)
        bg.setImageBitmap(store.load(store.resolve(prefs.wallpaperId, 0), 960, 540))
        root.addView(bg, FrameLayout.LayoutParams(-1, -1))
        val scrim = ScrimView(this)
        scrim.dim = 0.35f
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(80), dp(60), dp(80), dp(60))

        val artBox = FrameLayout(this)
        artBox.background = Glass.card(this, 24, 0xFF3A3F4A.toInt())
        artBox.outlineProvider = ViewOutlineProvider.BACKGROUND
        artBox.clipToOutline = true
        artBox.elevation = dp(12).toFloat()
        art = ImageView(this)
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        artBox.addView(art, FrameLayout.LayoutParams(-1, -1))
        row.addView(artBox, LinearLayout.LayoutParams(dp(340), dp(340)))

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(56), 0, 0, 0)

        playingBox = LinearLayout(this)
        playingBox.orientation = LinearLayout.VERTICAL
        appLabel = Glass.text(this, "", 17f, Glass.DIM, "sans-serif-medium")
        titleV = Glass.text(this, "", 40f, Glass.WHITE, "sans-serif-medium").apply { maxLines = 2 }
        artistV = Glass.text(this, "", 22f, Glass.DIM).apply { maxLines = 1 }
        playingBox.addView(appLabel)
        playingBox.addView(titleV, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        playingBox.addView(artistV, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        strip = StripView(this)
        playingBox.addView(strip, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(34) })
        val times = LinearLayout(this)
        elapsed = Glass.text(this, "0:00", 15f, Glass.DIM)
        total = Glass.text(this, "", 15f, Glass.DIM)
        times.addView(elapsed, LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(total)
        playingBox.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val btns = LinearLayout(this)
        btns.clipChildren = false
        bPrev = makePill(this, prefs, "Previous")
        bPlay = makePill(this, prefs, "Pause")
        bNext = makePill(this, prefs, "Next")
        bOpen = makePill(this, prefs, "Open app")
        listOf(bPrev, bPlay, bNext, bOpen).forEach {
            btns.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(14) })
        }
        playingBox.addView(btns, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(30) })
        col.addView(playingBox)

        emptyBox = LinearLayout(this)
        emptyBox.orientation = LinearLayout.VERTICAL
        emptyBox.addView(Glass.text(this, "Now Playing", 40f, Glass.WHITE, "sans-serif-medium"))
        emptyText = Glass.text(this, "", 20f, Glass.DIM).apply { setLineSpacing(0f, 1.2f) }
        emptyBox.addView(emptyText, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        bAccess = makePill(this, prefs, "Allow media access")
        emptyBox.addView(bAccess, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(26) })
        col.addView(emptyBox)

        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        bPlay.setOnClickListener { MediaMonitor.current()?.let { MediaMonitor.playPause(it) } }
        bPrev.setOnClickListener { MediaMonitor.current()?.let { MediaMonitor.previous(it) } }
        bNext.setOnClickListener { MediaMonitor.current()?.let { MediaMonitor.next(it) } }
        bOpen.setOnClickListener {
            val s = MediaMonitor.current()
            if (s == null || !MediaMonitor.openApp(this, s)) Toast.makeText(this, "Can't open that app", Toast.LENGTH_SHORT).show()
        }
        bAccess.setOnClickListener { requestMediaAccess(this) }
    }

    override fun onStart() {
        super.onStart()
        MediaMonitor.start(this)
        MediaMonitor.addListener(this)
        handler.post(tick)
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        MediaMonitor.removeListener(this)
        super.onStop()
    }

    override fun onMediaChanged() { render() }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%d:%02d", m, sec)
    }

    private fun render() {
        val s = MediaMonitor.current()
        if (s == null) {
            playingBox.visibility = View.GONE
            emptyBox.visibility = View.VISIBLE
            val access = MediaMonitor.hasAccess(this)
            emptyText.text = if (access) "Nothing is playing. Start something in a media app and it will show up here."
            else "To show what is playing, Android needs you to allow media access for this launcher once. It reads media playback only, never notifications."
            bAccess.visibility = if (access) View.GONE else View.VISIBLE
            art.setImageDrawable(null)
            lastArt = null
            if (currentFocus == null && !access) bAccess.requestFocus()
            return
        }
        emptyBox.visibility = View.GONE
        playingBox.visibility = View.VISIBLE
        appLabel.text = s.appLabel
        titleV.text = s.title ?: s.appLabel
        artistV.text = listOfNotNull(s.artist, s.album).joinToString("  \u2022  ")
        artistV.visibility = if (artistV.text.isEmpty()) View.GONE else View.VISIBLE
        if (s.art !== lastArt) { art.setImageBitmap(s.art); lastArt = s.art }
        val known = s.duration > 0
        strip.visibility = if (known) View.VISIBLE else View.INVISIBLE
        if (known) strip.fraction = s.position.toFloat() / s.duration
        elapsed.text = fmt(s.position)
        total.text = if (known) fmt(s.duration) else ""
        bPlay.text = if (s.playing) "Pause" else "Play"
        bPlay.visibility = if (s.canPlayPause) View.VISIBLE else View.GONE
        bPrev.visibility = if (s.canPrev) View.VISIBLE else View.GONE
        bNext.visibility = if (s.canNext) View.VISIBLE else View.GONE
        if (currentFocus == null || currentFocus?.visibility != View.VISIBLE) {
            (if (s.canPlayPause) bPlay else bOpen).requestFocus()
        }
    }
}
