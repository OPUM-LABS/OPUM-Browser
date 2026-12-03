package ch.opumlabs.opumbrowser.quick.tiles

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import kotlinx.coroutines.delay
import java.util.Locale

// The timer tile (owner, 2026-12-03): a countdown that ends with a notification, and a stopwatch. Its state is kept
// in the tile's settings, so it runs on while the start page is closed.

/**
 * The timer's state from the tile's settings: [mode] "timer" or "watch"; the timer's [length], its [end] while it runs
 * or what was [left] when paused; the stopwatch's start ([since], while it runs) and the time it ran before ([ran]).
 */
internal class TimerState(config: Map<String, String>) {
    val mode = config["mode"] ?: TIMER
    val length = config["length"]?.toLongOrNull() ?: 0L
    val end = config["end"]?.toLongOrNull() ?: 0L
    val left = config["left"]?.toLongOrNull() ?: 0L
    val since = config["since"]?.toLongOrNull() ?: 0L
    val ran = config["ran"]?.toLongOrNull() ?: 0L

    val timerRunning get() = end > 0L
    val watchRunning get() = since > 0L

    /** Time still to go on the timer at [now] (0 when it is up). */
    fun remaining(now: Long): Long = when {
        end > 0L -> (end - now).coerceAtLeast(0L)
        left > 0L -> left
        else -> length
    }

    fun up(now: Long): Boolean = end in 1..now

    /** The stopwatch's time at [now]. */
    fun elapsed(now: Long): Long = ran + if (since > 0L) (now - since).coerceAtLeast(0L) else 0L

    companion object {
        const val TIMER = "timer"
        const val WATCH = "watch"

        /** "4:05" or "1:02:03"; [tenths] adds ",4". */
        fun format(ms: Long, tenths: Boolean = false): String {
            val total = ms / 1000
            val h = total / 3600
            val m = total / 60 % 60
            val s = total % 60
            val main = if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
            if (!tenths) return main
            val point = java.text.DecimalFormatSymbols.getInstance().decimalSeparator
            return main + point + (ms / 100 % 10)
        }
    }
}

/** The time to go (or the stopwatch's time), ticking while it runs. */
@Composable
internal fun TimerTile(tile: HomeTile, colors: TileColors) {
    val state = remember(tile.config) { TimerState(tile.config) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.end, state.since) {
        while (state.timerRunning || state.watchRunning) {
            now = System.currentTimeMillis()
            delay(250L)
        }
        now = System.currentTimeMillis()
    }
    val watch = state.mode == TimerState.WATCH
    Column {
        Label(stringResource(if (watch) R.string.tile_timer_stopwatch else R.string.tile_timer), colors, TileType.TIMER)
        Spacer(Modifier.height(2.dp))
        if (watch) {
            Big(TimerState.format(state.elapsed(now)), colors)
            return@Column
        }
        Big(TimerState.format(state.remaining(now)), colors)
        when {
            state.up(now) -> Small(stringResource(R.string.tile_timer_done), colors)
            state.length == 0L -> Small(stringResource(R.string.tile_timer_tap), colors)
            else -> Small(stringResource(R.string.tile_timer_minutes, state.length / 60_000L), colors)
        }
    }
}

