package tv.glass.launcher.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp

/** Large on-screen keyboard that is fully usable with a D-pad. */
class TvKeyboard(ctx: Context, private val prefs: Prefs, doneLabel: String, voice: Boolean) : LinearLayout(ctx) {
    var onChar: ((String) -> Unit)? = null
    var onBackspace: (() -> Unit)? = null
    var onClear: (() -> Unit)? = null
    var onSubmit: (() -> Unit)? = null
    var onVoice: (() -> Unit)? = null

    private var caps = false
    private val letters = ArrayList<TextView>()
    private val unit = ctx.dp(52)
    private val gap = ctx.dp(6)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm-_.").forEach { row ->
            val r = newRow()
            row.forEach { ch ->
                val k = key(ch.toString(), 1f) { onChar?.invoke(if (caps && ch.isLetter()) ch.uppercaseChar().toString() else ch.toString()) }
                if (ch.isLetter()) letters.add(k)
                r.addView(k)
            }
            addView(r)
        }
        val b = newRow()
        b.addView(key("Shift", 1.4f) {
            caps = !caps
            letters.forEach { it.text = if (caps) it.text.toString().uppercase() else it.text.toString().lowercase() }
        })
        b.addView(key("Space", 3f) { onChar?.invoke(" ") })
        b.addView(key("Delete", 1.4f) { onBackspace?.invoke() })
        b.addView(key("Clear", 1.2f) { onClear?.invoke() })
        if (voice) b.addView(key("Voice", 1.2f) { onVoice?.invoke() })
        b.addView(key(doneLabel, 1.4f) { onSubmit?.invoke() })
        addView(b)
    }

    private fun newRow(): LinearLayout {
        val r = LinearLayout(context)
        r.orientation = HORIZONTAL
        r.clipChildren = false
        return r
    }

    private fun key(label: String, units: Float, action: () -> Unit): TextView {
        val t = Glass.text(context, label, if (label.length > 1) 16f else 20f, Glass.WHITE, "sans-serif-medium")
        t.gravity = Gravity.CENTER
        t.isFocusable = true
        t.isClickable = true
        fun paint(f: Boolean) {
            t.background = Glass.pill(if (f) Glass.WHITE else Glass.adapt(0x66303338), context.dp(12))
            t.setTextColor(if (f) Glass.DARK else Glass.WHITE)
        }
        paint(false)
        Anim.attachFocusScale(t, prefs, 1.1f) { paint(it) }
        t.setOnClickListener { action() }
        val w = (unit * units + gap * (units - 1f)).toInt()
        t.layoutParams = LayoutParams(w, context.dp(48)).apply { setMargins(gap / 2, gap / 2, gap / 2, gap / 2) }
        return t
    }
}
