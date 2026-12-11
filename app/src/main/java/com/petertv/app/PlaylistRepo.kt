package com.petertv.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

object PlaylistRepo {
    private lateinit var ctx: Context
    private var favCache: MutableSet<String>? = null

    fun init(c: Context) {
        if (!::ctx.isInitialized) ctx = c.applicationContext
    }

    private val prefs get() = ctx.getSharedPreferences("petertv", Context.MODE_PRIVATE)

    // ---------- Listas ----------

    @Synchronized
    fun playlists(): MutableList<Playlist> {
        val arr = try {
            JSONArray(prefs.getString("playlists", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        val out = ArrayList<Playlist>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Playlist(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    url = o.getString("url"),
                    lastUpdated = o.optLong("updated"),
                    channelCount = o.optInt("count"),
                    lastError = o.optString("error").ifEmpty { null }
                )
            )
        }
        return out
    }

    @Synchronized
    private fun saveAll(list: List<Playlist>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("url", p.url)
                    .put("updated", p.lastUpdated)
                    .put("count", p.channelCount)
                    .put("error", p.lastError ?: "")
            )
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
    }

    fun get(id: String): Playlist? = playlists().find { it.id == id }

    @Synchronized
    fun add(name: String, url: String): Playlist {
        val p = Playlist(UUID.randomUUID().toString().take(8), name, url)
        val l = playlists()
        l.add(p)
        saveAll(l)
        return p
    }

    @Synchronized
    fun update(p: Playlist) {
        val l = playlists()
        val i = l.indexOfFirst { it.id == p.id }
        if (i >= 0) {
            l[i] = p
            saveAll(l)
        }
    }

    @Synchronized
    fun delete(id: String) {
        saveAll(playlists().filter { it.id != id })
        file(id).delete()
    }

    private fun file(id: String) = File(ctx.filesDir, "pl_$id.m3u")

    fun hasCache(id: String) = file(id).exists()

    fun channels(id: String): List<Channel> {
        val f = file(id)
        return if (f.exists()) M3uParser.parse(f.readText()) else emptyList()
    }

    /** Descarga la lista de nuevo y guarda una copia local. */
    suspend fun refresh(p: Playlist): Result<Int> = withContext(Dispatchers.IO) {
        val r = runCatching {
            val text = fetch(p.url)
            val n = M3uParser.parse(text).size
            if (n == 0) throw IOException("la lista no tiene canales válidos")
            file(p.id).writeText(text)
            n
        }
        r.onSuccess {
            p.channelCount = it
            p.lastUpdated = System.currentTimeMillis()
            p.lastError = null
        }.onFailure {
            p.lastError = it.message ?: it.javaClass.simpleName
        }
        update(p)
        r
    }

    private fun fetch(url: String): String {
        if (url.startsWith("content://") || url.startsWith("file://")) {
            val input = ctx.contentResolver.openInputStream(Uri.parse(url))
                ?: throw IOException("no se pudo abrir el archivo")
            return input.use { it.readBytes().toString(Charsets.UTF_8) }
        }
        val req = Request.Builder().url(url).header("User-Agent", Net.UA).build()
        Net.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("el servidor respondió ${resp.code}")
            return resp.body?.string() ?: throw IOException("respuesta vacía")
        }
    }

    // ---------- Favoritos ----------

    @Synchronized
    private fun favs(): MutableSet<String> {
        val c = favCache
        if (c != null) return c
        val s = HashSet(prefs.getStringSet("favs", emptySet()) ?: emptySet())
        favCache = s
        return s
    }

    fun isFav(url: String) = favs().contains(url)

    @Synchronized
    fun toggleFav(url: String): Boolean {
        val s = favs()
        val now = if (s.contains(url)) { s.remove(url); false } else { s.add(url); true }
        prefs.edit().putStringSet("favs", HashSet(s)).apply()
        return now
    }

    // ---------- Ajustes de actualización ----------

    /** 0 = nunca, 1 = al abrir la app, 2 = cada 6 h, 3 = cada 12 h, 4 = cada 24 h */
    var autoMode: Int
        get() = prefs.getInt("autoMode", 1)
        set(v) = prefs.edit().putInt("autoMode", v).apply()

    var lastAutoRun: Long
        get() = prefs.getLong("lastAutoRun", 0L)
        set(v) = prefs.edit().putLong("lastAutoRun", v).apply()

    fun intervalMs(mode: Int): Long = when (mode) {
        2 -> 6 * 3_600_000L
        3 -> 12 * 3_600_000L
        4 -> 24 * 3_600_000L
        else -> 0L
    }
}
