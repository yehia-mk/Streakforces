package com.streakforces.app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.streakforces.app.R

/**
 * The fixed palette a habit's color is picked from. Habits store [key] (never the color value),
 * so the palette can be tuned later without touching saved data. Never rename a key.
 */
enum class HabitColor(
    val key: String,
    @param:StringRes val label: Int,
    private val light: Long,
    private val dark: Long,
) {
    Teal("teal", R.string.color_teal, 0xFF00796B, 0xFF4DB6AC),
    Green("green", R.string.color_green, 0xFF2E7D32, 0xFF81C784),
    Olive("olive", R.string.color_olive, 0xFF6B7A12, 0xFFC5D45A),
    Blue("blue", R.string.color_blue, 0xFF1565C0, 0xFF64B5F6),
    Indigo("indigo", R.string.color_indigo, 0xFF3949AB, 0xFF9FA8DA),
    Purple("purple", R.string.color_purple, 0xFF7B1FA2, 0xFFCE93D8),
    Pink("pink", R.string.color_pink, 0xFFC2185B, 0xFFF48FB1),
    Red("red", R.string.color_red, 0xFFC62828, 0xFFEF9A9A),
    Orange("orange", R.string.color_orange, 0xFFD84315, 0xFFFFAB91),
    Amber("amber", R.string.color_amber, 0xFF9A6700, 0xFFFFD54F),
    Brown("brown", R.string.color_brown, 0xFF6D4C41, 0xFFBCAAA4),
    Slate("slate", R.string.color_slate, 0xFF546E7A, 0xFFB0BEC5),
    ;

    fun colors(dark: Boolean): HabitColors {
        val main = Color(if (dark) this.dark else light)
        return HabitColors(
            main = main,
            onMain = if (dark) Color(0xFF14191A) else Color.White,
            container = main.copy(alpha = if (dark) 0.22f else 0.14f),
        )
    }

    companion object {
        val Default = Teal

        /** Unknown keys (e.g. from a newer app version's backup) fall back to the default color. */
        fun fromKey(key: String): HabitColor = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** [main] fills the check button, [onMain] is the check mark on it, [container] tints the emoji. */
@Immutable
data class HabitColors(val main: Color, val onMain: Color, val container: Color)

@Composable
fun habitColors(key: String, dark: Boolean = LocalDarkTheme.current): HabitColors =
    HabitColor.fromKey(key).colors(dark)
