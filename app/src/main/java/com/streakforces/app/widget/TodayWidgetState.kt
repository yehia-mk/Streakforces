package com.streakforces.app.widget

import com.streakforces.app.domain.calc.DaySummary
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.today.QuitHabitRow
import com.streakforces.app.ui.today.TodayHabitRow
import com.streakforces.app.ui.today.TodayViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * What the home-screen widget shows: today's Build habits with their check state and the Quit
 * habits' clean days. Built with the Today screen's own logic, so both always agree.
 */
data class TodayWidgetState(
    /** The day shown. Taps only tick habits while this is still today (SPEC.md M9 rule 3). */
    val date: LocalDate,
    val theme: ThemeMode,
    val habits: List<TodayHabitRow>,
    val quitHabits: List<QuitHabitRow>,
    val summary: DaySummary,
) {
    val isEmpty: Boolean get() = habits.isEmpty() && quitHabits.isEmpty()

    /** "All done for today!": the same rule as on Today. */
    val showCelebration: Boolean get() = summary.allEveryDayDone

    /** "X of Y done" only when there's something to count (as on Today). */
    val showSummary: Boolean get() = summary.total > 0

    /** "Build" / "Quit" titles only help when both kinds are shown (as on Today). */
    val showSections: Boolean get() = habits.isNotEmpty() && quitHabits.isNotEmpty()

    companion object {
        fun build(
            habits: List<HabitWithHistory>,
            settings: AppSettings,
            firstDayOfWeek: DayOfWeek,
            now: ZonedDateTime,
        ): TodayWidgetState {
            val today = now.toLocalDate()
            val day = TodayViewModel.buildState(today, today, habits, firstDayOfWeek, now)
            return TodayWidgetState(
                date = today,
                theme = settings.theme,
                habits = day.habits,
                quitHabits = day.quitHabits,
                summary = day.summary,
            )
        }
    }
}

/** What a tap on a widget's check button does. */
enum class WidgetTap {
    /** Save the tick (or untick) for today. */
    CHECK_IN,

    /** Save nothing; just redraw the widget (it was out of date). */
    REFRESH_ONLY,
}

object WidgetTapRules {
    /**
     * A tap ticks only when the widget still shows today and the habit is an active Build habit.
     * A widget left showing yesterday after midnight would otherwise tick a day the owner didn't
     * mean; a habit deleted or archived in the app in the meantime has nothing to tick.
     */
    fun decide(shownDate: LocalDate, today: LocalDate, habit: Habit?): WidgetTap = when {
        shownDate != today -> WidgetTap.REFRESH_ONLY
        habit == null || habit.archivedAt != null || habit.type != HabitType.BUILD -> WidgetTap.REFRESH_ONLY
        else -> WidgetTap.CHECK_IN
    }
}
