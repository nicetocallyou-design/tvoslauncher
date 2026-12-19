package tv.glass.launcher.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream

/** Built-in wallpapers are generated procedurally (original artwork, zero APK weight). */
class WallpaperStore(private val ctx: Context, private val profileId: String = "main") {
    data class Builtin(val id: String, val name: String, val a: Int, val b: Int, val c: Int)

    val builtins = listOf(
        Builtin("aurora", "Aurora", 0xFF0B1B3A.toInt(), 0xFF1F6F8B.toInt(), 0xFF7B4FD1.toInt()),
        Builtin("dusk", "Dusk", 0xFF1A0F2E.toInt(), 0xFF8A3D6B.toInt(), 0xFFE0785A.toInt()),
        Builtin("ember", "Ember", 0xFF1B0A0A.toInt(), 0xFF7A1F1F.toInt(), 0xFFE8903A.toInt()),
        Builtin("ocean", "Ocean", 0xFF04141F.toInt(), 0xFF0B5C7A.toInt(), 0xFF3CC4C0.toInt()),
        Builtin("forest", "Forest", 0xFF06150E.toInt(), 0xFF1F5A3A.toInt(), 0xFF9CCB5C.toInt()),
        Builtin("graphite", "Graphite", 0xFF0C0D10.toInt(), 0xFF2A2D35.toInt(), 0xFF5C6475.toInt())
    )

    private val customFile: File
        get() = File(ctx.filesDir, if (profileId == "main") "wallpaper_custom.jpg" else "wallpaper_custom_$profileId.jpg")
    private val cache = object : LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun hasCustom(): Boolean = customFile.exists()

    fun nameOf(id: String): String = when (id) {
        "dynamic" -> "Dynamic"
        "custom" -> "Custom"
        else -> builtins.firstOrNull { it.id == id }?.name ?: "Aurora"
    }

    /** Turns "dynamic" / a missing custom file into a concrete wallpaper id. */
    fun resolve(id: String, tick: Int): String = when {
        id == "dynamic" -> builtins[tick % builtins.size].id
        id == "custom" && !hasCustom() -> "aurora"
        else -> id
    }

    fun load(id: String, w: Int, h: Int): Bitmap {
        val key = "$profileId/$id@${w}x$h@${if (id == "custom") customFile.lastModified() else 0L}"
        cache.get(key)?.let { return it }
        val bmp = (if (id == "custom") decodeCustom(w, h) else null)
            ?: render(builtins.firstOrNull { it.id == id } ?: builtins[0], w, h)
        cache.put(key, bmp)
        return bmp
    }

    private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)

    private fun render(b: Builtin, w: Int, h: Int): Bitmap {
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(b.a, b.a, b.b),
            floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        blob(c, w * 0.78f, h * 0.25f, w * 0.55f, b.c, 150)
        blob(c, w * 0.20f, h * 0.95f, w * 0.50f, b.b, 120)
        blob(c, w * 0.50f, h * 0.55f, w * 0.35f, b.c, 50)
        return bm
    }

    private fun blob(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(color, alpha), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
    }

    private fun decodeCustom(w: Int, h: Int): Bitmap? {
        val path = customFile.absolutePath
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2
        val src = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return coverCrop(src, w, h)
    }

    /** Scales to cover w x h and centre-crops. */
    private fun coverCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val s = Math.max(w / src.width.toFloat(), h / src.height.toFloat())
        val dw = src.width * s
        val dh = src.height * s
        Canvas(out).drawBitmap(src, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2),
            Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        return out
    }

    /** Call off the main thread. Stores a 1920x1080 cropped JPEG so the original URI is no longer needed. */
    fun saveCustom(uri: Uri): Boolean {
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            if (o.outWidth <= 0) return false
            var s = 1
            while (o.outWidth / (s * 2) >= 1920 && o.outHeight / (s * 2) >= 1080) s *= 2
            val src = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
            } ?: return false
            val out = coverCrop(src, 1920, 1080)
            FileOutputStream(customFile).use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            out.recycle()
            cache.evictAll()
            true
        } catch (e: Throwable) {
            false
        }
    }
}
