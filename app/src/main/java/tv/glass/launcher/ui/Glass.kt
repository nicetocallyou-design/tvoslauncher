package tv.glass.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.TextView
import tv.glass.launcher.utils.dp

/** Drawable + text factories for the translucent "glass" look. No blur: it is too costly on ARMv7 boxes. */
object Glass {
    fun panel(ctx: Context, radiusDp: Int, fill: Int = 0xB31C1E22.toInt()): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dp(radiusDp).toFloat()
            setColor(adapt(fill))
            setStroke(ctx.dp(1), if (Theme.light) 0x22000000 else 0x26FFFFFF)
        }

    /** Card tile: accent-tinted gradient fading into graphite, with a faint highlight edge. */
    fun card(ctx: Context, radiusDp: Int, accent: Int): GradientDrawable {
        val top = blend(accent, if (Theme.light) 0xFFF4F5F7.toInt() else 0xFF1A1C20.toInt(), 0.45f)
        val bottom = blend(accent, if (Theme.light) 0xFFDADDE3.toInt() else 0xFF0E0F12.toInt(), 0.8f)
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dp(radiusDp).toFloat()
            setStroke(ctx.dp(1), 0x22FFFFFF)
        }
    }

    fun ring(ctx: Context, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dp(radiusDp).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(ctx.dp(3), (WHITE and 0x00FFFFFF) or 0xF2000000.toInt())
        }

    /** Ring that appears when the view is "activated" (we mirror focus into activated). */
    fun ringSelector(ctx: Context, radiusDp: Int): StateListDrawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_activated), ring(ctx, radiusDp))
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }

    fun pill(color: Int, radiusPx: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(color)
        }

    fun blend(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) * (1 - t) + Color.red(b) * t).toInt()
        val g = (Color.green(a) * (1 - t) + Color.green(b) * t).toInt()
        val bl = (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    /** Foreground colour (white in dark themes, ink in the light theme). */
    val WHITE: Int get() = if (Theme.light) 0xFF14161B.toInt() else 0xFFFFFFFF.toInt()
    val DIM: Int get() = if (Theme.light) 0xB314161B.toInt() else 0xB3FFFFFF.toInt()
    /** Inverse of the foreground, used on top of focus pills. */
    val DARK: Int get() = if (Theme.light) 0xFFFFFFFF.toInt() else 0xFF101114.toInt()
    /** Subtle highlight for focused list rows. */
    val HILITE: Int get() = if (Theme.light) 0x2A000000 else 0x44FFFFFF

    /** Maps a dark translucent fill to its light-theme equivalent (same alpha). */
    fun adapt(fill: Int): Int = if (Theme.light) (fill and 0xFF000000.toInt()) or 0x00F4F5F7 else fill

    fun text(ctx: Context, s: CharSequence, sp: Float, color: Int = WHITE, face: String = "sans-serif"): TextView =
        TextView(ctx).apply {
            text = s
            textSize = sp
            setTextColor(color)
            typeface = Typeface.create(face, Typeface.NORMAL)
            includeFontPadding = false
        }
}
