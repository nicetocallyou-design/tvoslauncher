package tv.glass.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.Fmt
import java.io.File
import java.util.concurrent.Executors

class AppRepository(private val ctx: Context, val prefs: Prefs) {
    private val pm: PackageManager = ctx.packageManager
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile var all: List<AppEntry> = emptyList()
        private set
    @Volatile private var byPkg: Map<String, AppEntry> = emptyMap()

    class Details(val version: String, val installed: Long, val sizeBytes: Long, val permissions: Int)

    fun refresh(done: () -> Unit) {
        io.execute {
            val l = scan()
            all = l
            byPkg = l.associateBy { it.pkg }
            main.post { done() }
        }
    }

    @Suppress("DEPRECATION")
    private fun scan(): List<AppEntry> {
        val out = LinkedHashMap<String, AppEntry>()
        val mediaPkgs = try {
            pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0)
                .mapNotNull { it.serviceInfo?.packageName }.toSet()
        } catch (e: Exception) { emptySet<String>() }
        // Leanback first so TV-optimised entry points win over the phone launcher entry.
        for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(cat)
            val list = try { pm.queryIntentActivities(intent, 0) } catch (e: Exception) { emptyList() }
            for (ri in list) {
                val ai = ri.activityInfo ?: continue
                val pkg = ai.packageName
                if (pkg == ctx.packageName || out.containsKey(pkg)) continue
                val app = ai.applicationInfo
                var category = app.category
                if (app.flags and ApplicationInfo.FLAG_IS_GAME != 0) category = ApplicationInfo.CATEGORY_GAME
                val system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
                    app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
                val label = (try { ri.loadLabel(pm)?.toString() } catch (e: Exception) { null }) ?: pkg
                out[pkg] = AppEntry(pkg, label, ComponentName(pkg, ai.name), category,
                    cat == Intent.CATEGORY_LEANBACK_LAUNCHER, system, pkg in mediaPkgs)
            }
        }
        return out.values.sortedBy { it.label.lowercase() }
    }

    fun entry(pkg: String): AppEntry? = byPkg[pkg]

    fun hiddenApps(): List<AppEntry> {
        val h = prefs.hidden
        return all.filter { it.pkg in h }
    }

    fun groups(): List<String> = visible().map { it.group }.distinct().sorted()

    /** Apps whose name, package or category matches every word of the query. */
    fun search(q: String): List<AppEntry> {
        val words = q.lowercase().split(" ").filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val scored = visible().mapNotNull { a ->
            val label = a.label.lowercase()
            val hay = label + " " + a.pkg.lowercase() + " " + a.group.lowercase() + " " + a.categoryLabel.lowercase()
            if (words.all { hay.contains(it) }) Pair(a, if (label.startsWith(words[0])) 0 else if (label.contains(words[0])) 1 else 2) else null
        }
        return scored.sortedWith(compareBy({ it.second }, { it.first.label.lowercase() })).map { it.first }
    }

    /** Visible (not hidden) apps, alphabetical. */
    fun visible(): List<AppEntry> {
        val h = prefs.hidden
        return all.filter { it.pkg !in h }
    }

    fun favorites(): List<AppEntry> {
        val h = prefs.hidden
        return prefs.favorites.mapNotNull { byPkg[it] }.filter { it.pkg !in h }
    }

    fun history(): List<AppEntry> {
        val h = prefs.hidden
        return prefs.history().mapNotNull { byPkg[it.pkg] }.filter { it.pkg !in h }
    }

    fun lastOpened(pkg: String): Long? = prefs.history().firstOrNull { it.pkg == pkg }?.time

    fun isFavorite(pkg: String) = pkg in prefs.favorites
    fun isHidden(pkg: String) = pkg in prefs.hidden

    fun toggleFavorite(pkg: String) {
        val f = prefs.favorites.toMutableList()
        if (!f.remove(pkg)) f.add(pkg)
        prefs.favorites = f
    }

    fun moveFavorite(pkg: String, delta: Int) {
        val f = prefs.favorites.toMutableList()
        val i = f.indexOf(pkg)
        val j = i + delta
        if (i < 0 || j < 0 || j >= f.size) return
        f[i] = f[j].also { f[j] = f[i] }
        prefs.favorites = f
    }

    fun toggleHidden(pkg: String) {
        val h = prefs.hidden.toMutableSet()
        if (!h.remove(pkg)) h.add(pkg)
        prefs.hidden = h
    }

    fun launch(a: AppEntry): Boolean {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(if (a.leanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            .setComponent(a.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            ctx.startActivity(i)
            prefs.recordLaunch(a.pkg)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun details(a: AppEntry): Details? = try {
        val pi = pm.getPackageInfo(a.pkg, PackageManager.GET_PERMISSIONS)
        val size = File(pi.applicationInfo.sourceDir).length()
        Details(pi.versionName ?: "?", pi.firstInstallTime, size, pi.requestedPermissions?.size ?: 0)
    } catch (e: Exception) {
        null
    }

    /** Honest one-line description built only from real data. */
    fun blurb(a: AppEntry): String {
        val parts = ArrayList<String>()
        val desc = try { pm.getApplicationInfo(a.pkg, 0).loadDescription(pm)?.toString() } catch (e: Exception) { null }
        if (!desc.isNullOrBlank()) parts.add(desc.trim())
        parts.add(a.categoryLabel + if (a.leanback) " \u2022 Made for TV" else "")
        details(a)?.let { parts.add("Version " + it.version) }
        lastOpened(a.pkg)?.let { parts.add("Opened " + Fmt.ago(it)) }
        return parts.joinToString("  \u2022  ")
    }
}
