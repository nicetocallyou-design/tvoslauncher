package tv.glass.launcher.settings

import android.content.Context
import android.content.SharedPreferences

/** Per-profile preferences. The "main" profile keeps the original file name so v1 settings survive. */
class Prefs(context: Context, profile: String? = null) {
    private val app: Context = context.applicationContext ?: context
    val profileId: String = profile ?: GlobalPrefs(app).currentProfile
    private val sp: SharedPreferences = app.getSharedPreferences(fileFor(profileId), Context.MODE_PRIVATE)

    companion object {
        val DEFAULT_ORDER = listOf("continue", "recent", "yours", "recommended", "movies", "shows")
        fun fileFor(id: String) = if (id == "main") "glass_launcher" else "glass_profile_$id"
    }

    data class Launch(val pkg: String, val time: Long)
    data class ContinueItem(val pkg: String, val title: String, val pos: Long, val dur: Long, val time: Long)

    var autoTransitions: Boolean
        get() = sp.getBoolean("auto_transitions", true)
        set(v) { sp.edit().putBoolean("auto_transitions", v).apply() }

    /** 0 = dark, 1 = pure black, 2 = light */
    var theme: Int
        get() = if (sp.contains("theme")) sp.getInt("theme", 0) else if (sp.getBoolean("pure_black", false)) 1 else 0
        set(v) { sp.edit().putInt("theme", v).apply() }

    /** Interface scale in percent. */
    var uiScale: Int
        get() = sp.getInt("ui_scale", 100)
        set(v) { sp.edit().putInt("ui_scale", v).apply() }

    /** 0 = off, 1 = subtle, 2 = full */
    var animLevel: Int
        get() = sp.getInt("anim_level", 2)
        set(v) { sp.edit().putInt("anim_level", v).apply() }

    var carousel: Boolean
        get() = sp.getBoolean("carousel", true)
        set(v) { sp.edit().putBoolean("carousel", v).apply() }

    var keepAwake: Boolean
        get() = sp.getBoolean("keep_awake", false)
        set(v) { sp.edit().putBoolean("keep_awake", v).apply() }

    /** 0 = system default */
    var displayModeId: Int
        get() = sp.getInt("display_mode", 0)
        set(v) { sp.edit().putInt("display_mode", v).apply() }

    var wallpaperId: String
        get() = sp.getString("wallpaper", "aurora") ?: "aurora"
        set(v) { sp.edit().putString("wallpaper", v).apply() }

    /** 0 Home, 3 Apps, 4 Games */
    var startTab: Int
        get() = sp.getInt("start_tab", 0)
        set(v) { sp.edit().putInt("start_tab", v).apply() }

    var resetOnHome: Boolean
        get() = sp.getBoolean("reset_on_home", true)
        set(v) { sp.edit().putBoolean("reset_on_home", v).apply() }

    fun section(id: String): Boolean = sp.getBoolean("sec_$id", true)
    fun setSection(id: String, v: Boolean) { sp.edit().putBoolean("sec_$id", v).apply() }

    var sectionOrder: List<String>
        get() {
            val s = (sp.getString("order", "") ?: "").split(",").filter { it in DEFAULT_ORDER }.distinct()
            return s + DEFAULT_ORDER.filter { it !in s }
        }
        set(v) { sp.edit().putString("order", v.joinToString(",")).apply() }

    var favorites: List<String>
        get() = (sp.getString("favorites", "") ?: "").split(",").filter { it.isNotEmpty() }
        set(v) { sp.edit().putString("favorites", v.joinToString(",")).apply() }

    var hidden: Set<String>
        get() = HashSet(sp.getStringSet("hidden", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("hidden", HashSet(v)).apply() }

    fun history(): List<Launch> {
        val raw = sp.getString("history", "") ?: ""
        return raw.split(";").mapNotNull {
            val p = it.split("|")
            val t = if (p.size == 2) p[1].toLongOrNull() else null
            if (t != null && p[0].isNotEmpty()) Launch(p[0], t) else null
        }
    }

    fun recordLaunch(pkg: String) {
        val l = history().filter { it.pkg != pkg }.toMutableList()
        l.add(0, Launch(pkg, System.currentTimeMillis()))
        sp.edit().putString("history", l.take(40).joinToString(";") { it.pkg + "|" + it.time }).apply()
    }

    // ---- Continue Watching: only filled from real media-session data
    fun continueItems(): List<ContinueItem> {
        val raw = sp.getString("continue", "") ?: ""
        return raw.split("\n").mapNotNull {
            val p = it.split("\u0001")
            if (p.size == 5) {
                val pos = p[2].toLongOrNull(); val dur = p[3].toLongOrNull(); val t = p[4].toLongOrNull()
                if (pos != null && dur != null && t != null) ContinueItem(p[0], p[1], pos, dur, t) else null
            } else null
        }
    }

    private fun saveContinue(l: List<ContinueItem>) {
        sp.edit().putString("continue", l.take(12).joinToString("\n") {
            it.pkg + "\u0001" + it.title + "\u0001" + it.pos + "\u0001" + it.dur + "\u0001" + it.time
        }).apply()
    }

    fun putContinue(item: ContinueItem) {
        val t = item.title.replace("\u0001", " ").replace("\n", " ")
        val l = continueItems().filter { !(it.pkg == item.pkg && it.title == t) }.toMutableList()
        l.add(0, item.copy(title = t))
        saveContinue(l)
    }

    fun removeContinue(pkg: String, title: String? = null) {
        saveContinue(continueItems().filter { !(it.pkg == pkg && (title == null || it.title == title)) })
    }

    fun clearContinue() { saveContinue(emptyList()) }
}
