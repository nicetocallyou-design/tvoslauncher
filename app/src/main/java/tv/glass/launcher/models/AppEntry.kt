package tv.glass.launcher.models

import android.content.ComponentName
import android.content.pm.ApplicationInfo

data class AppEntry(
    val pkg: String,
    val label: String,
    val component: ComponentName,
    val category: Int,
    val leanback: Boolean,
    val system: Boolean,
    val media: Boolean = false
) {
    val isGame: Boolean get() = category == ApplicationInfo.CATEGORY_GAME
    val isVideo: Boolean get() = category == ApplicationInfo.CATEGORY_VIDEO

    /** Library group used by the category filter and search. */
    val group: String
        get() = if (category == ApplicationInfo.CATEGORY_UNDEFINED && media) "Media"
        else categoryLabel.let { if (it == "App") "Other" else it }

    val categoryLabel: String
        get() = when (category) {
            ApplicationInfo.CATEGORY_GAME -> "Game"
            ApplicationInfo.CATEGORY_VIDEO -> "Video"
            ApplicationInfo.CATEGORY_AUDIO -> "Music"
            ApplicationInfo.CATEGORY_IMAGE -> "Photos"
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_NEWS -> "News"
            ApplicationInfo.CATEGORY_MAPS -> "Maps"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            else -> "App"
        }
}
