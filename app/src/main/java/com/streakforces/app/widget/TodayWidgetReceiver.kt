package com.streakforces.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.streakforces.app.StreakforcesApp
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.domain.time.nextMidnight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The widget's entry point for Android. Besides the usual widget events it redraws every widget
 * at midnight (an alarm booked by [MidnightRefresh]) and when the clock or time zone changes.
 */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            MidnightRefresh.ACTION, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                // Clock broadcasts arrive even with no widget placed; there's nothing to do then.
                if (!hasWidgets(context)) return
                val timeSource = (context.applicationContext as StreakforcesApp).container.timeSource
                MidnightRefresh.schedule(context, timeSource)
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        glanceAppWidget.updateAll(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        // The last widget was removed.
        MidnightRefresh.cancel(context)
    }

    companion object {
        fun hasWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, TodayWidgetReceiver::class.java))
                .isNotEmpty()
    }
}

/**
 * Books one alarm for the start of the next day, so the widget clears yesterday's ticks. It's an
 * inexact, non-waking alarm (no special permission): it fires within a few minutes after midnight,
 * or as soon as the phone wakes up if it's asleep, which is when the widget can be seen anyway.
 */
object MidnightRefresh {
    const val ACTION = "com.streakforces.app.widget.MIDNIGHT"

    /** Android 12+ makes inexact windows at least 10 minutes; older versions keep this one. */
    private const val WINDOW_MILLIS = 60_000L

    fun schedule(context: Context, timeSource: TimeSource) {
        val at = nextMidnight(timeSource.now(), timeSource.zone()).toEpochMilli()
        context.getSystemService(AlarmManager::class.java)
            ?.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, pendingIntent(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TodayWidgetReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
