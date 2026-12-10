package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * The app's "please wait" (2026-12-10): Material 3 Expressive's loading indicator, a shape that keeps morphing and
 * turning, as pull to refresh shows while the page reloads. It replaces the plain spinning circle everywhere something
 * loads for an unknown time. [color]: the theme's primary colour unless given (white over pictures and video).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    LoadingIndicator(modifier, color = if (color != Color.Unspecified) color else LoadingIndicatorDefaults.indicatorColor)
}
