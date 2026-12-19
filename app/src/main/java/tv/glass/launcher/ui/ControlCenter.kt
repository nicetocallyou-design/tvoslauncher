package tv.glass.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import tv.glass.launcher.R
import tv.glass.launcher.media.MediaMonitor
import tv.glass.launcher.settings.GlobalPrefs
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.sleep.SleepTimer
import tv.glass.launcher.utils.dp

fun requestOverlayPermission(act: Activity) {
    try {
        act.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + act.packageName)))
    } catch (e: Exception) {
        GlassDialog(act, "Allow display over other apps", "This box has no screen for this setting")
            .addInfo("Run once from a computer connected with adb:")
            .addInfo("adb shell appops set tv.glass.launcher SYSTEM_ALERT_WINDOW allow")
            .addAction("Close") {}.show()
    }
}

fun showSleepTimerDialog(act: Activity, onChanged: () -> Unit) {
    val d = GlassDialog(act, "Sleep timer", SleepTimer.describe(act))
    listOf(15, 30, 45, 60, 90, 120).forEach { m ->
        d.addAction("$m minutes") {
            SleepTimer.schedule(act, m)
            Toast.makeText(act, "Sleep timer set for $m minutes", Toast.LENGTH_SHORT).show()
            onChanged()
        }
    }
    if (SleepTimer.remainingMs(act) > 0) d.addAction("Turn off timer") { SleepTimer.cancel(act); onChanged() }
    d.addInfo("When the timer ends, playback stops and the screen goes black.")
    if (!Settings.canDrawOverlays(act)) {
        d.addInfo("To black out the screen over other apps, allow display over other apps.")
        d.addAction("Allow display over other apps") { requestOverlayPermission(act) }
    }
    d.show()
}

/** Quick settings panel. Every tile either shows real system state or opens the real system screen. */
class ControlCenter(private val act: Activity, private val prefs: Prefs, private val host: Host) : Dialog(act, R.style.GlassDialog) {
    interface Host {
        fun openSettings()
        fun openSearch()
        fun openNowPlaying()
        fun startScreensaver()
        fun switchProfile()
        fun appCount(): Int
    }

    private val am = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val subs = ArrayList<Pair<TextView, () -> String>>()
    private lateinit var volStrip: StripView
    private lateinit var volText: TextView

