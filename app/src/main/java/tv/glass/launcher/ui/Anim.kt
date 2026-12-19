package tv.glass.launcher.ui

import android.view.View
import android.view.animation.DecelerateInterpolator
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp

object Anim {
    fun duration(level: Int): Long = if (level <= 0) 0L else if (level == 1) 130L else 180L

    /**
     * Focus scale + lift. Scale goes 1.0 -> target scaled by animation intensity
     * (off = none, subtle = half the growth, full = target, e.g. 1.10).
     */
    fun attachFocusScale(
        v: View, prefs: Prefs, target: Float = 1.1f, lift: View = v, onChange: ((Boolean) -> Unit)? = null
    ) {
        v.setOnFocusChangeListener { _, has ->
            val lvl = prefs.animLevel
            val s = if (has) 1f + (target - 1f) * (lvl / 2f) else 1f
            val z = if (has && lvl > 0) v.dp(12).toFloat() else 0f
            if (lvl == 0) {
                v.scaleX = s; v.scaleY = s; lift.translationZ = z
            } else {
                val d = duration(lvl)
                val a = v.animate().scaleX(s).scaleY(s).setDuration(d).setInterpolator(DecelerateInterpolator())
                if (lift === v) a.translationZ(z) else lift.animate().translationZ(z).setDuration(d).start()
                a.start()
            }
            onChange?.invoke(has)
        }
    }
}
