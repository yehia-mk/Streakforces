package com.streakforces.app.widget

import android.content.res.Resources
import com.streakforces.app.R
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.ui.today.RowProgress
import com.streakforces.app.ui.today.TodayHabitRow

// The same texts as the Today cards (BuildHabitCard / QuitHabitCard), read from Resources because
// widgets are drawn outside the app's Compose screens.

/** "🔥 3 days  ·  1 of 3 this week", or "Start a streak". */
internal fun Resources.widgetSubtitle(row: TodayHabitRow): String {
    val streak = when {
        row.streak <= 0 -> getString(R.string.streak_none)
        row.streakUnit == GoalPeriod.DAY -> getQuantityString(R.plurals.streak_days, row.streak, row.streak)
        row.streakUnit == GoalPeriod.WEEK -> getQuantityString(R.plurals.streak_weeks, row.streak, row.streak)
        else -> getQuantityString(R.plurals.streak_months, row.streak, row.streak)
    }
    val progress = row.progress?.let { widgetProgress(it) }
    return listOfNotNull(streak, progress).joinToString("  ·  ")
}

// The widget always shows today, so its progress is always "this week/month".
private fun Resources.widgetProgress(progress: RowProgress): String = getString(
    if (progress.period == GoalPeriod.WEEK) R.string.progress_this_week else R.string.progress_this_month,
    progress.done,
    progress.target,
)

/** "3 days clean", or "Clean since today". */
internal fun Resources.widgetCleanText(clean: CleanTime): String =
    if (clean.days >= 1) {
        getQuantityString(R.plurals.clean_days, clean.days.toInt(), clean.days.toInt())
    } else {
        getString(R.string.clean_today)
    }
