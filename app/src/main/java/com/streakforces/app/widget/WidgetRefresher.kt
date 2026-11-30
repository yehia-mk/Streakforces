package com.streakforces.app.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.streakforces.app.data.db.AppDatabase
import com.streakforces.app.domain.model.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Redraws the widgets whenever the app changes something they show: any habit, goal, check-in or
 * slip (ticked in the app, edited, imported from a backup...), or the Theme / first day of week.
 * Also once when the app starts, and right at midnight while it runs; otherwise the midnight
 * alarm ([MidnightRefresh]) does it.
 */
class WidgetRefresher(
    private val context: Context,
    private val database: AppDatabase,
    private val settings: Flow<AppSettings?>,
    private val today: Flow<LocalDate>,
) {
    fun start(scope: CoroutineScope) {
        val dataChanges = database.invalidationTracker
            .createFlow(*WATCHED_TABLES, emitInitialState = false)
            .map { }
        // The first settings value is the one read at start-up, not a change.
        val settingsChanges = settings.filterNotNull().distinctUntilChanged().drop(1).map { }
        val newDay = today.drop(1).map { }
        // Also once at every app start: after a force-stop (by the owner, a battery saver or a test
        // run) Android re-books the widget's drawing job as a background job that may wait until
        // the phone is charging, leaving the widget on "loading". A fresh update replaces it.
        val appStart = flowOf(Unit)
        scope.launch {
            merge(appStart, dataChanges, settingsChanges, newDay)
                .conflate()
                .collect {
                    // A burst of changes (e.g. an import) leads to one redraw.
                    delay(BATCH_MILLIS)
                    if (TodayWidgetReceiver.hasWidgets(context)) TodayWidget().updateAll(context)
                }
        }
    }

    private companion object {
        val WATCHED_TABLES = arrayOf("habit", "habit_goal", "completion", "slip")
        const val BATCH_MILLIS = 300L
    }
}
