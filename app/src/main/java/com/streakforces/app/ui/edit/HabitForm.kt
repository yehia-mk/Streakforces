package com.streakforces.app.ui.edit

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.ui.theme.HabitColor
import java.text.BreakIterator
import java.time.LocalDateTime

const val MAX_NAME_LENGTH = 60

/**
 * Common picks for the emoji grids (23 + "no icon" = 4 full rows of 6). Any other emoji can be
 * typed with the keyboard. All of these are Emoji 5.0 or older, so every supported Android version (10+) can show them.
 */
val SUGGESTED_BUILD_EMOJI = listOf(
    "📚", "🏃", "💪", "🧘", "💧", "🥗", "🍎", "😴",
    "🙏", "✍️", "🎓", "💻", "🎸", "🎨", "🏠", "🌱",
    "🚶", "🚴", "🏊", "🧠", "💊", "📵", "💰",
)

val SUGGESTED_QUIT_EMOJI = listOf(
    "🚬", "🍺", "🍷", "🥃", "🍔", "🍟", "🍕", "🍩",
    "🍫", "🍬", "🥤", "☕", "📱", "📵", "🎮", "📺",
    "🛒", "💸", "🎲", "😠", "🛌", "💅", "💊",
)

fun suggestedEmoji(type: HabitType): List<String> =
    if (type == HabitType.BUILD) SUGGESTED_BUILD_EMOJI else SUGGESTED_QUIT_EMOJI

/** What the Add (later also Edit) habit form holds while it's being filled in. */
data class HabitForm(
    val type: HabitType = HabitType.BUILD,
    val name: String = "",
    val emoji: String? = null,
    val colorKey: String = HabitColor.Default.key,
    val period: GoalPeriod = GoalPeriod.DAY,
    /** Remembered per period, so switching week → month → week keeps the user's numbers. */
    val weeklyTimes: Int = 3,
    val monthlyTimes: Int = 10,
    /** Quit habits: when the clean streak starts, on the phone's clock (defaults to now). */
    val cleanSince: LocalDateTime = LocalDateTime.of(2000, 1, 1, 0, 0),
) {
    val times: Int
        get() = when (period) {
            GoalPeriod.DAY -> 1
            GoalPeriod.WEEK -> weeklyTimes
            GoalPeriod.MONTH -> monthlyTimes
        }

    val trimmedName: String get() = name.trim()
    val canSave: Boolean get() = trimmedName.isNotEmpty()

    fun withName(value: String) = copy(name = value.take(MAX_NAME_LENGTH))

    fun withPeriod(value: GoalPeriod) = copy(period = value)

    /** Changes the times for the current period by [delta], staying inside the allowed range. */
    fun stepTimes(delta: Int): HabitForm {
        val range = Goal.timesRange(period)
        val newTimes = (times + delta).coerceIn(range.first, range.last)
        return when (period) {
            GoalPeriod.DAY -> this
            GoalPeriod.WEEK -> copy(weeklyTimes = newTimes)
            GoalPeriod.MONTH -> copy(monthlyTimes = newTimes)
        }
    }
}

/**
 * Keeps only the first character the user sees (one emoji, even a multi-part one like 👍🏽 or a
 * flag), or null if there's nothing but spaces.
 */
fun firstGrapheme(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    val end = iterator.next()
    return if (end == BreakIterator.DONE) trimmed else trimmed.substring(0, end)
}
