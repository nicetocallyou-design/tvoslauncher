package tv.glass.launcher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.animation.ValueAnimator
import android.animation.ArgbEvaluator
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import tv.glass.launcher.adapters.AppAdapter
import tv.glass.launcher.adapters.CardExtra
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.utils.dp

/** Cinematic overlay: dark gradients for legibility + an accent glow taken from the featured app. */
class ScrimView(ctx: Context) : View(ctx) {
    var dim = 0.12f
        set(v) { field = v; invalidate() }
    private var accentShown = 0xFF3A3F4A.toInt()
    private var animator: ValueAnimator? = null
    private val p = Paint()
    private var bottom: LinearGradient? = null
    private var left: LinearGradient? = null

    fun setAccent(target: Int, animate: Boolean) {
        animator?.cancel()
        if (!animate) { accentShown = target; invalidate(); return }
        val from = accentShown
        animator = ValueAnimator.ofObject(ArgbEvaluator(), from, target).apply {
            duration = 450
            addUpdateListener { accentShown = it.animatedValue as Int; invalidate() }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val base = if (Theme.light) 0xF4F5F7 else 0x000000
        val deep = if (Theme.light) 0xF4F5F7 else 0x050608
        bottom = LinearGradient(0f, h * 0.30f, 0f, h.toFloat(),
            intArrayOf(base, (0xD9 shl 24) or base, (0xF5 shl 24) or deep), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        left = LinearGradient(0f, 0f, w * 0.62f, 0f, (0xB3 shl 24) or base, base, Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val b = if (Theme.light) 0xF4F5F7 else 0x000000
        c.drawColor(Color.argb((dim * 255).toInt(), (b shr 16) and 255, (b shr 8) and 255, b and 255))
        p.shader = RadialGradient(w * 0.82f, h * 0.22f, w * 0.55f,
            (accentShown and 0x00FFFFFF) or (100 shl 24), 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = left; c.drawRect(0f, 0f, w, h, p)
        p.shader = bottom; c.drawRect(0f, 0f, w, h, p)
    }
}

/** Vertical page whose sections scroll to a tvOS-like position when focus enters them. */
class ScrollPage(ctx: Context) : ScrollView(ctx) {
    val content = LinearLayout(ctx)
    var scrolled: ((Int) -> Unit)? = null

    init {
        overScrollMode = OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        clipChildren = false
        clipToPadding = false
        isFocusable = false
        content.orientation = LinearLayout.VERTICAL
        content.clipChildren = false
        addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        super.requestChildFocus(child, focused)
        if (focused == null) return
        var v: View = focused
        while (v.parent != null && v.parent !== content) {
            v = v.parent as? View ?: return
        }
        val idx = content.indexOfChild(v)
        val top = v.top
        val y = if (idx <= 1) 0 else top - dp(110)
        post { smoothScrollTo(0, Math.max(0, y)) }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        scrolled?.invoke(t)
    }
}

/** Titled horizontal row of app cards. Hides itself when disabled or when there is nothing honest to show. */
class RowView(
    ctx: Context, prefs: Prefs, title: String, cb: AppAdapter.Callbacks,
    tileW: Int = 240, tileH: Int = 135, banner: Boolean = true, inset: Int = 72
) : LinearLayout(ctx) {
    private val hint = Glass.text(ctx, "", 16f, Glass.DIM)
    private val list = RecyclerView(ctx)
    val adapter = AppAdapter(prefs, tileW, tileH, banner, 15f, cb)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        val t = Glass.text(ctx, title, 24f, Glass.WHITE, "sans-serif-medium")
        t.setPadding(dp(inset), dp(8), 0, dp(4))
        addView(t)
        hint.setPadding(dp(inset), dp(8), 0, dp(24))
        addView(hint)
        list.layoutManager = LinearLayoutManager(ctx, LinearLayoutManager.HORIZONTAL, false)
        list.adapter = adapter
        list.clipToPadding = false
        list.clipChildren = false
        list.isFocusable = false
        list.itemAnimator = null
        list.overScrollMode = OVER_SCROLL_NEVER
        list.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        list.setPadding(dp(inset - 10), dp(14), dp(inset - 10), dp(34))
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun set(items: List<AppEntry>, emptyHint: String?, enabled: Boolean, extras: Map<String, CardExtra> = emptyMap()) {
        adapter.submit(items, extras)
        val has = items.isNotEmpty()
        visibility = if (!enabled || (!has && emptyHint == null)) GONE else VISIBLE
        list.visibility = if (has) VISIBLE else GONE
        hint.visibility = if (!has && emptyHint != null) VISIBLE else GONE
        hint.text = emptyHint ?: ""
    }
}

/** Full-screen grid page (Apps / Games) with an optional filter-chip row. */
class GridPage(ctx: Context, private val prefs: Prefs, cb: AppAdapter.Callbacks) : LinearLayout(ctx) {
    private val title = Glass.text(ctx, "", 36f, Glass.WHITE, "sans-serif-medium")
    private val sub = Glass.text(ctx, "", 16f, Glass.DIM)
    private val empty = Glass.text(ctx, "", 20f, Glass.DIM)
    private val list = RecyclerView(ctx)
    private val chipScroll = android.widget.HorizontalScrollView(ctx)
    private val chipRow = LinearLayout(ctx)
    private val chipViews = ArrayList<Pair<String, TextView>>()
    private var selectedChip = ""
    val adapter = AppAdapter(prefs, 124, 124, false, 14f, cb)

    init {
        orientation = VERTICAL
        setPadding(dp(72), dp(118), dp(52), 0)
        clipChildren = false
        clipToPadding = false
        addView(title)
        sub.setPadding(0, dp(6), 0, dp(6))
        addView(sub)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipScroll.clipChildren = false
        chipRow.clipChildren = false
        chipRow.setPadding(dp(4), dp(6), dp(4), dp(8))
        chipScroll.addView(chipRow)
        chipScroll.visibility = GONE
        addView(chipScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        empty.setPadding(0, dp(30), 0, 0)
        addView(empty)
        val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val cols = ((widthDp - 130f) / (124f + 20f)).toInt().coerceIn(4, 10)
        list.layoutManager = GridLayoutManager(ctx, cols)
        list.adapter = adapter
        list.clipToPadding = false
        list.clipChildren = false
        list.isFocusable = false
        list.itemAnimator = null
        list.overScrollMode = OVER_SCROLL_NEVER
        list.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        list.setPadding(0, dp(14), 0, dp(60))
        addView(list, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun paintChip(t: TextView, label: String, focused: Boolean) {
        val sel = label == selectedChip
        t.background = Glass.pill(
            if (focused) Glass.WHITE else if (sel) Glass.HILITE else Glass.adapt(0x33303338), dp(22))
        t.setTextColor(if (focused) Glass.DARK else Glass.WHITE)
        t.typeface = android.graphics.Typeface.create("sans-serif-medium", if (sel) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    }

    /** Filter chips. Picking one calls [onSelect]; the optional last chip runs [onRefresh] instead. */
    fun setChips(labels: List<String>, selected: String, onSelect: (String) -> Unit, onRefresh: (() -> Unit)?) {
        selectedChip = selected
        val all = if (onRefresh != null) labels + "Refresh" else labels
        if (all != chipViews.map { it.first }) {
            chipRow.removeAllViews()
            chipViews.clear()
            all.forEach { l ->
                val t = Glass.text(context, l, 17f, Glass.WHITE, "sans-serif-medium")
                t.setPadding(dp(22), dp(9), dp(22), dp(9))
                t.isFocusable = true
                t.isClickable = true
                t.setOnFocusChangeListener { _, f -> paintChip(t, l, f) }
                t.setOnClickListener {
                    if (l == "Refresh") onRefresh?.invoke()
                    else { selectedChip = l; onSelect(l); chipViews.forEach { paintChip(it.second, it.first, it.second.hasFocus()) } }
                }
                chipRow.addView(t, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
                chipViews.add(Pair(l, t))
            }
        }
        chipViews.forEach { paintChip(it.second, it.first, it.second.hasFocus()) }
        chipScroll.visibility = VISIBLE
    }

    fun set(items: List<AppEntry>, titleText: String, subText: String, emptyText: String) {
        title.text = titleText
        sub.text = subText
        adapter.submit(items)
        val has = items.isNotEmpty()
        list.visibility = if (has) VISIBLE else GONE
        empty.visibility = if (has) GONE else VISIBLE
        empty.text = emptyText
    }
}
