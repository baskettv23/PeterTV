package com.petertv.app

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.File

/** Menú de actualización: listas, actualización automática y versión de la app. */
class UpdateActivity : AppCompatActivity() {

    private val statusViews = HashMap<String, TextView>()
    private lateinit var appStatus: TextView
    private lateinit var appProgress: ProgressBar
    private lateinit var btnDownload: TextView
    private lateinit var btnCheck: TextView
    private var downloaded: File? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlaylistRepo.init(this)
        setContentView(R.layout.activity_update)
        Palette.rainbowText(findViewById(R.id.title))

        // ---- Listas ----
        val btnAll = findViewById<TextView>(R.id.btnAll)
        Palette.pill(btnAll, Palette.GREEN)
        btnAll.setOnClickListener { updateAll(btnAll) }
        buildRows()

        // ---- Automática ----
        val group = findViewById<RadioGroup>(R.id.autoGroup)
        val labels = arrayOf(
            "Nunca (solo manual)",
            "Cada vez que abro la app",
            "Cada 6 horas (en segundo plano)",
            "Cada 12 horas (en segundo plano)",
            "Cada 24 horas (en segundo plano)"
        )
        val current = PlaylistRepo.autoMode
        labels.forEachIndexed { i, label ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                textSize = 15f
                setTextColor(0xFFFFFFFF.toInt())
                buttonTintList = ColorStateList.valueOf(Palette.CYAN)
                isChecked = i == current
                setPadding(12, 14, 12, 14)
            }
            rb.setOnClickListener {
                PlaylistRepo.autoMode = i
                UpdateWorker.schedule(this, i)
                toast("Actualización automática: $label")
            }
            group.addView(rb)
        }

        // ---- App ----
        findViewById<TextView>(R.id.appVersion).text =
            "Versión instalada: ${BuildConfig.VERSION_NAME}"
        appStatus = findViewById(R.id.appStatus)
        appProgress = findViewById(R.id.appProgress)
        btnCheck = findViewById(R.id.btnCheck)
        btnDownload = findViewById(R.id.btnDownload)
        Palette.pill(btnCheck, Palette.PURPLE)
        Palette.pill(btnDownload, Palette.YELLOW)
        btnCheck.setOnClickListener { checkApp(autoDownload = false) }

        if (intent.getBooleanExtra("autoDownload", false)) checkApp(autoDownload = true)
    }

    private fun buildRows() {
        val rows = findViewById<LinearLayout>(R.id.rows)
        rows.removeAllViews()
        statusViews.clear()
        val lists = PlaylistRepo.playlists()
        if (lists.isEmpty()) {
            rows.addView(TextView(this).apply {
                text = "No tienes listas todavía."
                setTextColor(Palette.MUTED)
                setPadding(0, 12, 0, 12)
            })
            return
        }
        lists.forEachIndexed { i, p ->
            val row = layoutInflater.inflate(R.layout.item_update_row, rows, false)
            val color = Palette.at(i)
            Palette.card(row, color, 16f)
            row.findViewById<TextView>(R.id.name).text = p.name
            val status = row.findViewById<TextView>(R.id.status)
            statusViews[p.id] = status
            showStatus(p, status)
            val btn = row.findViewById<TextView>(R.id.btn)
            Palette.pill(btn, color)
            btn.setOnClickListener { updateOne(p) }
            rows.addView(row)
        }
    }

    private fun showStatus(p: Playlist, tv: TextView) {
        when {
            p.lastError != null -> {
                tv.text = "⚠ ${p.lastError}"
                tv.setTextColor(Palette.PINK)
            }
            p.lastUpdated == 0L -> {
                tv.text = "Sin descargar todavía"
                tv.setTextColor(Palette.MUTED)
            }
            else -> {
                tv.text = "${p.channelCount} canales · ${ago(p.lastUpdated)}"
                tv.setTextColor(Palette.GREEN)
            }
        }
    }

    private suspend fun refreshWithStatus(p: Playlist) {
        val tv = statusViews[p.id]
        tv?.text = "Actualizando…"
        tv?.setTextColor(Palette.YELLOW)
        val r = PlaylistRepo.refresh(p)
        if (tv != null) {
            if (r.isSuccess) {
                tv.text = "✔ ${r.getOrNull()} canales · ahora mismo"
                tv.setTextColor(Palette.GREEN)
            } else {
                tv.text = "✖ ${r.exceptionOrNull()?.message}"
                tv.setTextColor(Palette.PINK)
            }
        }
    }

    private fun updateOne(p: Playlist) {
        lifecycleScope.launch { refreshWithStatus(p) }
    }

    private fun updateAll(btn: TextView) {
        if (busy) return
        val lists = PlaylistRepo.playlists()
        if (lists.isEmpty()) {
            toast("Primero agrega una lista")
            return
        }
        busy = true
        btn.isEnabled = false
        lifecycleScope.launch {
            var ok = 0
            for (p in lists) {
                refreshWithStatus(p)
                if (p.lastError == null) ok++
            }
            PlaylistRepo.lastAutoRun = System.currentTimeMillis()
            busy = false
            btn.isEnabled = true
            toast("Listo: $ok de ${lists.size} listas actualizadas")
        }
    }

    private fun checkApp(autoDownload: Boolean) {
        appStatus.text = "Buscando actualizaciones…"
        appStatus.setTextColor(Palette.YELLOW)
        btnDownload.visibility = View.GONE
        lifecycleScope.launch {
            try {
                val rel = AppUpdater.latest()
                when {
                    rel == null -> {
                        appStatus.text = "Todavía no hay versiones publicadas"
                        appStatus.setTextColor(Palette.MUTED)
                    }
                    rel.code <= BuildConfig.VERSION_CODE -> {
                        appStatus.text = "✔ Tienes la última versión"
                        appStatus.setTextColor(Palette.GREEN)
                    }
                    else -> {
                        appStatus.text = "Nueva versión disponible: ${rel.name}"
                        appStatus.setTextColor(Palette.CYAN)
                        btnDownload.text = "⬇ Descargar e instalar"
                        btnDownload.visibility = View.VISIBLE
                        btnDownload.setOnClickListener { download(rel) }
                        btnDownload.requestFocus()
                        if (autoDownload) download(rel)
                    }
                }
            } catch (e: Exception) {
                appStatus.text = "No se pudo buscar: ${e.message}"
                appStatus.setTextColor(Palette.PINK)
            }
        }
    }

    private fun download(rel: AppUpdater.Release) {
        downloaded?.let {
            AppUpdater.install(this, it)
            return
        }
        if (busy) return
        busy = true
        btnDownload.isEnabled = false
        appProgress.visibility = View.VISIBLE
        appProgress.progress = 0
        lifecycleScope.launch {
            try {
                val f = AppUpdater.download(this@UpdateActivity, rel.apkUrl) { pct ->
                    runOnUiThread {
                        appProgress.progress = pct
                        appStatus.text = "Descargando… $pct%"
                    }
                }
                downloaded = f
                appStatus.text = "Descarga completa ✔"
                appStatus.setTextColor(Palette.GREEN)
                btnDownload.text = "📦 Instalar"
                AppUpdater.install(this@UpdateActivity, f)
            } catch (e: Exception) {
                appStatus.text = "Error al descargar: ${e.message}"
                appStatus.setTextColor(Palette.PINK)
            } finally {
                busy = false
                btnDownload.isEnabled = true
                appProgress.visibility = View.GONE
            }
        }
    }
}