    init {
        val g = GlobalPrefs(act)
        val root = LinearLayout(act)
        root.orientation = LinearLayout.VERTICAL
        root.background = Glass.panel(act, 32, 0xF0181A1E.toInt())
        root.setPadding(act.dp(28), act.dp(24), act.dp(28), act.dp(22))

        val head = LinearLayout(act)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(Avatar.make(act, g.current(), 46))
        val names = LinearLayout(act)
        names.orientation = LinearLayout.VERTICAL
        names.setPadding(act.dp(14), 0, 0, 0)
        names.addView(Glass.text(act, g.current().name, 24f, Glass.WHITE, "sans-serif-medium"))
        names.addView(Glass.text(act, "Control Center", 14f, Glass.DIM))
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = makePill(act, prefs, "Switch profile", 17f)
        sw.setOnClickListener { dismiss(); host.switchProfile() }
        head.addView(sw)
        root.addView(head)

        root.addView(volumeRow(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = act.dp(16); bottomMargin = act.dp(8) })

        root.addView(tiles(
            tile("Network", { networkStatus() }) { dismiss(); openSystem(act, "Wi-Fi", Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_SETTINGS) },
            tile("Bluetooth", { bluetoothStatus() }) { dismiss(); openSystem(act, "Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS) },
            tile("Display", { displayStatus() }) { dismiss(); openSystem(act, "display settings", Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS) },
            tile("Sound output", { "Audio settings" }) { dismiss(); openSystem(act, "sound settings", Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS) }
        ))
        root.addView(tiles(
            tile("Sleep timer", { SleepTimer.describe(act) }) { dismiss(); showSleepTimerDialog(act) { } },
            tile("Screensaver", { "Start now" }) { dismiss(); host.startScreensaver() },
            tile("System information", { "Device, memory, storage" }) { dismiss(); showSystemInfo() },
            tile("Launcher settings", { "Profiles, look, apps" }) { dismiss(); host.openSettings() }
        ))
        root.addView(tiles(
            tile("Now Playing", { nowPlayingStatus() }) {
                dismiss()
                if (MediaMonitor.hasAccess(act)) host.openNowPlaying() else requestMediaAccess(act)
            },
            tile("Play or pause", { MediaMonitor.current()?.let { it.title ?: it.appLabel } ?: "Nothing playing" }) {
                MediaMonitor.current()?.let { MediaMonitor.playPause(it) }
                refreshSubs()
            },
            tile("Search", { "Apps, files, movies" }) { dismiss(); host.openSearch() },
            null
        ))
        setContentView(root, ViewGroup.LayoutParams(
            Math.min(act.dp(980), (act.resources.displayMetrics.widthPixels * 0.92f).toInt()), ViewGroup.LayoutParams.WRAP_CONTENT))
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.55f)
        window?.setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        val lp = window?.attributes
        if (lp != null) { lp.y = act.dp(36); window?.attributes = lp }
        refreshVolume()
    }

    private fun tiles(vararg t: LinearLayout?): LinearLayout {
        val r = LinearLayout(act)
        r.clipChildren = false
        t.forEach {
            if (it != null) r.addView(it, LinearLayout.LayoutParams(0, act.dp(92), 1f).apply { setMargins(act.dp(6), act.dp(6), act.dp(6), act.dp(6)) })
            else r.addView(android.view.View(act), LinearLayout.LayoutParams(0, act.dp(92), 1f))
        }
        return r
    }

    private fun tile(title: String, sub: () -> String, click: () -> Unit): LinearLayout {
        val t = LinearLayout(act)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER_VERTICAL
        t.setPadding(act.dp(18), act.dp(12), act.dp(18), act.dp(12))
        t.isFocusable = true
        t.isClickable = true
        val tt = Glass.text(act, title, 19f, Glass.WHITE, "sans-serif-medium")
        val st = Glass.text(act, sub(), 14f, Glass.DIM)
        st.maxLines = 2
        st.setPadding(0, act.dp(4), 0, 0)
        t.addView(tt)
        t.addView(st)
        subs.add(Pair(st, sub))
        fun paint(f: Boolean) {
            t.background = Glass.pill(if (f) Glass.WHITE else Glass.adapt(0x55303338), act.dp(20))
            tt.setTextColor(if (f) Glass.DARK else Glass.WHITE)
            st.setTextColor(if (f) ((Glass.DARK and 0x00FFFFFF) or 0xB3000000.toInt()) else Glass.DIM)
        }
        paint(false)
        Anim.attachFocusScale(t, prefs, 1.05f) { paint(it) }
        t.setOnClickListener { click() }
        return t
    }

    private fun refreshSubs() { subs.forEach { it.first.text = it.second() } }

    // ---- volume
    private fun volumeRow(): LinearLayout {
        val r = LinearLayout(act)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(act.dp(20), act.dp(14), act.dp(20), act.dp(14))
        r.isFocusable = true
        r.isClickable = true
        fun paint(f: Boolean) { r.background = if (f) Glass.pill(Glass.HILITE, act.dp(18)) else Glass.pill(Glass.adapt(0x33303338), act.dp(18)) }
        paint(false)
        r.setOnFocusChangeListener { _, f -> paint(f) }
        r.addView(Glass.text(act, "Volume", 19f, Glass.WHITE, "sans-serif-medium"), LinearLayout.LayoutParams(act.dp(120), -2))
        volStrip = StripView(act)
        r.addView(volStrip, LinearLayout.LayoutParams(0, act.dp(8), 1f))
        volText = Glass.text(act, "", 17f, Glass.DIM)
        volText.gravity = Gravity.END
        r.addView(volText, LinearLayout.LayoutParams(act.dp(150), -2))
        r.setOnKeyListener { _, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) false
            else when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { step(-1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { step(1); true }
                else -> false
            }
        }
        r.setOnClickListener {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0) } catch (e: Exception) { }
            refreshVolume()
        }
        return r
    }

    private fun step(d: Int) {
        if (am.isVolumeFixed) {
            Toast.makeText(act, "Volume is fixed on this output. Use the TV's own volume.", Toast.LENGTH_SHORT).show()
            return
        }
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val v = (am.getStreamVolume(AudioManager.STREAM_MUSIC) + d).coerceIn(0, max)
        try { am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) } catch (e: Exception) { }
        refreshVolume()
    }

    private fun refreshVolume() {
        val max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val muted = am.isStreamMute(AudioManager.STREAM_MUSIC)
        volStrip.fraction = if (muted) 0f else cur.toFloat() / max
        volText.text = if (am.isVolumeFixed) "Fixed by device" else if (muted) "Muted  (OK to unmute)" else (cur * 100 / max).toString() + "%  (left or right)"
    }

    // ---- status helpers
    private fun networkStatus(): String {
        return try {
            val cm = act.getSystemService(ConnectivityManager::class.java)
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi connected"
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet connected"
                caps != null -> "Connected"
                else -> {
                    val w = act.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                    if (w.isWifiEnabled) "Wi-Fi on, not connected" else "Offline"
                }
            }
        } catch (e: Exception) {
            "Status unavailable"
        }
    }

    @Suppress("DEPRECATION")
    private fun bluetoothStatus(): String = try {
        val a = BluetoothAdapter.getDefaultAdapter()
        if (a == null) "Not available on this box" else if (a.isEnabled) "On" else "Off"
    } catch (e: Exception) { "Status unavailable" }

    @Suppress("DEPRECATION")
    private fun displayStatus(): String = try {
        val m = act.windowManager.defaultDisplay.mode
        m.physicalWidth.toString() + " x " + m.physicalHeight + "  " + m.refreshRate.toInt() + " Hz"
    } catch (e: Exception) { "Display settings" }

    private fun nowPlayingStatus(): String {
        if (!MediaMonitor.hasAccess(act)) return "Tap to allow media access"
        val s = MediaMonitor.current() ?: return "Nothing playing"
        return (s.title ?: s.appLabel) + if (s.playing) "" else " (paused)"
    }

    private fun showSystemInfo() {
        val d = GlassDialog(act, "System information", null)
        SysInfo.lines(act, host.appCount()).forEach { d.addInfo(it.first + ":  " + it.second) }
        d.addAction("Close") {}
        d.show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) { dismiss(); return true }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        act.onUserInteraction()
        return super.dispatchKeyEvent(event)
    }

    override fun show() {
        super.show()
        refreshSubs()
        refreshVolume()
    }
}
