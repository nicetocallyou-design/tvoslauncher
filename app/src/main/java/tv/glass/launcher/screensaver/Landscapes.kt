package tv.glass.launcher.screensaver

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Random

/**
 * Original landscape artwork drawn in code (layered ridges, sun or moon, haze). Real photography can not
 * be bundled (size, licensing); user photo collections cover that case.
 */
object Landscapes {
    private class Pal(val skyTop: Int, val skyBottom: Int, val sun: Int, val ridges: IntArray, val night: Boolean)

    private val pals = listOf(
        Pal(0xFF1B2A5B.toInt(), 0xFFF2A65A.toInt(), 0xFFFFE0A3.toInt(),
            intArrayOf(0xFF8A5A7A.toInt(), 0xFF67476E.toInt(), 0xFF40325E.toInt(), 0xFF262148.toInt(), 0xFF120F2A.toInt()), false),
        Pal(0xFF070B24.toInt(), 0xFF2B3A78.toInt(), 0xFFE8ECFF.toInt(),
            intArrayOf(0xFF2E3C78.toInt(), 0xFF222E63.toInt(), 0xFF182250.toInt(), 0xFF0F1638.toInt(), 0xFF080C20.toInt()), true),
        Pal(0xFF3E7CC9.toInt(), 0xFFCDE6F6.toInt(), 0xFFFFFFFF.toInt(),
            intArrayOf(0xFF9FB8D4.toInt(), 0xFF7C98B8.toInt(), 0xFF587598.toInt(), 0xFF3C5675.toInt(), 0xFF243A52.toInt()), false),
        Pal(0xFF3A1D2B.toInt(), 0xFFE8774A.toInt(), 0xFFFFC27A.toInt(),
            intArrayOf(0xFFB5583F.toInt(), 0xFF8A4036.toInt(), 0xFF5F2E2E.toInt(), 0xFF3A2024.toInt(), 0xFF1D1117.toInt()), false),
        Pal(0xFF06201F.toInt(), 0xFF3FA08C.toInt(), 0xFFBDF5E0.toInt(),
            intArrayOf(0xFF2F7F73.toInt(), 0xFF22675F.toInt(), 0xFF174F4B.toInt(), 0xFF0E3735.toInt(), 0xFF071F1F.toInt()), true),
        Pal(0xFF2A3743.toInt(), 0xFFB4C0CB.toInt(), 0xFFF6F5EE.toInt(),
            intArrayOf(0xFFA6B3BF.toInt(), 0xFF8493A1.toInt(), 0xFF627384.toInt(), 0xFF435364.toInt(), 0xFF283441.toInt()), false)
    )

    fun render(seed: Int, w: Int, h: Int): Bitmap {
        val pal = pals[Math.floorMod(seed, pals.size)]
        val rnd = Random(seed * 7919L + 13L)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val wf = w.toFloat()
        val hf = h.toFloat()

        p.shader = LinearGradient(0f, 0f, 0f, hf * 0.78f, pal.skyTop, pal.skyBottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, hf, p)
        p.shader = null

        if (pal.night) {
            for (i in 0 until 150) {
                p.color = (((60 + rnd.nextInt(160)) shl 24) or 0x00FFFFFF)
                c.drawCircle(rnd.nextFloat() * wf, rnd.nextFloat() * hf * 0.6f, (0.6f + rnd.nextFloat() * 1.6f) * wf / 960f, p)
            }
        }

        val sx = wf * (0.22f + rnd.nextFloat() * 0.56f)
        val sy = hf * (0.30f + rnd.nextFloat() * 0.18f)
        p.shader = RadialGradient(sx, sy, wf * 0.34f, (pal.sun and 0x00FFFFFF) or (0x90 shl 24), pal.sun and 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, hf, p)
        p.shader = null
        p.color = pal.sun
        c.drawCircle(sx, sy, wf * 0.032f, p)

        for (i in pal.ridges.indices) {
            val base = hf * (0.52f + i * 0.09f)
            val amp = hf * (0.17f - i * 0.022f)
            p.color = pal.ridges[i]
            c.drawPath(ridge(rnd, wf, hf, base, amp), p)
        }

        p.shader = LinearGradient(0f, hf * 0.75f, 0f, hf, 0x00000000, 0x99000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, hf * 0.75f, wf, hf, p)
        return bmp
    }

    private fun ridge(rnd: Random, w: Float, h: Float, base: Float, amp: Float): Path {
        val f1 = 2f + rnd.nextFloat() * 2f
        val f2 = 5f + rnd.nextFloat() * 4f
        val f3 = 11f + rnd.nextFloat() * 8f
        val p1 = rnd.nextFloat() * 6.28f
        val p2 = rnd.nextFloat() * 6.28f
        val p3 = rnd.nextFloat() * 6.28f
        val path = Path()
        path.moveTo(0f, h)
        val steps = 64
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val n = Math.sin((t * f1 * 3.14159f + p1).toDouble()) * 0.55 +
                Math.sin((t * f2 * 3.14159f + p2).toDouble()) * 0.30 +
                Math.sin((t * f3 * 3.14159f + p3).toDouble()) * 0.15
            path.lineTo(t * w, base - amp * (0.5f + 0.5f * n.toFloat()))
        }
        path.lineTo(w, h)
        path.close()
        return path
    }
}
