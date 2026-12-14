package ch.opumlabs.opumbrowser.main

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.db.book.DbBookVpos
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.viewer.VideoPlaybackService
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * The audio player (a card at the bottom of the screen, opened for audio files): play / pause, 10 seconds back and
 * forward, a seek slider, the speed, repeat and a sleep timer. Leaving it (Home, another app, the screen going off)
 * plays on with the media notification ([VideoPlaybackService]); Back or close stops. Media3's player since 2026-12-14
 * (was the platform `MediaPlayer`, which played on with nothing to stop it): it pauses for calls, other players and
 * pulled headphones, and answers headset buttons. Where a long recording was left is remembered like for videos. One
 * player at a time: opening another file replaces the one that plays.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainMusicActivity : OpumComposeActivity() {

    private var uri: Uri? = null
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var pendingSeek = 0

    // state read by the UI
    private var prepared by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    private var playing by mutableStateOf(false)
    private var position by mutableIntStateOf(0)
    private var duration by mutableIntStateOf(0)
    private var title by mutableStateOf<String?>(null)
    private var speed by mutableFloatStateOf(1f)
    private var repeat by mutableStateOf(false)
    /** When the sleep timer stops the sound ([SystemClock.elapsedRealtime]); 0 = off. */
    private var sleepAt by mutableLongStateOf(0L)
    private var sleepMinutes by mutableIntStateOf(0)

    private val ui = Handler(Looper.getMainLooper())
    private val sleep = Runnable {
        setSleep(0)
        player?.pause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // from another app: only its file, never one of the app's own (OutsideIntents)
        if (!OutsideIntents.screen(this)) { super.onCreate(savedInstanceState); finish(); return }
        uri = intent.data
        super.onCreate(savedInstanceState)
        if (uri == null) {
            MainUtil.showToast(this, R.string.invalid_path)
            finish()
            return
        }
        active?.takeIf { it !== this }?.finish()
        active = this
        ImageUtil.refreshZoneIcons(applicationContext)
        window?.let { w ->
            val attributes = w.attributes
            attributes.gravity = android.view.Gravity.BOTTOM
            w.attributes = attributes
        }
        startPlayer()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!OutsideIntents.screen(this, intent)) return
        // the media notification only brings the player back
        val data = intent.data ?: return
        if (data == uri && !failed) return
        setIntent(intent)
        savePosition()
        uri = data
        title = null
        startPlayer()
    }

    override fun onStart() {
        super.onStart()
        VideoPlaybackService.stop(this, session)
    }

    override fun onStop() {
        super.onStop()
        savePosition()
        val media = session ?: return
        if (!isFinishing && playing) VideoPlaybackService.start(this, media)
    }

    override fun finish() {
        savePosition()
        release()
        super.finish()
    }

    override fun onDestroy() {
        savePosition()
        release()
        if (active === this) active = null
        super.onDestroy()
    }

    private fun release() {
        ui.removeCallbacks(sleep)
        VideoPlaybackService.stop(this, session)
        try { session?.release() } catch (e: Throwable) { AppLog.skipped("MainMusicActivity.release", e) }
        session = null
        try { player?.release() } catch (e: Throwable) { AppLog.skipped("MainMusicActivity.release", e) }
        player = null
        prepared = false
        playing = false
    }

    private fun startPlayer() {
        val keepSleep = sleepAt
        release()
        if (keepSleep > 0L) ui.postDelayed(sleep, (keepSleep - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        failed = false
        position = 0
        duration = 0
        pendingSeek = 0
        val source = uri ?: return
        val address = source.toString()
        try {
            val media = ExoPlayer.Builder(applicationContext)
                .setAudioAttributes(
                    androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                    true, // pauses for calls and other players, quieter during notifications
                )
                .setHandleAudioBecomingNoisy(true) // headphones unplugged: pause
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setSeekBackIncrementMs(STEP.toLong())
                .setSeekForwardIncrementMs(STEP.toLong())
                .build()
            player = media
            media.addListener(listener(media, address))
            media.setMediaItem(MediaItem.fromUri(source))
            media.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            media.setPlaybackSpeed(speed)
            media.playWhenReady = true
            media.prepare()
            val back = PendingIntent.getActivity(
                this, 1, Intent(this, MainMusicActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session = MediaSession.Builder(applicationContext, media).setId("audio").setSessionActivity(back).build()
            // the file's name for the card and the notification, and where it was left
            lifecycleScope.launchWork(applicationContext, "Music.info", {
                Pair(FileNames.shownName(applicationContext, address), DbBookVpos.positionOf(applicationContext, address))
            }) { (name, saved) ->
                if (player !== media) return@launchWork
                title = name
                media.replaceMediaItem(0, MediaItem.Builder().setUri(source).setMediaMetadata(MediaMetadata.Builder().setTitle(name).build()).build())
                if (prepared) seekSaved(saved) else pendingSeek = saved
            }
        } catch (e: Throwable) {
            AppLog.skipped("MainMusicActivity.startPlayer", e)
            failed = true
        }
    }

    private fun listener(media: ExoPlayer, address: String) = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
            position = media.currentPosition.toInt().coerceAtLeast(0)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                duration = media.duration.let { if (it == C.TIME_UNSET || it < 0) 0 else it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
                if (!prepared) {
                    prepared = true
                    seekSaved(pendingSeek)
                }
            } else if (state == Player.STATE_ENDED) {
                DbBookVpos.savePosition(applicationContext, 0, address)
                media.pause()
                media.seekTo(0)
                position = 0
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            failed = true
            playing = false
            MainUtil.showToast(this@MainMusicActivity, R.string.play_error)
        }
    }

    /** Goes to where a long recording was left; music starts from the beginning. */
    private fun seekSaved(saved: Int) {
        if (duration >= LONG && saved > 3000 && saved < duration - 3000) seekTo(saved)
    }

    private fun savePosition() {
        val source = uri?.toString() ?: return
        val media = player ?: return
        if (!prepared || duration < LONG) return
        DbBookVpos.savePosition(applicationContext, media.currentPosition.toInt(), source)
    }

    private fun togglePlayback() {
        if (failed) { startPlayer(); return }
        val media = player ?: return
        if (media.isPlaying) media.pause() else media.play()
    }

    private fun seekTo(ms: Int) {
        val media = player ?: return
        if (!prepared) return
        position = ms.coerceIn(0, duration.coerceAtLeast(0))
        media.seekTo(position.toLong())
    }

    private fun setSleep(minutes: Int) {
        sleepMinutes = minutes
        ui.removeCallbacks(sleep)
        sleepAt = if (minutes == 0) 0L else SystemClock.elapsedRealtime() + minutes * 60_000L
        if (minutes > 0) ui.postDelayed(sleep, minutes * 60_000L)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlayback(); true }
        KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_PAUSE -> { player?.pause(); true }
        KeyEvent.KEYCODE_MEDIA_PLAY -> { player?.play(); true }
        else -> super.onKeyDown(keyCode, event)
    }

    @Composable
    override fun Content() {
        if (uri == null) return
        LaunchedEffect(playing) {
            while (playing) {
                position = player?.currentPosition?.toInt()?.coerceAtLeast(0) ?: position
                delay(500)
            }
        }
        var drag by remember { mutableStateOf<Float?>(null) }
        var panel by remember { mutableIntStateOf(NONE) }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title ?: "", Modifier.weight(1f).padding(start = 12.dp),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { finish() }) { Icon(Sym.Close, stringResource(R.string.close)) }
                }
                val total = duration
                val shown = drag?.let { (it * total).toInt() } ?: position.coerceIn(0, total.coerceAtLeast(0))
                AppSlider(
                    value = if (total > 0) shown / total.toFloat() else 0f,
                    onValueChange = { drag = it },
                    onValueChangeFinished = {
                        drag?.let { seekTo(Math.round(it * total)) }
                        drag = null
                    },
                    enabled = prepared && total > 0,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(FileNames.durationText(total.toLong(), shown.toLong()), style = MaterialTheme.typography.labelMedium)
                    Text(FileNames.durationText(total.toLong(), total.toLong()), style = MaterialTheme.typography.labelMedium)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { panel = if (panel == SPEED) NONE else SPEED }) { Text(speedText(speed), style = MaterialTheme.typography.titleSmall) }
                    IconButton(onClick = { seekTo(position - STEP) }, enabled = prepared) {
                        Icon(painterResource(R.drawable.baseline_fast_rewind_black_24), stringResource(R.string.seek_rewind))
                    }
                    FilledIconButton(onClick = { togglePlayback() }, modifier = Modifier.size(64.dp)) {
                        Icon(
                            painterResource(if (failed) R.drawable.outline_replay_white_24 else if (playing) R.drawable.baseline_pause_white_24 else R.drawable.baseline_play_arrow_white_24),
                            stringResource(if (failed) R.string.retry else if (playing) R.string.pause else R.string.play),
                            Modifier.size(32.dp),
                        )
                    }
                    IconButton(onClick = { seekTo(position + STEP) }, enabled = prepared) {
                        Icon(painterResource(R.drawable.baseline_fast_forward_black_24), stringResource(R.string.seek_forward))
                    }
                    IconButton(onClick = { panel = if (panel == SLEEP) NONE else SLEEP }) {
                        Icon(
                            painterResource(R.drawable.ic_tile_timer), stringResource(R.string.sleep_timer),
                            tint = if (sleepAt > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AnimatedVisibility(panel != NONE) { Options(panel) }
            }
        }
    }

    /** The row under the buttons: speeds and repeat, or the sleep timer's minutes. */
    @Composable
    private fun Options(panel: Int) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
            Text(stringResource(if (panel == SLEEP) R.string.sleep_timer else R.string.play_speed), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (panel == SLEEP) {
                    for (minutes in SLEEPS) {
                        FilterChip(
                            selected = sleepMinutes == minutes, onClick = { setSleep(minutes) },
                            label = { Text(if (minutes == 0) stringResource(R.string.vid_off) else stringResource(R.string.tile_timer_minutes, minutes)) },
                        )
                    }
                } else {
                    for (value in SPEEDS) {
                        FilterChip(selected = speed == value, onClick = { speed = value; player?.setPlaybackSpeed(value) }, label = { Text(speedText(value)) })
                    }
                    FilterChip(
                        selected = repeat, label = { Text(stringResource(R.string.vid_repeat)) },
                        onClick = { repeat = !repeat; player?.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF },
                    )
                }
            }
        }
    }

    private fun speedText(value: Float): String =
        (if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.getDefault(), if (value * 10 % 1f == 0f) "%.1f" else "%.2f", value)) + "×"

    companion object {
        /** The player in use: opening a file in another window closes it. */
        private var active: MainMusicActivity? = null

        private const val STEP = 10_000
        /** From this length on (10 minutes) a recording goes on where it was left. */
        private const val LONG = 600_000
        private const val NONE = 0
        private const val SPEED = 1
        private const val SLEEP = 2
        private val SPEEDS = floatArrayOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        private val SLEEPS = intArrayOf(0, 15, 30, 45, 60)
    }
}
