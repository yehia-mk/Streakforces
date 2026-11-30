package com.streakforces.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.theme.DarkColors
import com.streakforces.app.ui.theme.HabitColor
import com.streakforces.app.ui.theme.LightColors

/**
 * The widget's colors: the app's own palette, following the app's Theme choice (SPEC.md M9
 * rule 4). "System default" hands both variants to the home screen, which picks one by the
 * phone's light/dark setting; Light and Dark always use theirs.
 */
class WidgetPalette(private val theme: ThemeMode) {
    val background = pick(LIGHT_BACKGROUND, DARK_BACKGROUND)
    val onSurface = pick(LightColors.onSurface, DarkColors.onSurface)
    val onSurfaceVariant = pick(LightColors.onSurfaceVariant, DarkColors.onSurfaceVariant)
    val primary = pick(LightColors.primary, DarkColors.primary)

    /** A habit's colors: [HabitColorProviders.main] fills the check, and so on (see [HabitColor]). */
    fun habit(colorKey: String): HabitColorProviders {
        val color = HabitColor.fromKey(colorKey)
        val light = color.colors(dark = false)
        val dark = color.colors(dark = true)
        return HabitColorProviders(
            main = pick(light.main, dark.main),
            onMain = pick(light.onMain, dark.onMain),
            // Widgets can't draw see-through tints reliably, so the icon's soft color is pre-mixed
            // with the widget's background.
            container = pick(light.container.compositeOver(LIGHT_BACKGROUND), dark.container.compositeOver(DARK_BACKGROUND)),
        )
    }

    private companion object {
        val LIGHT_BACKGROUND = LightColors.surfaceContainerLow
        val DARK_BACKGROUND = DarkColors.surfaceContainer
    }

    private fun pick(light: Color, dark: Color): ColorProvider = when (theme) {
        ThemeMode.SYSTEM -> ColorProvider(day = light, night = dark)
        ThemeMode.LIGHT -> ColorProvider(day = light, night = light)
        ThemeMode.DARK -> ColorProvider(day = dark, night = dark)
    }
}

class HabitColorProviders(val main: ColorProvider, val onMain: ColorProvider, val container: ColorProvider)
