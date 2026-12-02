package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.MediaPlayer.OnCompletionListener
import android.media.MediaPlayer.OnPreparedListener
import android.media.MediaPlayer.OnSeekCompleteListener
import android.media.MediaPlayer.OnVideoSizeChangedListener
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.main.UrlHeaders.requestHeadersFor

class MyPlayerView(context: Context) : TextureView(context) {
    var ctx: Context? = context
    var mainHandler: Handler?
    var playerListener: PlayerViewListener? = null
    var mediaUri: Uri? = null
    var referer: String? = null
    var userAgentText: String? = null
    var texture: SurfaceTexture? = null
    var playSurface: Surface? = null
    var player: MediaPlayer? = null
    private var prepareJob: Job? = null
    private val scope = ownerScope()
    var prepared: Boolean = false
    var progressOn: Boolean = false
    var resumeAfterSeek: Boolean = false
    var seekPos: Int = 0
    var lastWidth: Int = 0
    var lastHeight: Int = 0
    var lastVideoWidth: Int = 0
    var lastVideoHeight: Int = 0
    var oldPlayer: MediaPlayer? = null

    private fun surfaceListener(): SurfaceTextureListener {
        fun releaseSurfaceStep(): Runnable {
            fun openMediaStep() {
                open(mediaUri, referer, userAgentText)
            }
            return Runnable {
                val surfaceTexture = texture
                texture = null
                if (surfaceTexture != null) {
                    playSurface = Surface(surfaceTexture)
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post { openMediaStep() }
                }
            }
        }
        return object : SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                texture = surfaceTexture
                val handler = mainHandler ?: return
                handler.post(releaseSurfaceStep())
            }

            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                texture = null
                playSurface = null
                return false
            }

            override fun onSurfaceTextureSizeChanged(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                fitSize()
            }

            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
                val playerViewListener = playerListener ?: return
                progressOn = false
                playerViewListener.onPlaying(false)
            }
        }
    }

    private fun reportErrorTask(): Runnable {
        fun reportError() {
            playerListener?.onCompleted()
        }
        return Runnable {
            player?.let { mediaPlayer ->
                try {
                    mediaPlayer.reset()
                } catch (e: IllegalStateException) {
                    AppLog.skipped("MyPlayerView.reportError", e)
                }
            }
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { reportError() }
        }
    }

    private fun playPauseStep(): OnPreparedListener {
        return object : OnPreparedListener {
            override fun onPrepared(mediaPlayer: MediaPlayer?) {
                prepared = true
                progressOn = true
                playPause(true, false)
                postProgress(800)
            }
        }
    }

    private fun playingStep(): OnSeekCompleteListener {
        return object : OnSeekCompleteListener {
            override fun onSeekComplete(mediaPlayer: MediaPlayer?) {
                progressOn = true
                val playerViewListener: PlayerViewListener? = if (resumeAfterSeek && seekPos != -1) playerListener else null
                if (resumeAfterSeek && seekPos != -1 && playerViewListener != null) {
                    progressOn = false
                    playerViewListener.onPlaying(false)
                }
                seekPos = -1
                playPause(true, false)
                postProgress(400)
            }
        }
    }

    private fun fitSizeStep(): OnVideoSizeChangedListener {
        return object : OnVideoSizeChangedListener {
            override fun onVideoSizeChanged(mediaPlayer: MediaPlayer?, width: Int, height: Int) {
                fitSize()
            }
        }
    }

    private fun openPlayerTask(): OnCompletionListener {
        return object : OnCompletionListener {
            override fun onCompletion(mediaPlayer: MediaPlayer?) {
                if (mediaUri != null) {
                    if (player == null) {
                        val playerViewListener = playerListener ?: return
                        progressOn = false
                        playerViewListener.onPlaying(false)
                        return
                    }
                    prepared = false
                    progressOn = false
                    resumeAfterSeek = false
                    seekPos = -1
                    playerListener?.onPlaying(true)
                    Background.run(ctx, Runnable { resetPlayer() })
                }
            }
        }
    }

    private fun playerErrorListener(): MediaPlayer.OnErrorListener {
        return object : MediaPlayer.OnErrorListener {
            override fun onError(mediaPlayer: MediaPlayer?, what: Int, extra: Int): Boolean {
                if (player == null) {
                    return true
                }
                Background.run(ctx, reportErrorTask())
                return true
            }
        }
    }

    private fun resetPlayer() {
        val mediaPlayer = player ?: return
        try {
            mediaPlayer.reset()
        } catch (e: IllegalStateException) {
            AppLog.skipped("MyPlayerView.resetPlayer", e)
        }
        startPrepare()
    }

    private fun stopOldPlayer() {
        val mediaPlayer = oldPlayer
        oldPlayer = null
        if (mediaPlayer == null) {
            return
        }
        mediaPlayer.stop()
        mediaPlayer.release()
    }

    private fun playing() {
        val mediaPlayer: MediaPlayer? = player
        if (!progressOn || !prepared || mediaPlayer == null || playerListener == null) {
            progressOn = false
            return
        }
        progressOn = false
        if (mediaPlayer.duration <= 0) return
        val playerViewListener = playerListener ?: return
        progressOn = false
        playerViewListener.onPlaying(false)
    }

    /** Sets the media source in the background (it can wait on the network), then prepares; a failure reports an error. */
    private fun startPrepare() {
        prepareJob?.cancel()
        prepareJob = scope.launch {
            val sourceSet = offMain(ctx, "MyPlayerView.prepare") { setSource() }
            val mediaPlayer = player ?: return@launch
            if (!sourceSet) {
                Background.run(ctx, reportErrorTask())
                return@launch
            }
            try {
                mediaPlayer.prepareAsync()
            } catch (_: Exception) {
                Background.run(ctx, reportErrorTask())
            }
        }
    }

    /** Background part of [startPrepare]: the source with the page's referer and user agent; false when it failed. */
    private fun setSource(): Boolean {
        val uri = mediaUri ?: return false
        val mediaPlayer = player ?: return false
        val context = ctx ?: return false
        val headers = UrlHeaders.requestHeadersFor(context, referer, userAgentText)
        return try {
            if (headers != null) {
                mediaPlayer.setDataSource(context, uri, headers)
            } else {
                mediaPlayer.setDataSource(context, uri)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    interface PlayerViewListener {
        fun onVideoSize(width: Int, height: Int)

        fun onPlaying(playing: Boolean)

        fun onProgress()

        fun onCompleted()
    }

    init {
        this.mainHandler = Handler(Looper.getMainLooper())
        setSurfaceTextureListener(surfaceListener())
    }

    fun postProgress(delayMs: Int) {
        if (!progressOn || !prepared || player == null || playerListener == null) {
            progressOn = false
            return
        }
        val handler = mainHandler ?: return
        handler.postDelayed(Runnable { playing() }, delayMs.toLong())
    }

    fun open(uri: Uri?, referer: String?, userAgent: String?) {
        mediaUri = uri
        this.referer = referer
        userAgentText = userAgent
        if (uri == null || player != null || playSurface == null) {
            return
        }
        prepared = false
        progressOn = false
        resumeAfterSeek = false
        seekPos = -1
        playerListener?.onPlaying(true)
        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        mediaPlayer.setSurface(playSurface)
        player?.setOnPreparedListener(playPauseStep())
        player?.setOnSeekCompleteListener(playingStep())
        player?.setOnVideoSizeChangedListener(fitSizeStep())
        player?.setOnCompletionListener(openPlayerTask())
        player?.setOnErrorListener(playerErrorListener())
        startPrepare()
    }

    fun stop() {
        prepareJob?.cancel()
        prepareJob = null
        val mediaPlayer = player
        oldPlayer = mediaPlayer
        player = null
        if (mediaPlayer == null) {
            return
        }
        Background.run(ctx, Runnable { stopOldPlayer() })
    }

    fun fitSize() {
        val mediaPlayer = player ?: return
        val videoWidth = mediaPlayer.videoWidth
        val videoHeight = mediaPlayer.videoHeight
        if (videoWidth == 0 || videoHeight == 0) return
        val parent = getParent() ?: return
        if ((parent !is ViewGroup)) return
        val viewGroup = parent
        var width = viewGroup.width
        var height = viewGroup.height
        if (width == 0 || height == 0) {
            return
        }
        if (lastWidth == width && lastHeight == height && lastVideoWidth == videoWidth && lastVideoHeight == videoHeight) {
            return
        }
        lastWidth = width
        lastHeight = height
        lastVideoWidth = videoWidth
        lastVideoHeight = videoHeight
        val ratio = videoHeight.toFloat() / videoWidth
        val fitHeight = (width * ratio).toInt()
        if (fitHeight > height) {
            width = (height / ratio).toInt()
        } else {
            height = fitHeight
        }
        playerListener?.onVideoSize(width, height)
    }

    fun playPause(play: Boolean, resume: Boolean) {
        val mediaPlayer = player
        if (mediaPlayer != null && prepared) {
            if (resume) {
                resumeAfterSeek = !play
            }
            if (play) {
                if (!resumeAfterSeek) {
                    seekPos = -1
                    if (!mediaPlayer.isPlaying) {
                        player?.start()
                    }
                }
            } else if (mediaPlayer.isPlaying) {
                player?.pause()
            }
            playerListener?.onProgress()
        }
    }

    val duration: Int
        get() {
            val mediaPlayer = this.player
            val duration = if (mediaPlayer == null || !this.prepared) 0 else mediaPlayer.duration
            if (mediaPlayer == null || !this.prepared || duration < 0) {
                return 0
            }
            return duration
        }

    val position: Int
        get() {
            val mediaPlayer = this.player
            if (mediaPlayer != null && this.prepared) {
                val i = this.seekPos
                if (i != -1) {
                    return i
                }
                val currentPosition = mediaPlayer.currentPosition
                if (currentPosition >= 0) {
                    return currentPosition
                }
            }
            return 0
        }

    fun setListener(playerViewListener: PlayerViewListener?) {
        playerListener = playerViewListener
    }

    companion object {
    }
}
