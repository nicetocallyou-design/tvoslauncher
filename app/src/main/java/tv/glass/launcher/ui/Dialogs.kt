package tv.glass.launcher.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import tv.glass.launcher.R
import tv.glass.launcher.apps.AppRepository
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.utils.Fmt
import tv.glass.launcher.utils.dp
import java.text.DateFormat
import java.util.Date

/** Remote-friendly glass dialog: focusable action rows, BACK closes. */
class GlassDialog(private val c: Context, title: String, subtitle: String? = null) : Dialog(c, R.style.GlassDialog) {
    private val list = LinearLayout(c)

    init {
        list.orientation = LinearLayout.VERTICAL
        val root = LinearLayout(c)
        root.orientation = LinearLayout.VERTICAL
        root.background = Glass.panel(c, 28, 0xF0181A1E.toInt())
        root.setPadding(c.dp(32), c.dp(28), c.dp(32), c.dp(20))
        root.addView(Glass.text(c, title, 26f, Glass.WHITE, "sans-serif-medium"))
        if (subtitle != null) {
            val s = Glass.text(c, subtitle, 15f, Glass.DIM)
            s.setPadding(0, c.dp(6), 0, 0)
            root.addView(s)
        }
        list.setPadding(0, c.dp(18), 0, 0)
        root.addView(list)
        setContentView(root, ViewGroup.LayoutParams(c.dp(560), ViewGroup.LayoutParams.WRAP_CONTENT))
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.65f)
        window?.setGravity(Gravity.CENTER)
    }

    fun addInfo(text: String): GlassDialog {
        val t = Glass.text(c, text, 16f, Glass.DIM)
        t.setPadding(c.dp(4), c.dp(3), 0, c.dp(3))
        list.addView(t)
        return this
    }

    fun addAction(text: String, action: () -> Unit): GlassDialog {
        val t = Glass.text(c, text, 20f, Glass.WHITE, "sans-serif-medium")
        t.setPadding(c.dp(18), c.dp(13), c.dp(18), c.dp(13))
        t.isFocusable = true
        t.isClickable = true
        t.setOnFocusChangeListener { v, has ->
            v.background = if (has) Glass.pill(Glass.WHITE, c.dp(14)) else null
            (v as TextView).setTextColor(if (has) Glass.DARK else Glass.WHITE)
        }
        t.setOnClickListener { dismiss(); action() }
        list.addView(t, LinearLayout.LayoutParams(-1, -2).apply { topMargin = c.dp(4) })
        return this
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        (c as? Activity)?.onUserInteraction()
        return super.dispatchKeyEvent(event)
    }

    override fun show() {
        super.show()
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i)
            if (v.isFocusable) { v.requestFocus(); break }
        }
    }
}

fun showAppDetails(act: Activity, repo: AppRepository, a: AppEntry, onOpen: () -> Unit) {
    val d = repo.details(a)
    val dlg = GlassDialog(act, a.label, a.pkg)
    dlg.addInfo("Category: " + a.categoryLabel + if (a.leanback) " (TV app)" else "")
    if (d != null) {
        dlg.addInfo("Version: " + d.version)
        dlg.addInfo("Installed: " + DateFormat.getDateInstance().format(Date(d.installed)))
        dlg.addInfo("Package size: " + Fmt.size(d.sizeBytes))
        dlg.addInfo("Permissions requested: " + d.permissions)
    }
    repo.lastOpened(a.pkg)?.let { dlg.addInfo("Last opened here: " + Fmt.ago(it)) }
    dlg.addAction("Open") { onOpen() }
    dlg.addAction("System app settings") {
        try {
            act.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)))
        } catch (e: Exception) {
            Toast.makeText(act, "This device has no app settings screen", Toast.LENGTH_LONG).show()
        }
    }
    if (!a.system) dlg.addAction("Uninstall") {
        try {
            act.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)))
        } catch (e: Exception) {
            Toast.makeText(act, "Uninstall is not available on this device", Toast.LENGTH_LONG).show()
        }
    }
    dlg.addAction("Close") {}
    dlg.show()
}