/** Timer or stopwatch: the time, the lengths to pick (timer), start / pause and reset. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimerSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    // the end is told by a notification: asked for when a timer starts and notifications are not allowed yet
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    var current by remember { mutableStateOf(config) }
    val state = TimerState(current)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.end, state.since) {
        while (state.timerRunning || state.watchRunning) {
            now = System.currentTimeMillis()
            delay(100L)
        }
        now = System.currentTimeMillis()
    }
    fun set(changes: Map<String, String>) {
        current = current + changes
        onSave(current)
    }
    val watch = state.mode == TimerState.WATCH
    OpumSheet(onDismiss = onDismiss) {
        val scheme = MaterialTheme.colorScheme
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !watch, onClick = { set(mapOf("mode" to TimerState.TIMER)) }, label = { Text(stringResource(R.string.tile_timer)) })
            FilterChip(selected = watch, onClick = { set(mapOf("mode" to TimerState.WATCH)) }, label = { Text(stringResource(R.string.tile_timer_stopwatch)) })
        }
        Text(
            if (watch) TimerState.format(state.elapsed(now), tenths = true) else TimerState.format(state.remaining(now)),
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            style = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center),
            color = if (!watch && state.up(now)) scheme.error else scheme.onSurface,
        )
        if (!watch) {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.CenterHorizontally)) {
                for (minutes in listOf(1L, 3L, 5L, 10L, 15L, 30L, 60L)) {
                    val ms = minutes * 60_000L
                    FilterChip(
                        selected = state.length == ms && !state.timerRunning,
                        enabled = !state.timerRunning,
                        onClick = { set(mapOf("length" to ms.toString(), "left" to "0", "end" to "0")) },
                        label = { Text(stringResource(R.string.tile_timer_minutes, minutes)) },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        DialogButtonRow {
            val running = if (watch) state.watchRunning else state.timerRunning && !state.up(now)
            val canStart = watch || state.remaining(now) > 0L
            DialogButton(
                stringResource(R.string.reset), filled = false,
                onClick = {
                    if (watch) set(mapOf("since" to "0", "ran" to "0"))
                    else {
                        TimerAlarm.cancel(context)
                        set(mapOf("end" to "0", "left" to "0"))
                    }
                },
            )
            DialogButton(
                stringResource(if (running) R.string.pause else R.string.start), enabled = running || canStart,
                onClick = {
                    val t = System.currentTimeMillis()
                    when {
                        watch && running -> set(mapOf("since" to "0", "ran" to state.elapsed(t).toString()))
                        watch -> set(mapOf("since" to t.toString()))
                        running -> {
                            TimerAlarm.cancel(context)
                            set(mapOf("end" to "0", "left" to state.remaining(t).toString()))
                        }
                        else -> {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            val end = t + state.remaining(t)
                            TimerAlarm.schedule(context, end)
                            set(mapOf("end" to end.toString(), "left" to "0"))
                        }
                    }
                },
            )
        }
    }
}

/** Tells when the timer is up: a notification, also while OPUM is in the background. */
class TimerAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) = notify(context)

    companion object {
        private const val CHANNEL = "Timer"
        private const val ID = 2147483630

        /** The in-app ring (see [schedule]). */
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        private val token = Any()

        private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, TimerAlarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /**
         * Rings at [at]: on time from OPUM itself while it runs, else from Android's alarm. That one is not exact (an
         * exact alarm needs a further permission), so Android may bring it some minutes late. Both use one
         * notification, so it shows once.
         */
        fun schedule(context: Context, at: Long) {
            val app = context.applicationContext
            handler.removeCallbacksAndMessages(token)
            handler.postAtTime({ notify(app) }, token, android.os.SystemClock.uptimeMillis() + (at - System.currentTimeMillis()).coerceAtLeast(0L))
            try {
                val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
            } catch (e: Exception) {
                AppLog.skipped("TimerAlarm.schedule", e)
            }
        }

        fun cancel(context: Context) {
            handler.removeCallbacksAndMessages(token)
            try {
                (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(pending(context))
            } catch (e: Exception) {
                AppLog.skipped("TimerAlarm.cancel", e)
            }
        }

        private fun notify(context: Context) {
            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.tile_timer), NotificationManager.IMPORTANCE_HIGH))
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                    PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                }
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_tile_timer)
                    .setContentTitle(context.getString(R.string.tile_timer_done))
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .apply { if (open != null) setContentIntent(open) }
                    .build()
                manager.notify(ID, notification)
            } catch (e: Exception) {
                AppLog.skipped("TimerAlarm.notify", e)
            }
        }
    }
}
