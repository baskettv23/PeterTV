package com.petertv.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: PlaylistAdapter
    private lateinit var empty: View
    private lateinit var listsHeader: TextView
    private lateinit var statLists: TextView
    private lateinit var statChannels: TextView
    private var urlField: EditText? = null

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            urlField?.setText(uri.toString())
        }
    }

    companion object {
        private var autoRanThisSession = false
        private var appUpdateChecked = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlaylistRepo.init(this)
        setContentView(R.layout.activity_main)

        findViewById<View>(R.id.rainbowTop).background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, Palette.ALL
        )
        findViewById<View>(R.id.headerDot).background =
            Palette.gradientCircle(Palette.CYAN, Palette.PURPLE)
        findViewById<TextView>(R.id.greeting).text = greeting()
        Palette.gradient(
            findViewById(R.id.hero),
            intArrayOf(Palette.PURPLE, Palette.PINK, Palette.ORANGE),
            22f,
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            focusable = false
        )
        statLists = findViewById(R.id.statLists)
        statChannels = findViewById(R.id.statChannels)
        val btnAdd = findViewById<View>(R.id.btnAdd)
        val btnUpdate = findViewById<View>(R.id.btnUpdate)
        Palette.gradient(btnAdd, intArrayOf(Palette.PINK, Palette.ORANGE))
        Palette.gradient(btnUpdate, intArrayOf(Palette.CYAN, Palette.GREEN))
        btnAdd.setOnClickListener { showEditDialog(null) }
        btnUpdate.setOnClickListener { startActivity(Intent(this, UpdateActivity::class.java)) }

        empty = findViewById(R.id.empty)
        listsHeader = findViewById(R.id.listsHeader)
        Palette.card(empty, Palette.PURPLE, 24f)
        findViewById<android.widget.ImageView>(R.id.emptyIcon).setColorFilter(Palette.CYAN)
        val btnEmptyAdd = findViewById<TextView>(R.id.btnEmptyAdd)
        Palette.pill(btnEmptyAdd, Palette.PINK)
        btnEmptyAdd.setOnClickListener { showEditDialog(null) }
        val rv = findViewById<RecyclerView>(R.id.list)
        rv.layoutManager = GridLayoutManager(this, spanFor(380))
        adapter = PlaylistAdapter(onOpen = { open(it) }, onMenu = { showOptions(it) })
        rv.adapter = adapter

        maybeAutoRefresh()
        maybeCheckAppUpdate()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun greeting(): String {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when (h) {
            in 5..11 -> "¡Buenos días! ☀️"
            in 12..18 -> "¡Buenas tardes! 🌤️"
            else -> "¡Buenas noches! 🌙"
        }
    }

    private fun spanFor(itemDp: Int): Int {
        val dm = resources.displayMetrics
        return ((dm.widthPixels / dm.density) / itemDp).toInt().coerceAtLeast(1)
    }

    private fun reload() {
        val l = PlaylistRepo.playlists()
        adapter.submit(l)
        empty.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE
        listsHeader.visibility = if (l.isEmpty()) View.GONE else View.VISIBLE
        statLists.text = l.size.toString()
        statChannels.text = String.format(java.util.Locale.US, "%,d", l.sumOf { it.channelCount })
        listsHeader.text = if (l.size == 1) "MI LISTA" else "MIS LISTAS · ${l.size}"
    }

    private fun open(p: Playlist) {
        startActivity(Intent(this, ChannelsActivity::class.java).putExtra("id", p.id))
    }

    private fun showOptions(p: Playlist) {
        AlertDialog.Builder(this)
            .setTitle(p.name)
            .setItems(arrayOf("↻ Actualizar ahora", "✎ Editar", "✖ Eliminar")) { _, which ->
                when (which) {
                    0 -> refreshOne(p)
                    1 -> showEditDialog(p)
                    2 -> confirmDelete(p)
                }
            }
            .show()
    }

    private fun refreshOne(p: Playlist) {
        toast("Actualizando ${p.name}…")
        lifecycleScope.launch {
            val r = PlaylistRepo.refresh(p)
            r.onSuccess { toast("${p.name}: $it canales") }
            r.onFailure { toast("Error: ${it.message}") }
            reload()
        }
    }

    private fun confirmDelete(p: Playlist) {
        AlertDialog.Builder(this)
            .setTitle("Eliminar lista")
            .setMessage("¿Eliminar «${p.name}»?")
            .setPositiveButton("Eliminar") { _, _ ->
                PlaylistRepo.delete(p.id)
                reload()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showEditDialog(existing: Playlist?) {
        val v = layoutInflater.inflate(R.layout.dialog_playlist, null)
        val name = v.findViewById<EditText>(R.id.inName)
        val url = v.findViewById<EditText>(R.id.inUrl)
        val pick = v.findViewById<TextView>(R.id.btnPick)
        Palette.pill(pick, Palette.ORANGE)
        urlField = url
        if (existing != null) {
            name.setText(existing.name)
            url.setText(existing.url)
        }
        pick.setOnClickListener {
            try {
                pickFile.launch(arrayOf("*/*"))
            } catch (e: Exception) {
                toast("Este equipo no tiene selector de archivos")
            }
        }
        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Agregar lista M3U" else "Editar lista")
            .setView(v)
            .setPositiveButton("Guardar") { _, _ ->
                val u = url.text.toString().trim()
                var n = name.text.toString().trim()
                if (u.isEmpty()) {
                    toast("Escribe el enlace de la lista")
                    return@setPositiveButton
                }
                if (n.isEmpty()) n = "Lista ${PlaylistRepo.playlists().size + 1}"
                val p = if (existing == null) {
                    PlaylistRepo.add(n, u)
                } else {
                    existing.name = n
                    existing.url = u
                    PlaylistRepo.update(existing)
                    existing
                }
                reload()
                refreshOne(p)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun maybeAutoRefresh() {
        val mode = PlaylistRepo.autoMode
        if (mode == 0 || autoRanThisSession) return
        if (System.currentTimeMillis() - PlaylistRepo.lastAutoRun < PlaylistRepo.intervalMs(mode)) return
        val lists = PlaylistRepo.playlists()
        if (lists.isEmpty()) return
        autoRanThisSession = true
        lifecycleScope.launch {
            for (p in lists) PlaylistRepo.refresh(p)
            PlaylistRepo.lastAutoRun = System.currentTimeMillis()
            reload()
            toast("Listas actualizadas ✔")
        }
    }

    private fun maybeCheckAppUpdate() {
        if (appUpdateChecked) return
        appUpdateChecked = true
        lifecycleScope.launch {
            val rel = try {
                AppUpdater.latest()
            } catch (e: Exception) {
                null
            }
            if (rel == null || rel.code <= BuildConfig.VERSION_CODE || isFinishing) return@launch
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Nueva versión ${rel.name}")
                .setMessage("Hay una actualización de PeterTV disponible.")
                .setPositiveButton("Actualizar") { _, _ ->
                    startActivity(
                        Intent(this@MainActivity, UpdateActivity::class.java)
                            .putExtra("autoDownload", true)
                    )
                }
                .setNegativeButton("Luego", null)
                .show()
        }
    }
}
