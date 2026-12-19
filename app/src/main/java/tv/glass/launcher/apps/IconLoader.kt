package tv.glass.launcher.apps

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import tv.glass.launcher.models.AppEntry
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Small bitmap cache + background decoding so icons never block scrolling. */
object IconLoader {
    private val ex = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val accents = ConcurrentHashMap<String, Int>()
    private var pm: PackageManager? = null

    const val DEFAULT_ACCENT = 0xFF3A3F4A.toInt()

    fun init(ctx: Context) {
        pm = ctx.applicationContext.packageManager
    }

    fun accentOf(pkg: String): Int = accents[pkg] ?: DEFAULT_ACCENT

    fun get(a: AppEntry, banner: Boolean, cb: (Bitmap?) -> Unit) {
        val key = a.pkg + if (banner) "#b" else "#i"
        val hit = cache.get(key)
        if (hit != null) { cb(hit); return }
        ex.execute {
            val bmp = render(a, banner)
            if (bmp != null) cache.put(key, bmp)
            main.post { cb(bmp) }
        }
    }

    fun bind(v: ImageView, a: AppEntry, banner: Boolean) {
        v.tag = a.pkg
        v.setImageDrawable(null)
        get(a, banner) { bmp -> if (v.tag == a.pkg && bmp != null) v.setImageBitmap(bmp) }
    }

    private fun render(a: AppEntry, banner: Boolean): Bitmap? {
        val p = pm ?: return null
        return try {
            val b: android.graphics.drawable.Drawable? = if (banner) {
                try { p.getActivityBanner(a.component) } catch (e: Exception) { null }
            } else {
                null
            }
            val src = b ?: p.getActivityIcon(a.component)
            val w = if (b != null) 320 else 192
            val h = if (b != null) 180 else 192
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            src.setBounds(0, 0, w, h)
            src.draw(Canvas(bmp))
            accents[a.pkg] = computeAccent(bmp)
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    private fun computeAccent(bmp: Bitmap): Int {
        val s = Bitmap.createScaledBitmap(bmp, 12, 12, true)
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (y in 0 until 12) for (x in 0 until 12) {
            val c = s.getPixel(x, y)
            if (Color.alpha(c) > 128) { r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++ }
        }
        if (s !== bmp) s.recycle()
        if (n == 0) return DEFAULT_ACCENT
        val hsv = FloatArray(3)
        Color.colorToHSV(Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt()), hsv)
        hsv[1] = Math.max(hsv[1], 0.35f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.85f)
        return Color.HSVToColor(hsv)
    }
}