fun showAppMenu(
    act: Activity, repo: AppRepository, a: AppEntry, onChanged: () -> Unit, onOpen: () -> Unit,
    extra: ((GlassDialog) -> Unit)? = null
) {
    val dlg = GlassDialog(act, a.label, a.categoryLabel)
    dlg.addAction("Open") { onOpen() }
    val fav = repo.isFavorite(a.pkg)
    dlg.addAction(if (fav) "Remove from Favorites" else "Add to Favorites") { repo.toggleFavorite(a.pkg); onChanged() }
    if (fav) {
        dlg.addAction("Move earlier in Dock") { repo.moveFavorite(a.pkg, -1); onChanged() }
        dlg.addAction("Move later in Dock") { repo.moveFavorite(a.pkg, 1); onChanged() }
    }
    dlg.addAction(if (repo.isHidden(a.pkg)) "Show in launcher" else "Hide from launcher") { repo.toggleHidden(a.pkg); onChanged() }
    extra?.invoke(dlg)
    dlg.addAction("App details") { showAppDetails(act, repo, a, onOpen) }
    if (!a.system) dlg.addAction("Uninstall") {
        try {
            act.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)))
        } catch (e: Exception) {
            Toast.makeText(act, "Uninstall is not available on this device", Toast.LENGTH_LONG).show()
        }
    }
    dlg.show()
}

/** Typing dialog built on the D-pad keyboard. Also accepts a physical or remote-mounted keyboard. */
class TextInputDialog(
    private val act: Activity, prefs: tv.glass.launcher.settings.Prefs, title: String, initial: String,
    private val maxLen: Int, private val onDone: (String) -> Unit
) : Dialog(act, R.style.GlassDialog) {
    private val text = StringBuilder(initial)
    private val shown: TextView
    private val kb: TvKeyboard

    init {
        val root = LinearLayout(act)
        root.orientation = LinearLayout.VERTICAL
        root.background = Glass.panel(act, 28, 0xF0181A1E.toInt())
        root.setPadding(act.dp(32), act.dp(26), act.dp(32), act.dp(22))
        root.addView(Glass.text(act, title, 24f, Glass.WHITE, "sans-serif-medium"))
        shown = Glass.text(act, "", 30f, Glass.WHITE)
        shown.setPadding(act.dp(16), act.dp(12), act.dp(16), act.dp(12))
        shown.background = Glass.pill(Glass.HILITE, act.dp(14))
        root.addView(shown, LinearLayout.LayoutParams(-1, -2).apply { topMargin = act.dp(14); bottomMargin = act.dp(14) })
        kb = TvKeyboard(act, prefs, "Done", false)
        kb.onChar = { if (text.length < maxLen) { text.append(it); refresh() } }
        kb.onBackspace = { if (text.isNotEmpty()) { text.deleteCharAt(text.length - 1); refresh() } }
        kb.onClear = { text.setLength(0); refresh() }
        kb.onSubmit = { dismiss(); onDone(text.toString()) }
        root.addView(kb)
        setContentView(root, ViewGroup.LayoutParams(act.dp(720), ViewGroup.LayoutParams.WRAP_CONTENT))
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.65f)
        window?.setGravity(Gravity.CENTER)
        refresh()
    }

    private fun refresh() { shown.text = text.toString() + "\u2009|" }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_DEL) {
            if (text.isNotEmpty()) { text.deleteCharAt(text.length - 1); refresh() }
            return true
        }
        val u = event.unicodeChar
        if (u >= 32 && !event.isCtrlPressed && text.length < maxLen) {
            text.append(u.toChar()); refresh(); return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        act.onUserInteraction()
        return super.dispatchKeyEvent(event)
    }
}

fun requestMediaAccess(act: Activity) {
    try {
        act.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    } catch (e: Exception) {
        GlassDialog(act, "Allow media access", "This box has no screen for this setting")
            .addInfo("Run this once from a computer connected with adb:")
            .addInfo("adb shell cmd notification allow_listener tv.glass.launcher/tv.glass.launcher.media.MediaListenerService")
            .addAction("Close") {}
            .show()
    }
}

/** "Who is watching?" switcher. Returns through [onSwitched] after the active profile changed. */
fun showProfileSwitcher(act: Activity, onSwitched: () -> Unit) {
    val g = tv.glass.launcher.settings.GlobalPrefs(act)
    val dlg = GlassDialog(act, "Who is watching?", "Each profile keeps its own apps, wallpaper and preferences")
    g.profiles().forEach { p ->
        dlg.addAction(p.name + if (p.id == g.currentProfile) "  (active)" else "") {
            if (p.id != g.currentProfile) { g.currentProfile = p.id; onSwitched() }
        }
    }
    dlg.addAction("Manage profiles\u2026") {
        act.startActivity(Intent(act, SettingsActivity::class.java).putExtra("section", SettingsActivity.SEC_PROFILES))
    }
    dlg.show()
}
