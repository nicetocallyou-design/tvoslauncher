package tv.glass.launcher.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp

/** Floating glass tab bar with an animated pill that follows focus. */
class NavBar(ctx: Context, private val prefs: Prefs, names: List<String>) : FrameLayout(ctx) {
    private val tabW = dp(112)
    private val tabH = dp(46)
    private val pad = dp(8)
    private val indicator = View(ctx)
    private val row = LinearLayout(ctx)
    private val tabs = ArrayList<TextView>()

    var selected = 0
        private set
    var onTabFocused: ((Int) -> Unit)? = null
    var onTabClicked: ((Int) -> Unit)? = null

    init {
        background = Glass.panel(ctx, 30, 0x99121316.toInt())
        elevation = dp(6).toFloat()
        clipChildren = false
        setPadding(pad, pad, pad, pad)

        indicator.background = Glass.pill(Glass.WHITE, dp(23))
        indicator.alpha = 0.28f
        addView(indicator, LayoutParams(tabW, tabH))

        row.orientation = LinearLayout.HORIZONTAL
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, tabH))

        names.forEachIndexed { i, n ->
            val t = Glass.text(ctx, n, 19f, Glass.WHITE, "sans-serif-medium")
            t.id = View.generateViewId()
            t.gravity = Gravity.CENTER
            t.isFocusable = true
            t.isClickable = true
            t.setOnClickListener { onTabClicked?.invoke(i) }
            t.setOnFocusChangeListener { _, has ->
                if (has) {
                    moveIndicator(i, true)
                    colors(i)
                    onTabFocused?.invoke(i)
                } else {
                    t.post { if (!row.hasFocus()) settle() }
                }
            }
            row.addView(t, LinearLayout.LayoutParams(tabW, tabH))
            tabs.add(t)
        }
        colors(-1)
    }

    fun tabView(i: Int): View = tabs[i]

    fun select(i: Int) {
        selected = i
        if (row.hasFocus()) moveIndicator(i, true) else settle()
    }

    private fun settle() {
        moveIndicator(selected, false)
        colors(-1)
    }

    private fun moveIndicator(i: Int, focused: Boolean) {
        val d = Anim.duration(prefs.animLevel)
        indicator.animate().translationX((i * tabW).toFloat()).alpha(if (focused) 1f else 0.28f)
            .setDuration(d).start()
    }

    private fun colors(focusedIdx: Int) {
        tabs.forEachIndexed { i, t ->
            t.setTextColor(
                when {
                    i == focusedIdx -> Glass.DARK
                    i == selected -> Glass.WHITE
                    else -> Glass.DIM
                }
            )
        }
    }
}
