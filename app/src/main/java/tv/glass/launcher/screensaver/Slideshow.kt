package tv.glass.launcher.screensaver

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import tv.glass.launcher.settings.GlobalPrefs
import tv.glass.launcher.utils.dp
import java.util.concurrent.Executors

/** Cross-fading slideshow with a slow zoom. Two ImageViews, two bitmaps in memory. */
class SlideshowView(ctx: Context) : FrameLayout(ctx) {
    class Slide(val seed: Int, val uri: Uri?)

    private val a = ImageView(ctx)
    private val b = ImageView(ctx)
    private var front = a
    private var back = b
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var running = false
    private var slides: List<Slide> = emptyList()
    private var idx = 0
    private var intervalMs = 12000L

    init {
        setBackgroundColor(Color.BLACK)
        a.scaleType = ImageView.ScaleType.CENTER_CROP
        b.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(a, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(b, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        b.alpha = 0f
    }

    fun start(list: List<Slide>, seconds: Int) {
        stop()
        slides = list.shuffled()
        idx = 0
        intervalMs = Math.max(5, seconds) * 1000L
        running = true
        next()
    }

    fun stop() {
        running = false
        main.removeCallbacksAndMessages(null)
        a.animate().cancel()
        b.animate().cancel()
    }

    override fun onDetachedFromWindow() {
        stop()
        io.shutdownNow()
        super.onDetachedFromWindow()
    }

    private fun next() {
        if (!running || slides.isEmpty()) return
        val s = slides[idx % slides.size]
        idx++
        try {
            io.execute {
                val bmp = load(s)
                main.post { if (running) show(bmp) }
            }
        } catch (e: Exception) { }
    }

    private fun load(s: Slide): Bitmap {
        if (s.uri != null) {
            val bmp = decodeUri(context, s.uri, 1280, 720)
            if (bmp != null) return bmp
        }
        return Landscapes.render(s.seed, 960, 540)
    }

    private fun show(bmp: Bitmap) {
        val old = front
        val nu = back
        nu.setImageBitmap(bmp)
        nu.alpha = 0f
        nu.scaleX = 1f
        nu.scaleY = 1f
        nu.bringToFront()
        nu.animate().alpha(1f).setDuration(1500).setInterpolator(LinearInterpolator()).withEndAction {
            old.setImageDrawable(null)
            old.alpha = 0f
        }.start()
        ObjectAnimator.ofPropertyValuesHolder(nu,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f)).apply {
            duration = intervalMs + 1500
            interpolator = LinearInterpolator()
            start()
        }
        front = nu
        back = old
        main.postDelayed({ next() }, intervalMs)
    }

    companion object {
        fun decodeUri(ctx: Context, uri: Uri, w: Int, h: Int): Bitmap? {
            return try {
                val cr = ctx.contentResolver
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                if (o.outWidth <= 0) return null
                var s = 1
                while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2
                val bmp = cr.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
                } ?: return null
                val rot = try {
                    cr.openInputStream(uri)?.use {
                        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270
                            else -> 0
                        }
                    } ?: 0
                } catch (e: Exception) { 0 }
                if (rot == 0) bmp
                else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            } catch (e: Throwable) {
                null
            }
        }
    }
}

/** Slideshow plus optional clock. Used by the in-launcher screensaver and the system Dream. */
class ScreensaverView(ctx: Context) : FrameLayout(ctx) {
    private val show = SlideshowView(ctx)
    private val clockBox = LinearLayout(ctx)
    private val main = Handler(Looper.getMainLooper())
    private var corner = 0
    private var running = false

    private val move = object : Runnable {
        override fun run() {
            if (!running) return
            corner = (corner + 1) % 4
            applyCorner()
            main.postDelayed(this, 60000)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        addView(show, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        clockBox.orientation = LinearLayout.VERTICAL
        val time = TextClock(ctx)
        time.format12Hour = "h:mm"
        time.format24Hour = "HH:mm"
        time.textSize = 84f
        time.setTextColor(Color.WHITE)
        time.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        time.setShadowLayer(dp(8).toFloat(), 0f, dp(2).toFloat(), 0x99000000.toInt())
        val date = TextClock(ctx)
        date.format12Hour = "EEEE, d MMMM"
        date.format24Hour = "EEEE, d MMMM"
        date.textSize = 22f
        date.setTextColor(0xE6FFFFFF.toInt())
        date.setShadowLayer(dp(6).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt())
        clockBox.addView(time)
        clockBox.addView(date)
        clockBox.setPadding(dp(64), dp(48), dp(64), dp(48))
        addView(clockBox, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        clockBox.visibility = if (GlobalPrefs(ctx).ssClock) View.VISIBLE else View.GONE
    }

    private fun applyCorner() {
        val g = when (corner) {
            0 -> Gravity.BOTTOM or Gravity.START
            1 -> Gravity.BOTTOM or Gravity.END
            2 -> Gravity.TOP or Gravity.END
            else -> Gravity.TOP or Gravity.START
        }
        (clockBox.layoutParams as LayoutParams).gravity = g
        clockBox.requestLayout()
    }

    fun start() {
        running = true
        val g = GlobalPrefs(context)
        val app = context.applicationContext ?: context
        Thread {
            val slides = PhotoSources.slides(app)
            main.post { if (running) show.start(slides, g.ssSeconds) }
        }.start()
        main.postDelayed(move, 60000)
    }

    fun stop() {
        running = false
        main.removeCallbacksAndMessages(null)
        show.stop()
    }
}
