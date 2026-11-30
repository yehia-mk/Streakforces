package com.streakforces.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.streakforces.app.StreakforcesApp
import java.time.LocalDate

/** A tap on a widget's check button: ticks or unticks today (SPEC.md M9 rules 2 and 3). */
class ToggleHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val container = (context.applicationContext as StreakforcesApp).container
        val habitId = parameters[HabitId]
        val shownDate = parameters[ShownDate]?.let(LocalDate::ofEpochDay)
        val done = parameters[Done]
        if (habitId != null && shownDate != null && done != null) {
            val habit = container.habitRepository.getHabit(habitId)?.habit
            val tap = WidgetTapRules.decide(shownDate, container.timeSource.today(), habit)
            if (tap == WidgetTap.CHECK_IN) {
                container.habitRepository.setCompleted(habitId, shownDate, done)
            }
        }
        // Redraw this widget straight away (the others follow through WidgetRefresher).
        TodayWidget().update(context, glanceId)
    }

    companion object {
        val HabitId = ActionParameters.Key<Long>("habitId")

        /** The day the widget showed when tapped, as an epoch day. */
        val ShownDate = ActionParameters.Key<Long>("shownDate")

        /** True to tick, false to untick. */
        val Done = ActionParameters.Key<Boolean>("done")
    }
}
