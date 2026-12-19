package tv.glass.launcher.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs

object SysInfo {
    fun lines(ctx: Context, appCount: Int): List<Pair<String, String>> {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val dm = ctx.resources.displayMetrics
        val home = ctx.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        val free = try { StatFs(Environment.getDataDirectory().path).availableBytes / 1048576 } catch (e: Exception) { -1L }
        return listOf(
            "Device" to (Build.MANUFACTURER + " " + Build.MODEL),
            "Android" to (Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"),
            "CPU ABI" to Build.SUPPORTED_ABIS.joinToString(", "),
            "Memory" to ((mi.totalMem / 1048576).toString() + " MB total, " + (mi.availMem / 1048576) + " MB free"),
            "Storage free" to (if (free >= 0) "$free MB" else "unknown"),
            "App heap limit" to ((Runtime.getRuntime().maxMemory() / 1048576).toString() + " MB"),
            "Display" to (dm.widthPixels.toString() + " x " + dm.heightPixels + " @ " + dm.densityDpi + " dpi"),
            "Installed apps" to appCount.toString(),
            "Default launcher" to (if (home == ctx.packageName) "This launcher" else (home ?: "unknown"))
        )
    }
}
