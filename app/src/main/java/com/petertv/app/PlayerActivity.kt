package com.petertv.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var overlay: View
    private lateinit var chName: TextView
    private lateinit var chInfo: TextView
    private lateinit var errorText: TextView

    private var channels: List<Channel> = emptyList()
    private var index = 0
    private var forcedHls = false

    private val handler = Handler(Looper.getMainLooper())
    private val hideOverlay = Runnable {
        if (!playerView.isControllerFullyVisible) overlay.visibility = View.GONE
    }

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            when (error.errorCode) {
                PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                    player?.seekToDefaultPosition()
                    player?.prepare()
                    return
                }
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> {
                    // Muchos enlaces IPTV son HLS sin ".m3u8" en la URL: reintenta como HLS
                    if (!forcedHls) {
                        forcedHls = true
                        play()
                        return
                    }
                }
            }
            errorText.text = "No se pudo reproducir este canal\n(${error.errorCodeName})\n\n▲ ▼ para cambiar de canal"
            errorText.visibility = View.VISIBLE
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) errorText.visibility = View.GONE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)

        channels = ChannelHolder.list
        if (channels.isEmpty()) {
            finish()
            return
        }
        index = intent.getIntExtra("index", 0).coerceIn(0, channels.lastIndex)

        playerView = findViewById(R.id.playerView)
        overlay = findViewById(R.id.overlay)
        chName = findViewById(R.id.chName)
        chInfo = findViewById(R.id.chInfo)
        errorText = findViewById(R.id.errorText)

        val btnPrev = findViewById<TextView>(R.id.btnPrev)
        val btnNext = findViewById<TextView>(R.id.btnNext)
        Palette.pill(btnPrev, Palette.PURPLE)
        Palette.pill(btnNext, Palette.PINK)
        btnPrev.setOnClickListener { zap(-1) }
        btnNext.setOnClickListener { zap(1) }

        playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            if (visibility == View.VISIBLE) {
                handler.removeCallbacks(hideOverlay)
                overlay.visibility = View.VISIBLE
            } else {
                overlay.visibility = View.GONE
            }
        })

        hideSystemBars()
    }

    override fun onStart() {
        super.onStart()
        if (channels.isEmpty()) return
        player = ExoPlayer.Builder(this).build().also {
            playerView.player = it
            it.addListener(listener)
        }
        play()
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
    }

    private fun play() {
        val p = player ?: return
        val ch = channels[index]
        errorText.visibility = View.GONE

        val headers = HashMap<String, String>()
        ch.referrer?.takeIf { it.isNotBlank() }?.let { headers["Referer"] = it }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ch.userAgent?.takeIf { it.isNotBlank() } ?: Net.UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(headers)
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))

        val lower = ch.url.lowercase()
        val builder = MediaItem.Builder().setUri(ch.url)
        when {
            forcedHls || lower.contains(".m3u8") || lower.contains("/hls/") ->
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            lower.contains(".mpd") -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
        }

        p.setMediaSource(factory.createMediaSource(builder.build()))
        p.prepare()
        p.playWhenReady = true
        showInfo()
    }

    private fun zap(delta: Int) {
        if (channels.isEmpty()) return
        index = Math.floorMod(index + delta, channels.size)
        forcedHls = false
        play()
    }

    private fun showInfo() {
        val ch = channels[index]
        chName.text = ch.name
        chName.setTextColor(Palette.forKey(ch.group))
        chInfo.text = "${index + 1} / ${channels.size}  ·  ${ch.group}"
        overlay.visibility = View.VISIBLE
        handler.removeCallbacks(hideOverlay)
        handler.postDelayed(hideOverlay, 4000)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
            }
            if (!playerView.isControllerFullyVisible) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> { zap(1); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { zap(-1); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        playerView.showController()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
