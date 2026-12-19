package tv.glass.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import android.view.ViewOutlineProvider
import android.text.TextUtils
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import tv.glass.launcher.adapters.CardExtra
import tv.glass.launcher.apps.IconLoader
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp

class AppCardView(
    ctx: Context, prefs: Prefs, tileW: Int, private val tileH: Int,
    private val banner: Boolean, labelSp: Float, focusableCard: Boolean = true
) : LinearLayout(ctx) {

    val tile = FrameLayout(ctx)
    private val image = ImageView(ctx)
    val label: TextView = Glass.text(ctx, "", labelSp, 0xFFFFFFFF.toInt(), "sans-serif-medium")
    private var boundPkg: String? = null
    private val strip = StripView(ctx)
    var focusCb: (() -> Unit)? = null
    private val radius = 18

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false

        tile.layoutParams = LayoutParams(tileW, tileH)
        tile.background = Glass.card(ctx, radius, IconLoader.DEFAULT_ACCENT)
        tile.foreground = Glass.ringSelector(ctx, radius)
        tile.elevation = dp(3).toFloat()
        tile.outlineProvider = ViewOutlineProvider.BACKGROUND
        tile.clipToOutline = true
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        tile.addView(image, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        strip.visibility = android.view.View.GONE
        tile.addView(strip, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(5), Gravity.BOTTOM)
            .apply { setMargins(dp(10), 0, dp(10), dp(8)) })
        addView(tile)

        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        label.alpha = 0.75f
        addView(label, LayoutParams(tileW, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        if (focusableCard) {
            isFocusable = true
            isClickable = true
            Anim.attachFocusScale(this, prefs, 1.1f, tile) { f ->
                tile.isActivated = f
                label.alpha = if (f) 1f else 0.75f
                if (f) focusCb?.invoke()
            }
        }
    }

    fun bind(a: AppEntry, extra: CardExtra? = null) {
        boundPkg = a.pkg
        label.text = extra?.caption ?: a.label
        val pr = extra?.progress
        strip.visibility = if (pr != null) android.view.View.VISIBLE else android.view.View.GONE
        if (pr != null) strip.fraction = pr
        contentDescription = a.label
        image.setImageDrawable(null)
        image.setPadding(0, 0, 0, 0)
        tile.background = Glass.card(context, radius, IconLoader.DEFAULT_ACCENT)
        IconLoader.get(a, banner) { bmp -> if (boundPkg == a.pkg) show(bmp, a) }
    }

    private fun show(bmp: Bitmap?, a: AppEntry) {
        if (bmp == null) return
        val square = bmp.width == bmp.height
        val pad = if (square) (tileH * 0.2f).toInt() else 0
        image.setPadding(pad, pad, pad, pad)
        image.setImageBitmap(bmp)
        tile.background = Glass.card(context, radius, IconLoader.accentOf(a.pkg))
        tile.invalidateOutline()
    }
}
