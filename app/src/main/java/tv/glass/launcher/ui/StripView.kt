package tv.glass.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** Thin rounded progress strip (real playback progress only). */
class StripView(ctx: Context) : View(ctx) {
    var fraction = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        track.color = if (Theme.light) 0x33000000 else 0x44FFFFFF
        fill.color = if (Theme.light) 0xFF14161B.toInt() else 0xFFFFFFFF.toInt()
        val h = height.toFloat()
        r.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(r, h / 2, h / 2, track)
        r.set(0f, 0f, width * fraction, h)
        c.drawRoundRect(r, h / 2, h / 2, fill)
    }
}
