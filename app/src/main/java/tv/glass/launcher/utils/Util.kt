package tv.glass.launcher.utils

import android.content.Context
import android.view.View

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun View.dp(v: Int): Int = context.dp(v)

object Fmt {
    fun ago(ts: Long): String {
        val m = (System.currentTimeMillis() - ts) / 60000
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} h ago"
            else -> "${m / (60 * 24)} d ago"
        }
    }

    fun size(b: Long): String =
        if (b >= 1048576L) String.format("%.1f MB", b / 1048576.0) else String.format("%d KB", b / 1024)
}
