package ch.opumlabs.opumbrowser.ui.game

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.content.Intent
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * "Steibock-Sprung", the app's easter egg (2026-11-23): an ibex runs through the Alps; tap the right half of the screen
 * (or space, ↑) to jump over rocks, cowbells and milk churns, hold the left half (or ↓) to duck under the golden eagle
 * at once, also from a jump (2026-11-28: before, a swipe down ducked, so every duck started with the jump of the touch). Chalets,
 * tractors, waterfalls and flags (the Swiss one and one with OPUM on it) come by in the background. The
 * speed grows with the score; day and night take turns. Opened from the bar on a page that failed for lack of a
 * connection, and by tapping the app version seven times in Settings > About. The best score shows twice: for this
 * time in the game, and the best ever, which is kept ([ZtwoSettings.ibexBest]).
 *
 * The world is measured in units: 160 high (ground at [GROUND]); one unit is drawn [scale] pixels large.
 */
class IbexGameActivity : OpumComposeActivity() {

    private val resumed = mutableStateOf(true)

    override fun onPause() {
        resumed.value = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        resumed.value = true
    }

    @Composable
    override fun Content() {
        val game = remember { Game(ZtwoSettings.ibexBest.value) }
        // the best ever is written when a run ends and when the game is left (a run that is cut off counts too)
        val saveBest = {
            if (game.bestEver > ZtwoSettings.ibexBest.value) {
                ZtwoSettings.edit(this@IbexGameActivity) { set(ZtwoSettings.ibexBest, game.bestEver) }
            }
        }
        val focus = remember { FocusRequester() }
        var frame by remember { mutableIntStateOf(0) }
        val active = resumed.value

        LaunchedEffect(game.state, active) {
            if (game.state != State.RUNNING || !active) return@LaunchedEffect
            var last = 0L
            while (game.state == State.RUNNING) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else min((now - last) / 1_000_000_000f, 0.05f)
                    last = now
                    game.step(dt)
                    frame++
                }
            }
        }
        LaunchedEffect(game.state) { if (game.state == State.OVER) saveBest() }
        // the game waits while the app is in the background
        LaunchedEffect(active) {
            if (active) return@LaunchedEffect
            if (game.state == State.RUNNING) game.state = State.PAUSED
            saveBest()
        }
        LaunchedEffect(Unit) { try { focus.requestFocus() } catch (e: Exception) { AppLog.skipped("IbexGameActivity.Content", e) } }

        Box(
            Modifier.fillMaxSize()
                .focusRequester(focus).focusable()
                .onKeyEvent { e ->
                    when {
                        e.type == KeyEventType.KeyDown && (e.key == Key.Spacebar || e.key == Key.DirectionUp) -> { game.press(); true }
                        e.key == Key.DirectionDown -> { game.duck(e.type == KeyEventType.KeyDown); true }
                        else -> false
                    }
                }
                // right half: tap to jump; left half: hold to duck (each finger on its own, one thumb per side; owner's
                // choice 2026-11-28); any touch starts, resumes or restarts the game
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        val duckers = HashSet<PointerId>()
                        while (true) {
                            val event = awaitPointerEvent()
                            for (c in event.changes) {
                                if (c.changedToDown()) {
                                    if (game.state != State.RUNNING || c.position.x >= size.width / 2f) {
                                        // a jump ends the duck, also while the left finger stays down
                                        duckers.clear()
                                        game.press()
                                    } else {
                                        duckers.add(c.id)
                                        game.duck(true)
                                    }
                                    c.consume()
                                } else if (c.changedToUp() && duckers.remove(c.id) && duckers.isEmpty()) {
                                    game.duck(false)
                                }
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") frame
                game.draw(this)
            }
            // score, top right
            Column(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.End) {
                Text(
                    "%05d".format(game.score), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    color = game.ink(),
                )
                for ((label, value) in listOf(R.string.game_best to game.best, R.string.game_best_ever to game.bestEver)) {
                    if (value > 0) Text(
                        stringResource(label) + " " + "%05d".format(value), fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp, color = game.ink().copy(alpha = 0.75f),
                    )
                }
            }
            IconButton(onClick = { finish() }, modifier = Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(4.dp)) {
                Icon(Sym.Close, contentDescription = stringResource(R.string.close), tint = game.ink())
            }
            // before the start, while paused and after a game over: which half ducks and which jumps, down in the
            // meadow below the brown path (the same ground line as Game.draw)
            if (game.state != State.RUNNING) BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = constraints.maxWidth.toFloat()
                val h = constraints.maxHeight.toFloat()
                val unit = min(h / 160f, w / 210f)
                val ground = if (h > w) h * 0.66f else h / 2f + 40f * unit
                val top = with(LocalDensity.current) { (ground + 14f * unit).toDp() }
                Row(Modifier.fillMaxWidth().padding(top = top)) {
                    for ((text, arrow) in listOf(R.string.game_hint_duck to "▼", R.string.game_hint_jump to "▲")) {
                        Text(
                            arrow + "\n" + stringResource(text), fontSize = 15.sp, color = Color.White,
                            style = LocalTextStyle.current.copy(shadow = Shadow(Color(0x99000000), blurRadius = 4f)),
                            textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                    }
                }
            }
            // start / pause / game over
            if (game.state != State.RUNNING) {
                Column(Modifier.align(BiasAlignment(0f, -0.55f)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (game.state) {
                        State.READY -> Text(
                            stringResource(R.string.game_title), fontWeight = FontWeight.Bold, fontSize = 30.sp,
                            color = game.ink(), textAlign = TextAlign.Center,
                        )
                        State.OVER -> Text(
                            stringResource(R.string.game_over), fontWeight = FontWeight.Bold, fontSize = 30.sp,
                            color = Color(0xFFDA291C), textAlign = TextAlign.Center,
                        )
                        else -> Unit
                    }
                    Text(
                        stringResource(R.string.game_tap_start), fontSize = 17.sp, color = game.ink(),
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    enum class State { READY, RUNNING, PAUSED, OVER }

    private class Obstacle(val kind: Int, var x: Float, val y: Float, val w: Float, val h: Float)

    /** Something in the background (never in the way): see [Game.drawProp] for the kinds. [seed] varies its look. */
    private class Prop(val kind: Int, var x: Float, val seed: Int)

    /** The game state and its drawing; all positions in world units. */
    /** [bestEver]: the kept best score; [best]: the best since the game was opened. */
    private inner class Game(keptBest: Int) {
        var bestEver by mutableIntStateOf(keptBest)
        var best by mutableIntStateOf(0)
        var state by mutableStateOf(State.READY)
        var score by mutableIntStateOf(0)
        private var overAt = 0L
        private var distance = 0f
        private var speed = START_SPEED
        private var ibexY = 0f          // height of the feet above the ground
        private var ibexV = 0f
        private var ducking = false
        private var runClock = 0f
        private var nextGap = 120f
        private val obstacles = ArrayList<Obstacle>()
        private var nightness = 0f      // 0 day … 1 night, follows [night]
        private var night = false
        private var flash = 0f
        private var scale = 1f
        private var worldW = 300f
        private val clouds = FloatArray(6) { Random.nextFloat() * 400f }
        private val stars = Array(40) { floatArrayOf(Random.nextFloat(), Random.nextFloat() * 0.55f) }
        /** Waterfalls in the hills (they move with the hills) and things at the meadow's back edge (2026-11-28). */
        private val hillProps = arrayListOf(Prop(PROP_WATERFALL, 230f, 0))
        private val edgeProps = arrayListOf(Prop(PROP_CHALET, 120f, 0))
        /** Runs on while the game runs: water, smoke, waving flags, turning wheels. */
        private var sceneClock = 0f
        /** A red and white rescue helicopter now and then (2026-11-28): its x (null: none in the sky), height, wait. */
        private var heliX: Float? = null
        private var heliHeight = 0.35f
        private var heliWait = 20f + Random.nextFloat() * 20f

        fun press() {
            when (state) {
                State.READY -> restart()
                State.OVER -> if (android.os.SystemClock.elapsedRealtime() - overAt > 600) restart()
                State.PAUSED -> state = State.RUNNING
                State.RUNNING -> {
                    // jumping ends a duck at once
                    ducking = false
                    if (ibexY <= 0f) ibexV = JUMP
                }
            }
        }

        /** Ducks at once, also in the air (the ibex lands right away), until [on] is false or a jump comes. */
        fun duck(on: Boolean) {
            if (state != State.RUNNING) return
            ducking = on
            if (on && ibexY > 0f) { ibexY = 0f; ibexV = 0f }
        }

        private fun restart() {
            score = 0; distance = 0f; speed = START_SPEED; ibexY = 0f; ibexV = 0f; ducking = false
            obstacles.clear(); nextGap = 140f; night = false
            state = State.RUNNING
        }

        fun ink(): Color = lerp(Color(0xFF1B2A3A), Color(0xFFF4F1EA), nightness)

        fun step(dt: Float) {
            if (dt <= 0f) return
            speed = min(MAX_SPEED, START_SPEED + distance / 60f)
            val move = speed * dt
            distance += move
            val newScore = (distance / 8f).toInt()
            if (newScore / 100 > score / 100) flash = 1f
            score = newScore
            if (score > best) best = score
            if (score > bestEver) bestEver = score
            night = (score / 700) % 2 == 1
            nightness += ((if (night) 1f else 0f) - nightness) * min(1f, dt * 1.5f)
            flash = max(0f, flash - dt * 2f)
            runClock += dt * (speed / 40f)
            for (i in clouds.indices) clouds[i] -= move * 0.15f
            sceneClock += dt
            // the helicopter: flies across faster than the ground, then a long wait before the next
            val hx = heliX
            if (hx == null) {
                heliWait -= dt
                if (heliWait <= 0f) { heliX = worldW + 30f; heliHeight = 0.22f + Random.nextFloat() * 0.2f }
            } else {
                val nx = hx - move * 0.15f - HELI_SPEED * dt
                if (nx < -50f) { heliX = null; heliWait = 45f + Random.nextFloat() * 45f } else heliX = nx
            }
            moveProps(hillProps, move * HILL_SPEED, dt, PROP_GAP_HILLS) { PROP_WATERFALL }
            moveProps(edgeProps, move * EDGE_SPEED, dt, PROP_GAP_EDGE) { last ->
                // never the same thing twice in a row
                var kind: Int
                do { kind = Random.nextInt(4) } while (kind == last)
                kind
            }
            // the ibex: gravity (a duck in the air lands it at once, see duck())
            if (ibexY > 0f || ibexV > 0f) {
                ibexV -= GRAVITY * dt * (if (ducking) 3f else 1f)
                ibexY += ibexV * dt
                if (ibexY <= 0f) { ibexY = 0f; ibexV = 0f }
            }
            // obstacles move left; a new one comes when the last is far enough
            for (o in obstacles) o.x -= move
            obstacles.removeAll { it.x + it.w < -20f }
            val lastX = obstacles.lastOrNull()?.x ?: -1000f
            if (worldW - lastX > nextGap) {
                obstacles.add(spawn(worldW + 10f))
                val minGap = speed * 0.7f + 70f
                nextGap = minGap + Random.nextFloat() * minGap
            }
            // collision, with slightly smaller boxes than the pictures
            val ih = if (ducking && ibexY <= 0f) DUCK_H else IBEX_H
            val iw = if (ducking && ibexY <= 0f) DUCK_W else IBEX_W
            val il = IBEX_X + 4f; val ir = IBEX_X + iw - 4f
            val ib = ibexY + 1f; val it = ibexY + ih - 3f
            for (o in obstacles) {
                if (o.x + 2f < ir && o.x + o.w - 2f > il && o.y + 2f < it && o.y + o.h - 2f > ib) {
                    state = State.OVER
                    overAt = android.os.SystemClock.elapsedRealtime()
                    return
                }
            }
        }

        /**
         * Moves [props] left by [move] (the tractor drives on a little itself) and adds the next one, chosen by [next]
         * from the kind of the last, once the last is [gap] (and a random part of it again) behind the right edge.
         */
        private inline fun moveProps(props: ArrayList<Prop>, move: Float, dt: Float, gap: Float, next: (Int) -> Int) {
            for (p in props) p.x -= move - (if (p.kind == PROP_TRACTOR) TRACTOR_DRIVE * dt else 0f)
            props.removeAll { it.x < -80f }
            val last = props.lastOrNull()
            if (last == null || worldW - last.x > gap) {
                props.add(Prop(next(last?.kind ?: -1), worldW + 20f + Random.nextFloat() * gap, Random.nextInt(1000)))
            }
        }

        private fun spawn(x: Float): Obstacle {
            val eagleAllowed = score > 250
            return when (if (eagleAllowed) Random.nextInt(5) else Random.nextInt(3)) {
                0 -> Obstacle(0, x, 0f, 16f, 11f)                     // rock
                1 -> Obstacle(1, x, 0f, 11f, 14f)                     // cowbell
                2 -> Obstacle(2, x, 0f, 10f, 16f)                     // milk churn
                else -> {
                    // eagle: low (jump), middle (duck) or high (pass under)
                    val y = when (Random.nextInt(3)) { 0 -> 4f; 1 -> 15f; else -> 30f }
                    Obstacle(3, x, y, 22f, 12f)
                }
            }
        }

        // ---- drawing ----

        fun draw(d: DrawScope) = with(d) {
            scale = min(size.height / 160f, size.width / 210f)
            worldW = size.width / scale
            // the ground line: lower on a tall (portrait) screen, so the sky and the mountains get the room
            val groundPx = if (size.height > size.width) size.height * 0.66f else size.height / 2f + 40f * scale
            fun sx(x: Float) = x * scale
            fun sy(y: Float) = groundPx - y * scale         // y = height above ground

            // sky
            val skyTop = lerp(Color(0xFF7EC8F4), Color(0xFF0B1A3A), nightness)
            val skyLow = lerp(Color(0xFFE6F4FC), Color(0xFF24365E), nightness)
            drawRect(Brush.verticalGradient(listOf(skyTop, skyLow), startY = 0f, endY = groundPx))
            // stars and moon at night, sun by day
            if (nightness > 0.05f) {
                for (s in stars) drawRect(Color.White.copy(alpha = nightness * 0.8f), Offset(s[0] * size.width, s[1] * groundPx), Size(scale, scale))
                drawCircle(Color(0xFFF7F3D6).copy(alpha = nightness), radius = 7f * scale, center = Offset(size.width * 0.78f, groundPx * 0.25f))
            }
            if (nightness < 0.95f) {
                drawCircle(Color(0xFFFFD34E).copy(alpha = 1f - nightness), radius = 8f * scale, center = Offset(size.width * 0.2f, groundPx * 0.22f))
            }
            // clouds
            for (i in clouds.indices) {
                if (clouds[i] < -40f) clouds[i] += worldW + 80f + Random.nextFloat() * 120f
                val cy = groundPx * (0.12f + 0.07f * (i % 3))
                drawCloud(Offset(sx(clouds[i]), cy), lerp(Color.White, Color(0xFF5A6C8F), nightness))
            }
            // far mountains (slow), the Matterhorn among them, then green hills (faster)
            val skyUnits = groundPx / scale
            drawRange(groundPx, distance * 0.08f, 420f, max(62f, skyUnits * 0.42f), lerp(Color(0xFF8FA6C2), Color(0xFF34466A), nightness), snow = true, matterhorn = true)
            drawRange(groundPx, distance * 0.25f, 260f, max(28f, skyUnits * 0.16f), lerp(Color(0xFF5FAF4E), Color(0xFF26502E), nightness), snow = false, matterhorn = false)
            heliX?.let { drawHeli(Offset(sx(it), groundPx * heliHeight)) }
            // the back of the meadow (2026-11-28): its own strip of ground between the hills and the path, so the
            // waterfalls stand at its far edge and the chalets, tractors and flags on it, instead of floating on the hills
            val backTop = groundPx - BACK_DEPTH * scale
            for (p in hillProps) drawProp(p, Offset(sx(p.x), backTop))
            drawRect(
                Brush.verticalGradient(
                    listOf(lerp(Color(0xFF6CB85A), Color(0xFF2A5632), nightness), lerp(Color(0xFF57A645), Color(0xFF214428), nightness)),
                    startY = backTop, endY = groundPx,
                ),
                Offset(0f, backTop), Size(size.width, groundPx - backTop),
            )
            drawRect(lerp(Color(0xFF7CC66A), Color(0xFF30603A), nightness), Offset(0f, backTop), Size(size.width, 0.6f * scale))
            // a few darker tufts that move with it, slower than the path
            val backTuftStep = 31f
            var bt = -(distance * EDGE_SPEED % backTuftStep)
            while (bt < worldW) {
                drawRect(lerp(Color(0xFF4C9A3C), Color(0xFF1E3E24), nightness), Offset(sx(bt), backTop + 2f * scale), Size(1.5f * scale, 0.8f * scale))
                bt += backTuftStep
            }
            // chalets, tractors and flags on it: a little smaller than the obstacles, so they read as further away and
            // never as something to jump over; each with a soft shadow at its foot
            val edgeFoot = backTop + BACK_DEPTH * 0.55f * scale
            for (p in edgeProps) {
                val foot = Offset(sx(p.x), edgeFoot)
                val w = when (p.kind) { PROP_CHALET -> 32f; PROP_TRACTOR -> if (p.seed % 2 == 0) 40f else 24f; else -> 4f } * EDGE_SIZE
                val x0 = if (p.kind == PROP_TRACTOR && p.seed % 2 == 0) -18f * EDGE_SIZE else -1f * EDGE_SIZE
                drawOval(
                    Color.Black.copy(alpha = 0.16f), Offset(foot.x + (x0 - 1f) * scale, foot.y - 0.8f * scale),
                    Size((w + 2f) * scale, 1.6f * scale),
                )
                withTransform({ scale(EDGE_SIZE, EDGE_SIZE, foot) }) { drawProp(p, foot) }
            }
            // meadow and ground
            drawRect(
                Brush.verticalGradient(
                    listOf(lerp(Color(0xFF4E9A3C), Color(0xFF1E3E24), nightness), lerp(Color(0xFF2F6B26), Color(0xFF10261A), nightness)),
                    startY = groundPx, endY = size.height,
                ),
                Offset(0f, groundPx), Size(size.width, size.height - groundPx),
            )
            drawRect(lerp(Color(0xFF8A6A43), Color(0xFF4A3A28), nightness), Offset(0f, groundPx + 2f * scale), Size(size.width, 3f * scale))
            // a few edelweiss in the meadow, scrolling with the ground
            val flowerStep = 67f
            var fl = -(distance % flowerStep)
            var row = (distance / flowerStep).toInt()
            while (fl < worldW) {
                val depth = 10f + (row * 37 % 5) * ((size.height - groundPx) / scale - 14f) / 5f
                val c = Offset(sx(fl + (row * 13 % 20)), groundPx + depth * scale)
                drawCircle(lerp(Color.White, Color(0xFFAAB4C8), nightness), radius = 1.4f * scale, center = c)
                drawCircle(lerp(Color(0xFFF2C230), Color(0xFF8A7A3A), nightness), radius = 0.6f * scale, center = c)
                fl += flowerStep; row++
            }
            val tuftStep = 23f
            var tx = -(distance % tuftStep)
            while (tx < worldW) {
                drawRect(lerp(Color(0xFF3C7F2E), Color(0xFF173320), nightness), Offset(sx(tx), groundPx - scale), Size(2f * scale, scale))
                tx += tuftStep
            }

            // obstacles
            for (o in obstacles) {
                val sprite = when (o.kind) {
                    0 -> Sprites.rock
                    1 -> Sprites.cowbell
                    2 -> Sprites.churn
                    else -> if ((runClock * 2).toInt() % 2 == 0) Sprites.eagleUp else Sprites.eagleDown
                }
                drawSprite(sprite, sx(o.x), sy(o.y + o.h))
            }
            // the ibex
            val sprite = when {
                state == State.OVER -> Sprites.ibexHit
                ibexY > 0f -> Sprites.ibexJump
                ducking -> if (runClock.toInt() % 2 == 0) Sprites.ibexDuckA else Sprites.ibexDuckB
                state != State.RUNNING -> Sprites.ibexA
                else -> if (runClock.toInt() % 2 == 0) Sprites.ibexA else Sprites.ibexB
            }
            val h = if (ducking && ibexY <= 0f && state == State.RUNNING) DUCK_H else IBEX_H
            drawSprite(sprite, sx(IBEX_X), sy(ibexY + h))
            // every hundred points the score flashes the sky a little
            if (flash > 0f) drawRect(Color.White.copy(alpha = flash * 0.15f))
        }

        private fun DrawScope.drawSprite(sprite: ImageBitmap, x: Float, y: Float) {
            drawImage(
                sprite, dstOffset = IntOffset(x.toInt(), y.toInt()),
                dstSize = IntSize((sprite.width * scale).toInt(), (sprite.height * scale).toInt()),
                filterQuality = FilterQuality.None,
            )
        }

        private fun DrawScope.drawCloud(at: Offset, color: Color) {
            val u = scale
            drawRect(color, at, Size(18 * u, 4 * u))
            drawRect(color, at + Offset(4 * u, -3 * u), Size(9 * u, 3 * u))
            drawRect(color, at + Offset(2 * u, -1.5f * u), Size(14 * u, 2 * u))
        }

        /** [p] standing on [foot] (its left end on the ground line). */
        private fun DrawScope.drawProp(p: Prop, foot: Offset) {
            when (p.kind) {
                PROP_SWISS_FLAG -> drawFlag(foot)
                PROP_OPUM_FLAG -> drawOpumFlag(foot)
                PROP_CHALET -> drawChalet(foot, p.seed)
                PROP_TRACTOR -> drawTractor(foot, p.seed)
                PROP_WATERFALL -> drawWaterfall(foot, p.seed)
            }
        }

        private fun DrawScope.box(c: Color, foot: Offset, x: Float, y: Float, w: Float, h: Float) =
            drawRect(c, foot + Offset(x * scale, y * scale), Size(w * scale, h * scale))

        /** A chalet: stone base, wooden walls, two windows with red geraniums (lit at night), a smoking chimney. */
        private fun DrawScope.drawChalet(foot: Offset, seed: Int) {
            val u = scale
            val wood = lerp(Color(0xFF8B5A2B), Color(0xFF3E2A18), nightness)
            val dark = lerp(Color(0xFF5A3A1E), Color(0xFF2A1C10), nightness)
            val stone = lerp(Color(0xFF9A9A92), Color(0xFF44464C), nightness)
            // chimney and its smoke, behind the roof
            box(stone, foot, 21f, -33f, 3f, 8f)
            for (k in 0 until 3) {
                val ph = (sceneClock * 0.45f + k / 3f) % 1f
                drawCircle(
                    lerp(Color(0xFFE6E6E6), Color(0xFF6A7488), nightness).copy(alpha = (1f - ph) * 0.65f),
                    radius = (1.4f + ph * 2.2f) * u, center = foot + Offset((22.5f + ph * 7f) * u, (-34f - ph * 12f) * u),
                )
            }
            box(stone, foot, 0f, -6f, 30f, 6f)
            box(wood, foot, 1f, -19f, 28f, 13f)
            // plank lines
            for (i in 0 until 4) box(dark, foot, 1f, -16f + i * 3f, 28f, 0.5f)
            // roof with an overhang, snow on it now and then
            val roof = Path().apply {
                moveTo(foot.x - 4f * u, foot.y - 18f * u); lineTo(foot.x + 15f * u, foot.y - 30f * u)
                lineTo(foot.x + 34f * u, foot.y - 18f * u); lineTo(foot.x + 34f * u, foot.y - 16.5f * u)
                lineTo(foot.x + 15f * u, foot.y - 28.5f * u); lineTo(foot.x - 4f * u, foot.y - 16.5f * u); close()
            }
            val gable = Path().apply {
                moveTo(foot.x + 1f * u, foot.y - 19f * u); lineTo(foot.x + 15f * u, foot.y - 28f * u)
                lineTo(foot.x + 29f * u, foot.y - 19f * u); close()
            }
            drawPath(gable, wood)
            drawPath(roof, if (seed % 3 == 0) lerp(Color(0xFFF2F6FA), Color(0xFF9AA6BC), nightness) else dark)
            // windows with flower boxes, and the door
            val glass = lerp(Color(0xFF2E4256), Color(0xFFFFD36E), nightness)
            for (wx in floatArrayOf(4f, 21f)) {
                box(glass, foot, wx, -16f, 5f, 5f)
                box(dark, foot, wx + 2.25f, -16f, 0.5f, 5f)
                box(lerp(Color(0xFFDA291C), Color(0xFF6E1A14), nightness), foot, wx - 0.5f, -11f, 6f, 1.5f)
            }
            box(dark, foot, 12.5f, -15f, 5f, 9f)
            box(glass.copy(alpha = 0.6f), foot, 14f, -25f, 2f, 2f)
        }

        /** A small red tractor driving to the right, wheels turning; every other one pulls a cart of hay. */
        private fun DrawScope.drawTractor(foot: Offset, seed: Int) {
            val u = scale
            val red = lerp(Color(0xFFC62828), Color(0xFF5A1414), nightness)
            val tyre = lerp(Color(0xFF222222), Color(0xFF101010), nightness)
            val hub = lerp(Color(0xFFF2C230), Color(0xFF7A6A2A), nightness)
            val angle = sceneClock * 6f
            fun wheel(cx: Float, r: Float) {
                val c = foot + Offset(cx * u, -r * u)
                drawCircle(tyre, radius = r * u, center = c)
                drawCircle(hub, radius = r * 0.45f * u, center = c)
                val dx = kotlin.math.cos(angle) * r * 0.8f * u
                val dy = kotlin.math.sin(angle) * r * 0.8f * u
                drawLine(hub, c - Offset(dx, dy), c + Offset(dx, dy), strokeWidth = 0.8f * u)
            }
            if (seed % 2 == 0) {
                // the cart: planks and hay, a bar to the tractor
                box(lerp(Color(0xFF7A5230), Color(0xFF35241A), nightness), foot, -18f, -8f, 15f, 3f)
                box(lerp(Color(0xFFE3C15A), Color(0xFF6E6030), nightness), foot, -17f, -13f, 13f, 5f)
                box(tyre, foot, -3f, -6f, 4f, 1f)
                wheel(-10.5f, 3f)
            }
            box(red, foot, 1f, -19f, 10f, 13f)                       // cabin
            box(lerp(Color(0xFFBFE3F2), Color(0xFF2A3A50), nightness), foot, 2.5f, -17.5f, 7f, 5.5f)
            box(red, foot, 9f, -11f, 13f, 6f)                        // hood
            box(tyre, foot, 18f, -16f, 1.2f, 5f)                     // exhaust
            box(lerp(Color(0xFFFFE9A0), Color(0xFFFFE27A), nightness), foot, 21.2f, -10f, 1f, 2f) // headlight
            wheel(5.5f, 5.5f)
            wheel(18.5f, 3.2f)
        }

        /** A waterfall down a grey cliff in the hills: moving streaks, a pool and some spray. */
        private fun DrawScope.drawWaterfall(foot: Offset, seed: Int) {
            val u = scale
            val h = 44f + (seed % 3) * 8f
            val rock = lerp(Color(0xFF8E8C86), Color(0xFF3B3F48), nightness)
            val rockDark = lerp(Color(0xFF6E6C66), Color(0xFF2A2E36), nightness)
            // a stepped cliff, narrower towards the top, with green on its ledges
            val green = lerp(Color(0xFF5FAF4E), Color(0xFF26502E), nightness)
            box(rock, foot, -6f, -h * 0.45f, 40f, h * 0.45f)
            box(rock, foot, -2f, -h * 0.8f, 32f, h * 0.8f)
            box(rock, foot, 2f, -h, 24f, h)
            box(green, foot, -6f, -h * 0.45f - 1.5f, 6f, 2f)
            box(green, foot, 28f, -h * 0.45f - 1.5f, 6f, 2f)
            box(green, foot, -2f, -h * 0.8f - 1.5f, 6f, 2f)
            box(green, foot, 24f, -h * 0.8f - 1.5f, 6f, 2f)
            box(green, foot, 1f, -h - 2f, 26f, 3f)
            box(rockDark, foot, 5f, -h * 0.7f, 1f, h * 0.3f)
            box(rockDark, foot, 22f, -h * 0.55f, 1f, h * 0.25f)
            box(rockDark, foot, -3f, -h * 0.3f, 1f, h * 0.2f)
            val water = lerp(Color(0xFF9FD8F5), Color(0xFF4A6D96), nightness)
            val foam = lerp(Color.White, Color(0xFFB4C4DC), nightness)
            box(water, foot, 11f, -h, 6f, h)
            for (k in 0 until 9) {
                val y = (sceneClock * 45f + k * h / 9f) % h
                box(foam, foot, 11.5f + (k % 3) * 2f, -h + y, 1f, 3f)
            }
            box(water, foot, 4f, -1.5f, 20f, 1.5f)
            for (k in 0 until 4) {
                val ph = (sceneClock * 1.5f + k / 4f) % 1f
                drawCircle(foam.copy(alpha = (1f - ph) * 0.7f), radius = (1.2f + ph * 1.8f) * u, center = foot + Offset((9.5f + k * 3f) * u, (-1.5f - ph * 5f) * u))
            }
        }

        /**
         * A red and white mountain rescue helicopter flying to the left: turning rotors, skids, a white cross on the
         * tail; at night its red light blinks. [at] is the middle of its cabin roof.
         */
        private fun DrawScope.drawHeli(at: Offset) {
            val u = scale
            val red = lerp(Color(0xFFD7261E), Color(0xFF6A1612), nightness)
            val white = lerp(Color(0xFFF4F4F4), Color(0xFF9AA4B4), nightness)
            val dark = lerp(Color(0xFF2B2B2B), Color(0xFF151515), nightness)
            val glass = lerp(Color(0xFF9FD3F0), Color(0xFF2E4A66), nightness)
            val o = at + Offset(-7f * u, 0f)
            // tail boom, fin with a white cross, tail rotor
            box(red, o, 13f, 3f, 13f, 2f)
            box(red, o, 24f, -1f, 2.5f, 5f)
            box(white, o, 24.75f, 0.5f, 1f, 2.5f)
            box(white, o, 24.25f, 1.25f, 2f, 1f)
            val tail = kotlin.math.cos(sceneClock * 40f) * 2.5f
            box(dark, o, 26.5f, 1.5f - kotlin.math.abs(tail) * 0.5f, 0.6f, kotlin.math.abs(tail) + 0.4f)
            // cabin: a rounded red body with a white band and a window at the front
            drawRoundRect(red, o + Offset(0f, 0.5f * u), Size(15f * u, 7f * u), androidx.compose.ui.geometry.CornerRadius(3f * u, 3f * u))
            box(white, o, 3f, 4.5f, 11f, 1f)
            drawRoundRect(glass, o + Offset(0.8f * u, 1.5f * u), Size(4.5f * u, 2.6f * u), androidx.compose.ui.geometry.CornerRadius(1.2f * u, 1.2f * u))
            box(glass, o, 6.5f, 1.5f, 3f, 2f)
            // skids
            box(dark, o, 3f, 7.5f, 1f, 1.5f)
            box(dark, o, 11f, 7.5f, 1f, 1.5f)
            box(dark, o, 1f, 9f, 13f, 0.7f)
            // mast and main rotor: its width shrinks and grows, so it seems to turn
            box(dark, o, 7f, -1.2f, 1f, 1.7f)
            val blade = kotlin.math.abs(kotlin.math.cos(sceneClock * 18f)) * 15f + 1f
            box(dark, o, 7.5f - blade, -1.6f, blade * 2f, 0.6f)
            if (nightness > 0.3f && (sceneClock * 2f).toInt() % 2 == 0) {
                drawCircle(Color(0xFFFF3B30), radius = 0.8f * u, center = o + Offset(13f * u, 0.4f * u))
            }
        }

        /** A flag in the app's blue with OPUM on it, waving from the pole. */
        private fun DrawScope.drawOpumFlag(foot: Offset) {
            val u = scale
            box(Color(0xFF9E9E9E), foot, 0f, -34f, 1f, 34f)
            drawCircle(Color(0xFFBDBDBD), radius = 1f * u, center = foot + Offset(0.5f * u, -34.5f * u))
            val blue = lerp(Color(0xFF1EA8FF), Color(0xFF0E5A8C), nightness)
            val letters = lerp(Color.White, Color(0xFFDDE6F0), nightness)
            for (c in 0 until OPUM_W) {
                // the free end waves more than the end at the pole
                val dy = kotlin.math.sin(sceneClock * 5f - c * 0.45f) * 0.9f * (c / OPUM_W.toFloat())
                box(blue, foot, 1f + c, -33f + dy, 1f, 9f)
                for (r in 0 until 5) if (OPUM_GLYPHS[r][c] == '#') box(letters, foot, 1f + c, -31f + dy + r, 1f, 1f)
            }
        }

        private fun DrawScope.drawFlag(foot: Offset) {
            val u = scale
            drawRect(Color(0xFF9E9E9E), foot - Offset(0f, 30 * u), Size(u, 30 * u))
            val flag = foot + Offset(u, -30 * u)
            drawRect(Color(0xFFDA291C), flag, Size(10 * u, 10 * u))
            drawRect(Color.White, flag + Offset(4 * u, 2 * u), Size(2 * u, 6 * u))
            drawRect(Color.White, flag + Offset(2 * u, 4 * u), Size(6 * u, 2 * u))
        }

        /**
         * A mountain range as one path: peaks every [period] units, [height] high, scrolled by [shift]. Snow caps follow
         * the outline down from each summit, so their edges lie on the slopes.
         */
        private fun DrawScope.drawRange(groundPx: Float, shift: Float, period: Float, height: Float, color: Color, snow: Boolean, matterhorn: Boolean) {
            val u = scale
            val xs = ArrayList<Float>()
            val ys = ArrayList<Float>()
            val summits = ArrayList<Int>()     // index of each summit in xs / ys
            val caps = ArrayList<Float>()      // depth of its snow cap, in pixels
            fun vertex(x: Float, y: Float) { xs.add(x * u); ys.add(y) }
            vertex(0f, groundPx)
            var x = -(shift % period) - period
            var i = (shift / period).toInt()
            while (x < worldW + period) {
                // three peaks per period, of different heights; the first of every third period is the Matterhorn
                val horn = matterhorn && i % 3 == 0
                val peaks = if (horn) listOf(0.2f to 1.25f, 0.5f to 0.7f, 0.8f to 0.85f) else listOf(0.15f to 0.75f, 0.45f to 1f, 0.78f to 0.6f)
                var px = x
                for ((at, hf) in peaks) {
                    val peakX = x + at * period
                    val peakY = groundPx - height * hf * u
                    vertex(px, groundPx - height * 0.25f * u)
                    val crooked = horn && hf > 1.2f
                    if (crooked) vertex(peakX - 6f, peakY + 8f * u)   // the Matterhorn's hooked summit
                    summits.add(xs.size); caps.add(height * hf * 0.22f * u)
                    vertex(peakX, peakY)
                    if (crooked) vertex(peakX + 3f, peakY + 3f * u)
                    px = peakX + period * 0.15f
                }
                x += period
                i++
            }
            vertex(worldW, groundPx)
            val path = Path()
            path.moveTo(xs[0], ys[0])
            for (k in 1 until xs.size) path.lineTo(xs[k], ys[k])
            path.close()
            drawPath(path, color)
            if (!snow) return
            val snowPath = Path()
            for ((n, top) in summits.withIndex()) {
                val line = ys[top] + caps[n]
                // from the summit along the outline to where it reaches the snow line, on either side
                fun edge(dir: Int, into: MutableList<Offset>) {
                    var k = top
                    while (k + dir in xs.indices) {
                        val nk = k + dir
                        if (ys[nk] >= line) {
                            val f = (line - ys[k]) / (ys[nk] - ys[k])
                            into.add(Offset(xs[k] + (xs[nk] - xs[k]) * f, line))
                            return
                        }
                        into.add(Offset(xs[nk], ys[nk]))
                        k = nk
                    }
                }
                val left = ArrayList<Offset>(); val right = ArrayList<Offset>()
                edge(-1, left); edge(1, right)
                if (left.isEmpty() || right.isEmpty()) continue
                snowPath.moveTo(xs[top], ys[top])
                for (p in right) snowPath.lineTo(p.x, p.y)
                // a ragged lower edge, a little above and below the snow line
                val r = right.last(); val l = left.last()
                for ((t, f) in listOf(0.25f to 1.18f, 0.5f to 0.82f, 0.75f to 1.12f)) {
                    snowPath.lineTo(r.x + (l.x - r.x) * t, ys[top] + caps[n] * f)
                }
                for (p in left.asReversed()) snowPath.lineTo(p.x, p.y)
                snowPath.close()
            }
            drawPath(snowPath, lerp(Color.White, Color(0xFFB8C4DA), nightness))
        }
    }

    companion object {
        private const val START_SPEED = 120f
        private const val MAX_SPEED = 300f
        private const val GRAVITY = 1500f
        private const val JUMP = 330f
        private const val IBEX_X = 22f
        private const val IBEX_W = 29f
        private const val IBEX_H = 23f
        private const val DUCK_W = 31f
        private const val DUCK_H = 14f

        // background things (2026-11-28)
        private const val PROP_SWISS_FLAG = 0
        private const val PROP_OPUM_FLAG = 1
        private const val PROP_CHALET = 2
        private const val PROP_TRACTOR = 3
        private const val PROP_WATERFALL = 10
        /** How fast the hills and the meadow's back edge pass, compared with the ground. */
        private const val HILL_SPEED = 0.25f
        private const val EDGE_SPEED = 0.6f
        /** Least room before the next thing comes (a random part of it again is added). */
        private const val PROP_GAP_HILLS = 260f
        private const val PROP_GAP_EDGE = 150f
        /** The tractor's own speed (units a second), so it falls behind the rest a little slower. */
        private const val TRACTOR_DRIVE = 14f
        /** Size of the things at the meadow's back edge compared with the obstacles. */
        private const val EDGE_SIZE = 0.75f
        /** The helicopter's own speed (units a second). */
        private const val HELI_SPEED = 55f
        /** Depth (height on screen) of the strip at the back of the meadow. */
        private const val BACK_DEPTH = 7f

        /** OPUM in a 3 × 5 pixel font (M is 5 wide), one space between letters and one at either end. */
        private val OPUM_GLYPHS = listOf(
            ".###.###.#.#.#...#.",
            ".#.#.#.#.#.#.##.##.",
            ".#.#.###.#.#.#.#.#.",
            ".#.#.#...#.#.#...#.",
            ".###.#...###.#...#.",
        )
        private val OPUM_W = OPUM_GLYPHS[0].length

        fun open(context: Context) {
            context.startActivity(Intent(context, IbexGameActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** The pictures, as small pixel maps ('.' = clear); one map character per colour. */
private object Sprites {
    private val palette = mapOf(
        'B' to 0xFF9C8576.toInt(),   // ibex grey brown
        'D' to 0xFF6E5A4D.toInt(),   // shade, far legs, beard
        'L' to 0xFFBCAA9A.toInt(),   // light belly
        'H' to 0xFF5E4A3A.toInt(),   // horn
        'h' to 0xFF3A2D23.toInt(),   // horn ridges
        'K' to 0xFF1A1A1A.toInt(),   // eye, hooves
        'W' to 0xFFFFFFFF.toInt(),
        'G' to 0xFF8C8C8C.toInt(),   // rock grey
        'g' to 0xFF6B6B6B.toInt(),
        'S' to 0xFFF2F6FA.toInt(),   // snow
        'Y' to 0xFFE0A526.toInt(),   // bell gold
        'y' to 0xFFB57F12.toInt(),
        'R' to 0xFFDA291C.toInt(),   // Swiss red
        'M' to 0xFFC9D1D9.toInt(),   // churn metal
        'm' to 0xFF8E99A4.toInt(),
        'E' to 0xFF6B4423.toInt(),   // eagle brown
        'e' to 0xFF4A2E17.toInt(),
        'O' to 0xFFE8B04A.toInt(),   // eagle head gold
        'P' to 0xFFF2C230.toInt(),   // beak
    )

    private fun bitmap(rows: List<String>): ImageBitmap {
        val w = rows.maxOf { it.length }
        val bmp = createBitmap(w, rows.size)
        for ((y, row) in rows.withIndex()) for ((x, c) in row.withIndex()) {
            val color = palette[c] ?: continue
            bmp[x, y] = color
        }
        return bmp.asImageBitmap()
    }

    val ibexA = bitmap(listOf(
        "..............hhh............",
        "............hhHHHhhhh........",
        "...........hhH...HHHHH.......",
        "...........hH.......hH.......",
        "..........hH........hHH......",
        "..........hH.........hHH.....",
        "..........hH.........hDD.....",
        "...........h.........DBBBB...",
        "....................DBBBKBBB.",
        ".....BBBBBBBBBBBBBBBBBBBBBBBD",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBBD",
        "..DDBBBBBBBBBBBBBBBBBBB.DDD..",
        "...DBBBBBBBBBBBBBBBBBBB..DD..",
        "...DBBBBBBBBBBBBBBBBBBB..D...",
        "...DBBBBBBBBBBBBBBBB.........",
        "....LLLLLLLLLLLLLLL..........",
        ".....BBDLLLLLLLLD.BB.........",
        ".....BBD........D.BB.........",
        ".....BBD........D.BB.........",
        "....BB..D......D...BB........",
        "....BB..D......D...BB........",
        "....BB..D......D...BB........",
        "....KK..K......K...KK........",
    ))
    val ibexB = bitmap(listOf(
        "..............hhh............",
        "............hhHHHhhhh........",
        "...........hhH...HHHHH.......",
        "...........hH.......hH.......",
        "..........hH........hHH......",
        "..........hH.........hHH.....",
        "..........hH.........hDD.....",
        "...........h.........DBBBB...",
        "....................DBBBKBBB.",
        ".....BBBBBBBBBBBBBBBBBBBBBBBD",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBBD",
        "..DDBBBBBBBBBBBBBBBBBBB.DDD..",
        "...DBBBBBBBBBBBBBBBBBBB..DD..",
        "...DBBBBBBBBBBBBBBBBBBB..D...",
        "...DBBBBBBBBBBBBBBBB.........",
        "....LLLLLLLLLLLLLLL..........",
        "......DBBLLLLLLLLDBB.........",
        "......DBB........DBB.........",
        "......DBB........DBB.........",
        "......DBB........DBB.........",
        "......DBB........DBB.........",
        "......DBB........DBB.........",
        "......KKK........KKK.........",
    ))
    val ibexJump = bitmap(listOf(
        "..............hhh............",
        "............hhHHHhhhh........",
        "...........hhH...HHHHH.......",
        "...........hH.......hH.......",
        "..........hH........hHH......",
        "..........hH.........hHH.....",
        "..........hH.........hDD.....",
        "...........h.........DBBBB...",
        "....................DBBBKBBB.",
        ".....BBBBBBBBBBBBBBBBBBBBBBBD",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBBD",
        "..DDBBBBBBBBBBBBBBBBBBB.DDD..",
        "...DBBBBBBBBBBBBBBBBBBB..DD..",
        "...DBBBBBBBBBBBBBBBBBBB..D...",
        "...DBBBBBBBBBBBBBBBB.........",
        "....LLLLLLLLLLLLLLL..........",
        "....BB.LLLLLLLLLL.BBB........",
        "...BB..............BBB.......",
        "..BB.................KK......",
        "..KK.........................",
        ".............................",
        ".............................",
        ".............................",
    ))
    val ibexHit = bitmap(listOf(
        "..............hhh............",
        "............hhHHHhhhh........",
        "...........hhH...HHHHH.......",
        "...........hH.......hH.......",
        "..........hH........hHH......",
        "..........hH.........hHH.....",
        "..........hH.........hDD.....",
        "...........h.........DBBBB...",
        "....................DBBBWBBB.",
        ".....BBBBBBBBBBBBBBBBBBBBBBBD",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBBD",
        "..DDBBBBBBBBBBBBBBBBBBB.DDD..",
        "...DBBBBBBBBBBBBBBBBBBB..DD..",
        "...DBBBBBBBBBBBBBBBBBBB..D...",
        "...DBBBBBBBBBBBBBBBB.........",
        "....LLLLLLLLLLLLLLL..........",
        ".....BBDLLLLLLLLD.BB.........",
        ".....BBD........D.BB.........",
        ".....BBD........D.BB.........",
        "....BB..D......D...BB........",
        "....BB..D......D...BB........",
        "....BB..D......D...BB........",
        "....KK..K......K...KK........",
    ))
    val ibexDuckA = bitmap(listOf(
        "...............................",
        "................hhhhhhh........",
        ".............hhhHHHHHHHHH......",
        "...........hhHHH........hH.....",
        ".....BBBBBBBBBBBBBBBBBB.BBBBB..",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBKBBB",
        "...DBBBBBBBBBBBBBBBBBBBBBBBBBBB",
        "...DBBBBBBBBBBBBBBBBBBBBBBBBBBD",
        "...DBBBBBBBBBBBBBBBBBBBBB..DDD.",
        "....BLLLLLLLLLLLLLLLLLLBB...DD.",
        "....BB.B..........B.B..........",
        "....BB..BB.......B...BB........",
        "....BB..BB......BB...BB........",
        "....KK..KK......KK...KK........",
    ))
    val ibexDuckB = bitmap(listOf(
        "...............................",
        "................hhhhhhh........",
        ".............hhhHHHHHHHHH......",
        "...........hhHHH........hH.....",
        ".....BBBBBBBBBBBBBBBBBB.BBBBB..",
        ".DD..BBBBBBBBBBBBBBBBBBBBBBKBBB",
        "...DBBBBBBBBBBBBBBBBBBBBBBBBBBB",
        "...DBBBBBBBBBBBBBBBBBBBBBBBBBBD",
        "...DBBBBBBBBBBBBBBBBBBBBB..DDD.",
        "....BLLLLLLLLLLLLLLLLLLBB...DD.",
        "......BB...........BB..........",
        "......BB...........BB..........",
        "......BB...........BB..........",
        "......KK...........KK..........",
    ))

    val rock = bitmap(listOf(
        "......SSSS......",
        "....SSSSSSS.....",
        "...SGSSSGGSS....",
        "..GGGGSGGGGGG...",
        "..GGgGGGGGgGGG..",
        ".GGGGGGgGGGGGG..",
        ".GgGGGGGGGGGgGG.",
        "GGGGGgGGGGGGGGG.",
        "GGGGGGGGGGgGGGGG",
        "GgGGGGGGGGGGGGGG",
        "gggggggggggggggg",
    ))
    val cowbell = bitmap(listOf(
        "....RRR....",
        "...RWRWR...",
        "...R...R...",
        "...yyyyy...",
        "..yYYYYYy..",
        "..YYYYYYY..",
        "..YYYWYYY..",
        ".yYYYYYYYy.",
        ".YYYYYYYYY.",
        ".YYYYYYYYY.",
        "yYYYYYYYYYy",
        "YYYYYYYYYYY",
        "yyyyyyyyyyy",
        "....mKm....",
    ))
    val churn = bitmap(listOf(
        "...mMMm...",
        "..mMMMMm..",
        "...MMMM...",
        "...MMMM...",
        "..mMMMMm..",
        ".mMMMMMMm.",
        "mMMMMMMMMm",
        "MMMWMMMMMM",
        "MMMWMMMMMM",
        "mmmmmmmmmm",
        "MRRRRRRRRM",
        "MRRWWRRRRM",
        "MMMMMMMMMM",
        "MMMMMMMMMM",
        "mMMMMMMMMm",
        "mmmmmmmmmm",
    ))
    val eagleUp = bitmap(listOf(
        "eE....................",
        ".eEE..................",
        "..eEEE................",
        "...eEEEE.......OO.....",
        "....eEEEEE...OOOOO....",
        ".....EEEEEEEEOOKOPP...",
        "......EEEEEEEEOOO.PP..",
        "....EEEEEEEEEEE.......",
        "..eEEEE..EEEEE........",
        ".........E..E.........",
        "........PP..PP........",
        "......................",
    ))
    val eagleDown = bitmap(listOf(
        "......................",
        "...............OO.....",
        ".............OOOOO....",
        ".....EEEEEEEEOOKOPP...",
        "....EEEEEEEEEEOOO.PP..",
        "...eEEEEEEEEEEE.......",
        "..eEEEE..EEEEEE.......",
        ".eEEE.....eEEEE.......",
        "eEE........eEEE.......",
        "eE..........eEE.......",
        "..............eE......",
        "......................",
    ))
}
