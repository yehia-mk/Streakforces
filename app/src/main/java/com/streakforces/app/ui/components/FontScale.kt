package com.streakforces.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * From this text size up (the phone's Settings → Display → Font size), rows that would squeeze
 * words into a narrow column are stacked instead (Quit card, goal picker, Today subtitles).
 * Android's sizes are 0.85, 1, 1.15, 1.3, 1.5, 1.8 and 2.
 */
const val LARGE_FONT_SCALE = 1.5f

/**
 * The biggest text size used inside dense grids (calendar, heatmap, chart labels). Their cells
 * have a fixed share of the screen width, so bigger text would be cut off; everything around
 * them still follows the phone's full text size.
 */
const val DENSE_MAX_FONT_SCALE = 1.3f

/** True when the phone's text size is [LARGE_FONT_SCALE] or more. */
@Composable
@ReadOnlyComposable
fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= LARGE_FONT_SCALE

/** Draws [content] with the text size capped at [maxScale] (see [DENSE_MAX_FONT_SCALE]). */
@Composable
fun CappedFontScale(maxScale: Float = DENSE_MAX_FONT_SCALE, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= maxScale) {
        content()
    } else {
        CompositionLocalProvider(LocalDensity provides Density(density.density, maxScale), content = content)
    }
}
