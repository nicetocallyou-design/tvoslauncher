package tv.glass.launcher.settings

import android.content.Context
import android.content.SharedPreferences

data class Profile(val id: String, val name: String, val color: Int)

/** A screensaver photo source: an Android document tree folder or a MediaStore gallery bucket. */
data class PhotoSource(val kind: String, val key: String, val name: String, val enabled: Boolean)

/** Device-wide settings: profile list, active profile, screensaver, sleep timer, metadata key. */
class GlobalPrefs(context: Context) {
    private val app: Context = context.applicationContext ?: context
    private val sp: SharedPreferences = app.getSharedPreferences("glass_global", Context.MODE_PRIVATE)
    private val sep = "\u0001"

    var currentProfile: String
        get() = sp.getString("cur", "main") ?: "main"
        set(v) { sp.edit().putString("cur", v).apply() }

    private fun clean(s: String) = s.replace(sep, " ").replace("\n", " ").trim()

    fun profiles(): List<Profile> {
        val raw = sp.getString("profiles", "") ?: ""
        val l = raw.split("\n").mapNotNull {
            val p = it.split(sep)
            val c = if (p.size == 3) p[2].toIntOrNull() else null
            if (c != null && p[0].isNotEmpty()) Profile(p[0], p[1], c) else null
        }
        return if (l.isEmpty()) listOf(Profile("main", "Main", 0)) else l
    }

    fun profile(id: String): Profile = profiles().firstOrNull { it.id == id } ?: profiles()[0]

    fun current(): Profile = profile(currentProfile)

    private fun save(l: List<Profile>) {
        sp.edit().putString("profiles", l.joinToString("\n") { it.id + sep + it.name + sep + it.color }).apply()
    }

    fun addProfile(name: String, color: Int): Profile {
        val p = Profile("p" + System.currentTimeMillis(), clean(name).ifEmpty { "Profile" }, color)
        save(profiles() + p)
        return p
    }

    fun update(id: String, name: String?, color: Int?) {
        save(profiles().map {
            if (it.id == id) Profile(id, if (name != null) clean(name).ifEmpty { it.name } else it.name, color ?: it.color) else it
        })
    }

    /** Returns false when it is the only profile left. */
    fun delete(id: String): Boolean {
        val l = profiles()
        if (l.size <= 1) return false
        save(l.filter { it.id != id })
        if (currentProfile == id) currentProfile = profiles()[0].id
        app.deleteSharedPreferences(Prefs.fileFor(id))
        app.deleteFile("wallpaper_custom_$id.jpg")
        return true
    }

    // ---- screensaver (device-wide)
    var ssEnabled: Boolean
        get() = sp.getBoolean("ss_enabled", true)
        set(v) { sp.edit().putBoolean("ss_enabled", v).apply() }
    var ssMinutes: Int
        get() = sp.getInt("ss_minutes", 10)
        set(v) { sp.edit().putInt("ss_minutes", v).apply() }
    var ssClock: Boolean
        get() = sp.getBoolean("ss_clock", true)
        set(v) { sp.edit().putBoolean("ss_clock", v).apply() }
    var ssBuiltin: Boolean
        get() = sp.getBoolean("ss_builtin", true)
        set(v) { sp.edit().putBoolean("ss_builtin", v).apply() }
    var ssSeconds: Int
        get() = sp.getInt("ss_seconds", 12)
        set(v) { sp.edit().putInt("ss_seconds", v).apply() }

    fun sources(): List<PhotoSource> {
        val raw = sp.getString("ss_sources", "") ?: ""
        return raw.split("\n").mapNotNull {
            val p = it.split(sep)
            if (p.size == 4 && p[1].isNotEmpty()) PhotoSource(p[0], p[1], p[2], p[3] == "1") else null
        }
    }

    fun saveSources(l: List<PhotoSource>) {
        sp.edit().putString("ss_sources", l.joinToString("\n") {
            it.kind + sep + it.key + sep + clean(it.name) + sep + (if (it.enabled) "1" else "0")
        }).apply()
    }

    // ---- sleep timer & metadata provider
    var sleepAt: Long
        get() = sp.getLong("sleep_at", 0L)
        set(v) { sp.edit().putLong("sleep_at", v).apply() }
    var tmdbKey: String
        get() = sp.getString("tmdb_key", "") ?: ""
        set(v) { sp.edit().putString("tmdb_key", v.trim()).apply() }
}
