package ch.opumlabs.opumbrowser.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

/**
 * How sheets, centred cards and menus come in (2026-12-10, Material 3 Expressive): all with the theme's spatial spring
 * ([OpumTheme] uses `MotionScheme.expressive()`), so they move with one feel and settle with a small bounce.
 * [move] runs 0 → 1 (springs a little past 1), [fade] 0 → 1 with the quick effects spring.
 */
class Entrance internal constructor() {
    internal val move = Animatable(0f)
    internal val fade = Animatable(0f)

    /** 0..1, for a scrim that fades in with the sheet. */
    val shown: Float get() = fade.value
}

/** Starts the entrance once, when first composed; [ready] false holds it (a menu still being placed). */
@Composable
fun rememberEntrance(ready: Boolean = true): Entrance {
    val entrance = remember { Entrance() }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        launch { entrance.fade.animateTo(1f, effects) }
        entrance.move.animateTo(1f, spatial)
    }
    return entrance
}

/**
 * A bottom sheet rising in: it comes up from a third of its height; the spring's overshoot stretches it a little
 * upward from its bottom edge instead of lifting it (so no gap opens under it).
 */
fun Modifier.riseIn(entrance: Entrance): Modifier = graphicsLayer {
    val m = entrance.move.value
    translationY = (1f - m).coerceAtLeast(0f) * size.height * 0.33f
    transformOrigin = TransformOrigin(0.5f, 1f)
    scaleY = 1f + (m - 1f).coerceAtLeast(0f) * 0.25f
    alpha = entrance.fade.value
}

/** A card or menu growing in from [origin] (a centred card: the middle; a menu: its tail). */
fun Modifier.growIn(entrance: Entrance, origin: TransformOrigin = TransformOrigin.Center): Modifier = graphicsLayer {
    val s = 0.86f + 0.14f * entrance.move.value
    scaleX = s
    scaleY = s
    transformOrigin = origin
    alpha = entrance.fade.value
}
