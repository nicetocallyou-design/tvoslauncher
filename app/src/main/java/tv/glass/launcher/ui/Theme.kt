package tv.glass.launcher.ui

import android.content.Context
import android.content.res.Configuration
import tv.glass.launcher.settings.Prefs

object Theme {
    @JvmField var light = false

    fun apply(p: Prefs) { light = p.theme == 2 }
}

/** Interface scaling: multiplies the display density the activity sees, so every dp value grows or shrinks. */
object UiScale {
    fun wrap(base: Context): Context {
        val s = try { Prefs(base).uiScale } catch (e: Exception) { 100 }
        if (s == 100) return base
        val cfg = Configuration(base.resources.configuration)
        cfg.densityDpi = (cfg.densityDpi * s / 100f).toInt()
        return base.createConfigurationContext(cfg)
    }
}
