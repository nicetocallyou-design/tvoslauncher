package tv.glass.launcher.adapters

import android.view.KeyEvent
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import tv.glass.launcher.models.AppEntry
import tv.glass.launcher.settings.Prefs
import tv.glass.launcher.ui.AppCardView
import tv.glass.launcher.utils.dp

/** Optional per-app overlay: a caption replacing the label and a real playback progress fraction. */
class CardExtra(val caption: String?, val progress: Float?)

class AppAdapter(
    private val prefs: Prefs,
    private val tileW: Int,
    private val tileH: Int,
    private val banner: Boolean,
    private val labelSp: Float,
    private val cb: Callbacks
) : RecyclerView.Adapter<AppAdapter.VH>() {

    interface Callbacks {
        fun onOpen(a: AppEntry)
        fun onMenu(a: AppEntry)
        fun onFocused(a: AppEntry, source: AppAdapter)
    }

    class VH(val card: AppCardView) : RecyclerView.ViewHolder(card)

    var items: List<AppEntry> = emptyList()
        private set

    var extras: Map<String, CardExtra> = emptyMap()
        private set

    fun submit(l: List<AppEntry>, ex: Map<String, CardExtra> = emptyMap()) {
        val same = l == items && ex.size == extras.size && ex.all { (k, v) ->
            val o = extras[k]; o != null && o.caption == v.caption && o.progress == v.progress
        }
        if (same) return
        items = l
        extras = ex
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val card = AppCardView(ctx, prefs, ctx.dp(tileW), ctx.dp(tileH), banner, labelSp)
        card.layoutParams = RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.WRAP_CONTENT, RecyclerView.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(ctx.dp(10), 0, ctx.dp(10), 0) }
        val vh = VH(card)
        card.setOnClickListener {
            val p = vh.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) cb.onOpen(items[p])
        }
        card.setOnLongClickListener {
            val p = vh.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) { cb.onMenu(items[p]); true } else false
        }
        card.setOnKeyListener { _, code, ev ->
            if (ev.action == KeyEvent.ACTION_DOWN && (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_INFO)) {
                val p = vh.bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) { cb.onMenu(items[p]); true } else false
            } else false
        }
        card.focusCb = {
            val p = vh.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) cb.onFocused(items[p], this)
        }
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.card.bind(items[position], extras[items[position].pkg])
    }
}
