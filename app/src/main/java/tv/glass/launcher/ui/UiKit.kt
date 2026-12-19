package tv.glass.launcher.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.settings.Profile
import tv.glass.launcher.utils.dp

/** Capsule button: glass at rest, solid inverse colour when focused. */
fun makePill(ctx: Context, prefs: Prefs, text: String, sp: Float = 20f): TextView {
    val t = Glass.text(ctx, text, sp, Glass.WHITE, "sans-serif-medium")
    t.gravity = Gravity.CENTER
    t.setPadding(ctx.dp(28), ctx.dp(13), ctx.dp(28), ctx.dp(13))
    t.isFocusable = true
    t.isClickable = true
    fun paint(f: Boolean) {
        t.background = Glass.pill(if (f) Glass.WHITE else Glass.adapt(0x66303338), ctx.dp(30))
        t.setTextColor(if (f) Glass.DARK else Glass.WHITE)
    }
    paint(false)
    Anim.attachFocusScale(t, prefs, 1.08f) { paint(it) }
    return t
}

/** Focusable list row with a title, optional subtitle, and a highlight when focused. */
fun listRow(ctx: Context, title: String, sub: String?, onClick: () -> Unit): LinearLayout {
    val r = LinearLayout(ctx)
    r.orientation = LinearLayout.VERTICAL
    r.setPadding(ctx.dp(20), ctx.dp(12), ctx.dp(20), ctx.dp(12))
    r.isFocusable = true
    r.isClickable = true
    r.background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), Glass.pill(Glass.HILITE, ctx.dp(16)))
        addState(intArrayOf(), ColorDrawable(0))
    }
    r.addView(Glass.text(ctx, title, 19f, Glass.WHITE, "sans-serif-medium"))
    if (sub != null) {
        val s = Glass.text(ctx, sub, 14f, Glass.DIM)
        s.setPadding(0, ctx.dp(3), 0, 0)
        r.addView(s)
    }
    r.setOnClickListener { onClick() }
    return r
}

object Avatar {
    val colors = intArrayOf(
        0xFF4F8CFF.toInt(), 0xFFE0568A.toInt(), 0xFF34C38F.toInt(), 0xFFF2A33A.toInt(),
        0xFF9B6BFF.toInt(), 0xFF3CC4C0.toInt(), 0xFFE8603C.toInt(), 0xFF7A8499.toInt()
    )
    val names = listOf("Blue", "Pink", "Green", "Amber", "Violet", "Teal", "Coral", "Slate")

    fun make(ctx: Context, p: Profile, sizeDp: Int): TextView {
        val c = colors[Math.floorMod(p.color, colors.size)]
        val t = Glass.text(ctx, p.name.take(1).uppercase(), sizeDp * 0.42f, 0xFFFFFFFF.toInt(), "sans-serif-medium")
        t.gravity = Gravity.CENTER
        t.width = ctx.dp(sizeDp)
        t.height = ctx.dp(sizeDp)
        t.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c, Glass.blend(c, 0xFF000000.toInt(), 0.35f)))
            .apply { shape = GradientDrawable.OVAL }
        return t
    }
}

/** Opens the first system screen that exists on this device, otherwise says so. */
fun openSystem(ctx: Context, what: String, vararg actions: String) {
    for (a in actions) {
        try {
            ctx.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: Exception) { }
    }
    android.widget.Toast.makeText(ctx, "This device has no $what screen", android.widget.Toast.LENGTH_LONG).show()
}
