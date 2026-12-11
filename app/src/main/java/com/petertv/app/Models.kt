package com.petertv.app

import android.content.Context
import android.widget.Toast
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class Playlist(
    val id: String,
    var name: String,
    var url: String,
    var lastUpdated: Long = 0L,
    var channelCount: Int = 0,
    var lastError: String? = null
)

data class Channel(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val userAgent: String?,
    val referrer: String?
)

/** Lista que se está reproduciendo (para cambiar de canal en el reproductor). */
object ChannelHolder {
    var list: List<Channel> = emptyList()
}

object Net {
    const val UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 PeterTV"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

fun ago(ts: Long): String {
    if (ts <= 0L) return "nunca"
    val min = (System.currentTimeMillis() - ts) / 60_000L
    return when {
        min < 1 -> "ahora mismo"
        min < 60 -> "hace $min min"
        min < 60 * 24 -> "hace ${min / 60} h"
        else -> "hace ${min / (60 * 24)} días"
    }
}
