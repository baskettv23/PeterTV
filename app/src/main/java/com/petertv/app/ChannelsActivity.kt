package com.petertv.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChannelsActivity : AppCompatActivity() {

    companion object {
        const val ALL = "\u0000todos"
        const val FAVS = "\u0000favoritos"
    }

    private lateinit var playlist: Playlist
    private lateinit var groupAdapter: GroupAdapter
    private lateinit var channelAdapter: ChannelAdapter
    private lateinit var progress: ProgressBar
    private lateinit var empty: TextView
    private lateinit var count: TextView

    private var all: List<Channel> = emptyList()
    private var group = ALL
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlaylistRepo.init(this)
        val id = intent.getStringExtra("id")
        val p = id?.let { PlaylistRepo.get(it) }
        if (p == null) {
            finish()
            return
        }
        playlist = p
        setContentView(R.layout.activity_channels)

        val title = findViewById<TextView>(R.id.title)
        title.text = playlist.name
        Palette.rainbowText(title)
        progress = findViewById(R.id.progress)
        empty = findViewById(R.id.empty)
        count = findViewById(R.id.count)

        val btnRefresh = findViewById<TextView>(R.id.btnRefresh)
        Palette.pill(btnRefresh, Palette.GREEN)
        btnRefresh.setOnClickListener { load(force = true) }

        val search = findViewById<EditText>(R.id.search)
        Palette.card(search, Palette.CYAN, 12f)
        search.doAfterTextChanged {
            query = it?.toString()?.trim().orEmpty()
            applyFilter()
        }

        groupAdapter = GroupAdapter { key ->
            group = key
            applyFilter()
        }
        findViewById<RecyclerView>(R.id.groups).apply {
            layoutManager = LinearLayoutManager(this@ChannelsActivity, RecyclerView.HORIZONTAL, false)
            adapter = groupAdapter
        }

        channelAdapter = ChannelAdapter(onClick = { play(it) }, onLong = { toggleFav(it) })
        val dm = resources.displayMetrics
        val span = ((dm.widthPixels / dm.density) / 140f).toInt().coerceAtLeast(2)
        findViewById<RecyclerView>(R.id.channels).apply {
            layoutManager = GridLayoutManager(this@ChannelsActivity, span)
            adapter = channelAdapter
            setItemViewCacheSize(30)
        }

        load(force = false)
    }

    private fun load(force: Boolean) {
        progress.visibility = View.VISIBLE
        empty.visibility = View.GONE
        lifecycleScope.launch {
            if (force || !PlaylistRepo.hasCache(playlist.id)) {
                toast("Descargando lista…")
                val r = PlaylistRepo.refresh(playlist)
                r.onFailure { toast("No se pudo descargar: ${it.message}") }
                r.onSuccess { toast("✔ $it canales") }
            }
            all = withContext(Dispatchers.Default) { PlaylistRepo.channels(playlist.id) }
            buildGroups()
            applyFilter()
            progress.visibility = View.GONE
        }
    }

    private fun buildGroups() {
        val counts = LinkedHashMap<String, Int>()
        for (c in all) counts[c.group] = (counts[c.group] ?: 0) + 1
        val favCount = all.count { PlaylistRepo.isFav(it.url) }
        val items = ArrayList<Pair<String, Int>>()
        items.add(ALL to all.size)
        items.add(FAVS to favCount)
        for ((k, v) in counts) items.add(k to v)
        if (items.none { it.first == group }) group = ALL
        groupAdapter.submit(items, group)
    }

    private fun applyFilter() {
        val list = all.filter { ch ->
            val inGroup = when (group) {
                ALL -> true
                FAVS -> PlaylistRepo.isFav(ch.url)
                else -> ch.group == group
            }
            inGroup && (query.isEmpty() || ch.name.contains(query, ignoreCase = true))
        }
        channelAdapter.submit(list)
        count.text = "${list.size} canales"
        empty.visibility = if (list.isEmpty() && progress.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        if (list.isEmpty() && all.isNotEmpty()) empty.visibility = View.VISIBLE
    }

    private fun play(index: Int) {
        ChannelHolder.list = channelAdapter.items
        startActivity(Intent(this, PlayerActivity::class.java).putExtra("index", index))
    }

    private fun toggleFav(index: Int) {
        val ch = channelAdapter.items.getOrNull(index) ?: return
        val nowFav = PlaylistRepo.toggleFav(ch.url)
        toast(if (nowFav) "★ Añadido a favoritos" else "Quitado de favoritos")
        buildGroups()
        if (group == FAVS) applyFilter() else channelAdapter.notifyItemChanged(index)
    }
}
