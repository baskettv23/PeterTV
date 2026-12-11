package com.petertv.app

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load

class PlaylistAdapter(
    private val onOpen: (Playlist) -> Unit,
    private val onMenu: (Playlist) -> Unit
) : RecyclerView.Adapter<PlaylistAdapter.VH>() {

    private var items: List<Playlist> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Playlist>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val badge: TextView = v.findViewById(R.id.badge)
        val name: TextView = v.findViewById(R.id.name)
        val info: TextView = v.findViewById(R.id.info)
        val error: TextView = v.findViewById(R.id.error)
        val menu: TextView = v.findViewById(R.id.menu)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_playlist, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val p = items[position]
        val color = Palette.at(position)
        Palette.glowCard(h.itemView, color, 20f)
        Palette.focusZoom(h.itemView, 1.03f)
        h.badge.background = Palette.gradientCircle(color, Palette.at(position + 1))
        h.badge.text = p.name.trim().take(1).uppercase()
        h.name.text = p.name
        h.info.setTextColor(color)
        h.info.text = if (p.lastUpdated == 0L) "Sin descargar todavía"
        else "${p.channelCount} canales · actualizada ${ago(p.lastUpdated)}"
        if (p.lastError != null) {
            h.error.visibility = View.VISIBLE
            h.error.text = "⚠ ${p.lastError}"
        } else {
            h.error.visibility = View.GONE
        }
        h.menu.background = Palette.circle(Palette.withAlpha(color, 0xCC))
        h.itemView.setOnClickListener { onOpen(p) }
        h.itemView.setOnLongClickListener { onMenu(p); true }
        h.menu.setOnClickListener { onMenu(p) }
    }
}

class GroupAdapter(private val onPick: (String) -> Unit) :
    RecyclerView.Adapter<GroupAdapter.VH>() {

    var items: List<Pair<String, Int>> = emptyList()
        private set
    var selected = 0
        private set

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Pair<String, Int>>, selectedKey: String) {
        items = list
        selected = list.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0)
        notifyDataSetChanged()
    }

    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_group, parent, false) as TextView)

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val (key, count) = items[position]
        val color = when (key) {
            ChannelsActivity.ALL -> Palette.YELLOW
            ChannelsActivity.FAVS -> Palette.ORANGE
            else -> Palette.forKey(key)
        }
        val label = when (key) {
            ChannelsActivity.ALL -> "Todos"
            ChannelsActivity.FAVS -> "★ Favoritos"
            else -> key
        }
        h.tv.text = "$label  $count"
        Palette.chip(h.tv, color)
        val isSel = position == selected
        h.tv.isSelected = isSel
        h.tv.setTextColor(if (isSel) Palette.BG else color)
        h.tv.setOnFocusChangeListener { _, has ->
            h.tv.setTextColor(if (has || h.bindingAdapterPosition == selected) Palette.BG else color)
        }
        h.tv.setOnClickListener {
            val pos = h.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
            val old = selected
            selected = pos
            notifyItemChanged(old)
            notifyItemChanged(pos)
            onPick(items[pos].first)
        }
    }
}

class ChannelAdapter(
    private val onClick: (Int) -> Unit,
    private val onLong: (Int) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {

    var items: List<Channel> = emptyList()
        private set

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Channel>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.logo)
        val num: TextView = v.findViewById(R.id.num)
        val fav: TextView = v.findViewById(R.id.fav)
        val name: TextView = v.findViewById(R.id.name)
        val group: TextView = v.findViewById(R.id.group)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        Palette.focusZoom(v, 1.08f)
        return VH(v)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val ch = items[position]
        val color = Palette.forKey(ch.group)
        Palette.card(h.itemView, color, 14f)
        h.name.text = ch.name
        h.num.text = (position + 1).toString()
        h.group.text = ch.group
        h.group.setTextColor(color)
        h.fav.visibility = if (PlaylistRepo.isFav(ch.url)) View.VISIBLE else View.GONE
        val logo: Any = ch.logo ?: R.drawable.ic_tv
        h.logo.load(logo) {
            crossfade(true)
            placeholder(R.drawable.ic_tv)
            error(R.drawable.ic_tv)
        }
        h.itemView.setOnClickListener {
            val pos = h.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onClick(pos)
        }
        h.itemView.setOnLongClickListener {
            val pos = h.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onLong(pos)
            true
        }
    }
}
