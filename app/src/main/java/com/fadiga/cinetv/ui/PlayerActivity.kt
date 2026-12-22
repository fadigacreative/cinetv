package com.fadiga.cinetv.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.PlayerView
import com.fadiga.cinetv.CineApp
import com.fadiga.cinetv.data.Http
import com.fadiga.cinetv.data.PLAYER_UA
import com.fadiga.cinetv.data.Progress

/** Um item da fila de reprodução. */
data class PlayItem(
    val url: String,
    val title: String,
    val progressId: String? = null,
    val kind: String = "movie",
    val titleStream: Int = 0,
    val streamId: String = "",
    val ext: String? = null,
)

object Playback {
    private var pending: List<PlayItem> = emptyList()

    fun play(ctx: Context, items: List<PlayItem>, index: Int = 0, live: Boolean = false, startMs: Long = 0) {
        if (items.isEmpty()) return
        val app = CineApp.instance
        if (app.prefs.externalPlayer && !live) {
            openExternal(ctx, items[index])
            return
        }
        pending = items
        app.repo.playerOpen.set(true)
        ctx.startActivity(
            Intent(ctx, PlayerActivity::class.java)
                .putExtra("index", index).putExtra("live", live).putExtra("startMs", startMs),
        )
    }

    fun openExternal(ctx: Context, item: PlayItem) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(item.url), "video/*")
            .putExtra("title", item.title)
        try {
            CineApp.instance.repo.playerOpen.set(true)
            ctx.startActivity(Intent.createChooser(i, "Abrir com"))
        } catch (e: Exception) {
            Toast.makeText(ctx, "Nenhum player externo instalado", Toast.LENGTH_LONG).show()
        }
    }

    fun take(): List<PlayItem> = pending
}

@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {
    private lateinit var player: ExoPlayer
    private lateinit var view: PlayerView
    private lateinit var banner: android.widget.TextView
    private val hideBanner = Runnable { banner.visibility = android.view.View.GONE }
    private var items: List<PlayItem> = emptyList()
    private var live = false
    /** canal atual (na TV ao vivo só um canal é carregado por vez) */
    private var liveIdx = 0
    private var retries = 0
    private val handler = Handler(Looper.getMainLooper())
    private val saver = object : Runnable {
        override fun run() {
            saveProgress()
            handler.postDelayed(this, 15_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        items = Playback.take()
        if (items.isEmpty()) { finish(); return }
        live = intent.getBooleanExtra("live", false)
        val index = intent.getIntExtra("index", 0).coerceIn(0, items.size - 1)
        val startMs = intent.getLongExtra("startMs", 0)

        val dataSource = OkHttpDataSource.Factory(Http.client).setUserAgent(PLAYER_UA)
        val extractors = DefaultExtractorsFactory()
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
            .setConstantBitrateSeekingEnabled(true)
        val loadControl = DefaultLoadControl.Builder()
            // começa com 1 s de vídeo e limita a memória: aparelhos com 1 GB não aguentam reservas grandes
            .setBufferDurationsMs(15_000, 40_000, 1_000, 2_500)
            .setTargetBufferBytes(28 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource, extractors))
            .setLoadControl(loadControl)
            .build()

        view = PlayerView(this).apply {
            this.player = this@PlayerActivity.player
            keepScreenOn = true
            controllerShowTimeoutMs = 4000
            setShowNextButton(!live && items.size > 1)
            setShowPreviousButton(false)
            setShowSubtitleButton(true)
            if (live) {
                // TV ao vivo: sem controles nem tela cinza ao trocar de canal; mantém o último quadro
                useController = false
                setKeepContentOnPlayerReset(true)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            }
        }
        banner = android.widget.TextView(this).apply {
            setTextColor(android.graphics.Color.WHITE)
            textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            val d = resources.displayMetrics.density
            setPadding((24 * d).toInt(), (14 * d).toInt(), (28 * d).toInt(), (14 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xCC0B0D12.toInt()); cornerRadius = 14 * d
                setStroke((1 * d).toInt(), 0x407C5CFF)
            }
            visibility = android.view.View.GONE
        }
        val root = android.widget.FrameLayout(this)
        root.addView(view)
        root.addView(banner, android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM or android.view.Gravity.START,
        ).apply { val d = resources.displayMetrics.density; setMargins((48 * d).toInt(), 0, 0, (40 * d).toInt()) })
        setContentView(root)

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition(); player.prepare(); return
                }
                if (retries++ < 3) {
                    val pos = player.currentPosition
                    handler.postDelayed({
                        if (!live) player.seekTo(pos)
                        player.prepare(); player.play()
                    }, 1500L * retries)
                } else {
                    Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                retries = 0
                mediaItem?.mediaMetadata?.title?.let {
                    if (!live && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) toast(it.toString())
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) retries = 0
            }
        })

        if (live) {
            liveIdx = index
            player.setMediaItem(media(items[index]))
        } else player.setMediaItems(items.map { media(it) }, index, startMs)
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.playWhenReady = true
        player.prepare()
        if (live) showBanner()
        handler.postDelayed(saver, 15_000)
    }

    /** Faixa discreta com número e nome do canal (some sozinha). */
    private fun showBanner() {
        val idx = liveIdx
        val it = items.getOrNull(idx) ?: return
        banner.text = if (items.size > 1) "${idx + 1}   ${it.title}" else it.title
        banner.visibility = android.view.View.VISIBLE
        handler.removeCallbacks(hideBanner)
        handler.postDelayed(hideBanner, 3500)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (live && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> { showBanner(); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(1); return true }
            }
        }
        return view.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    }

    private fun zap(dir: Int) {
        val n = items.size
        if (n <= 1) return
        liveIdx = ((liveIdx + dir) % n + n) % n
        retries = 0
        showBanner()
        // apertos seguidos: só abre o canal em que o usuário parar
        handler.removeCallbacks(openChannel)
        handler.postDelayed(openChannel, 250)
    }

    private fun media(it: PlayItem) = MediaItem.Builder().setUri(it.url).setMediaId(it.url)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build()).build()

    private val openChannel = Runnable {
        player.setMediaItem(media(items[liveIdx]))
        player.prepare()
        player.play()
    }

    private fun saveProgress() {
        if (live || !::player.isInitialized) return
        val idx = player.currentMediaItemIndex
        val it = items.getOrNull(idx) ?: return
        val pid = it.progressId ?: return
        val dur = player.duration
        if (dur <= 0 || dur == C.TIME_UNSET) return
        CineApp.instance.watch.saveProgress(
            Progress(
                id = pid, kind = it.kind, titleStream = it.titleStream, streamId = it.streamId, ext = it.ext,
                label = it.title, pos = player.currentPosition, dur = dur, at = System.currentTimeMillis(),
            ),
        )
    }

    override fun onPause() {
        super.onPause()
        saveProgress()
        if (::player.isInitialized) player.pause()
    }

    override fun onResume() {
        super.onResume()
        if (::player.isInitialized) player.play()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::player.isInitialized) {
            saveProgress()
            player.release()
        }
        super.onDestroy()
    }
}
