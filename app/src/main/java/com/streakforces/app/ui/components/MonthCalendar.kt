package com.streakforces.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.domain.calc.CalendarDay
import com.streakforces.app.domain.calc.CalendarMonth
import com.streakforces.app.domain.calc.DayMark
import com.streakforces.app.domain.time.weekDays
import com.streakforces.app.ui.theme.habitColors
import java.time.DayOfWeek
import java.time.LocalDate

/** A month calendar always draws this many rows, so swiping between months never changes its height. */
private const val ROWS = 6
private val ROW_HEIGHT = 44.dp
private val DOT_SIZE = 38.dp
private val WEEK_COLUMN_WIDTH = 28.dp

/**
 * One month of a habit's calendar: weekday names, then a row per week. Done days are filled
 * with the habit's color, missed days get a soft outline, clean days a soft tint and slip days
 * a ring and a small dot. With [CalendarMonth.showWeekColumn], weeks that met a weekly goal get a ✓.
 * Days [canToggle] allows can be tapped.
 */
@Composable
fun MonthCalendar(
    month: CalendarMonth,
    firstDayOfWeek: DayOfWeek,
    colorKey: String,
    today: LocalDate,
    canToggle: (LocalDate) -> Boolean,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The numbers stop growing at DENSE_MAX_FONT_SCALE, so two digits always fit in a day's circle.
    CappedFontScale { MonthCalendarContent(month, firstDayOfWeek, colorKey, today, canToggle, onDayClick, modifier) }
}

@Composable
private fun MonthCalendarContent(
    month: CalendarMonth,
    firstDayOfWeek: DayOfWeek,
    colorKey: String,
    today: LocalDate,
    canToggle: (LocalDate) -> Boolean,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val showWeekColumn = month.showWeekColumn
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().height(labelHeight + 8.dp), verticalAlignment = Alignment.CenterVertically) {
            weekDays(firstDayOfWeek).forEach { day ->
                Text(
                    text = formatWeekdayShort(day),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clearAndSetSemantics {},
                )
            }
            if (showWeekColumn) Box(Modifier.width(WEEK_COLUMN_WIDTH))
        }
        for (index in 0 until ROWS) {
            val week = month.weeks.getOrNull(index)
            Row(modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                if (week == null) {
                    Box(Modifier.weight(1f))
                } else {
                    week.days.forEach { day ->
                        DayCell(day, colorKey, today, canToggle, onDayClick)
                    }
                    if (showWeekColumn) WeekMark(goalMet = week.goalMet, colorKey = colorKey)
                }
            }
        }
    }
}

@Composable
private fun RowScope.DayCell(
    day: CalendarDay?,
    colorKey: String,
    today: LocalDate,
    canToggle: (LocalDate) -> Boolean,
    onDayClick: (LocalDate) -> Unit,
) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).height(ROW_HEIGHT)) {
        if (day != null) DayDot(day, colorKey, today, canToggle(day.date)) { onDayClick(day.date) }
    }
}

@Composable
private fun DayDot(day: CalendarDay, colorKey: String, today: LocalDate, clickable: Boolean, onClick: () -> Unit) {
    val colors = habitColors(colorKey)
    val scheme = MaterialTheme.colorScheme
    val background = when (day.mark) {
        DayMark.DONE -> colors.main
        DayMark.CLEAN -> colors.container
        else -> Color.Transparent
    }
    val textColor = when {
        day.mark == DayMark.DONE -> colors.onMain
        day.isFuture -> scheme.onSurface.copy(alpha = 0.38f)
        day.mark == DayMark.MISSED -> scheme.onSurfaceVariant
        else -> scheme.onSurface
    }
    val description = dayDescription(day, today)
    val state = when (day.mark) {
        DayMark.DONE -> stringResource(R.string.state_done)
        DayMark.MISSED -> stringResource(R.string.calendar_missed)
        DayMark.CLEAN -> stringResource(R.string.calendar_clean)
        DayMark.SLIP -> stringResource(R.string.calendar_slip)
        DayMark.NONE -> if (clickable) stringResource(R.string.state_not_done) else ""
    }

    var modifier = Modifier
        .size(DOT_SIZE)
        .clip(CircleShape)
        .background(background)
    if (day.mark == DayMark.MISSED) modifier = modifier.border(1.5.dp, colors.main.copy(alpha = 0.45f), CircleShape)
    if (day.mark == DayMark.SLIP) modifier = modifier.border(2.dp, colors.main, CircleShape)
    val haptics = LocalHapticFeedback.current
    if (clickable) {
        modifier = modifier.clickable {
            haptics.performHapticFeedback(if (day.mark == DayMark.DONE) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            onClick()
        }
    }
    modifier = modifier.clearAndSetSemantics {
        contentDescription = description
        stateDescription = state
        if (clickable) role = Role.Checkbox
    }

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Text(
            text = day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (day.isToday) TextDecoration.Underline else null,
            color = textColor,
        )
        if (day.mark == DayMark.SLIP) {
            Box(
                Modifier
                    .offset(y = 12.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.main),
            )
        }
    }
}

/** "Today", "Thu, Nov 26" ... plus how many slips, for screen readers. */
@Composable
private fun dayDescription(day: CalendarDay, today: LocalDate): String {
    val date = formatShortDate(
        date = day.date,
        today = today,
        todayLabel = stringResource(R.string.nav_today),
        yesterdayLabel = stringResource(R.string.day_yesterday),
    )
    return if (day.slips > 1) stringResource(R.string.calendar_slips_count, date, day.slips) else date
}

@Composable
private fun WeekMark(goalMet: Boolean, colorKey: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.width(WEEK_COLUMN_WIDTH).height(ROW_HEIGHT)) {
        if (goalMet) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(R.string.calendar_week_met),
                tint = habitColors(colorKey).main,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** What a calendar key entry explains. */
enum class LegendKey { DONE, MISSED, CLEAN, SLIP, WEEK_MET }

/** A small key under the calendar: a sample mark and its meaning. Entries move to a new line when they don't fit. */
@Composable
fun CalendarLegend(items: List<Pair<LegendKey, String>>, colorKey: String, modifier: Modifier = Modifier) {
    val colors = habitColors(colorKey)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        items.forEach { (key, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val sample = Modifier.size(12.dp).clip(CircleShape)
                when (key) {
                    LegendKey.DONE -> Box(sample.background(colors.main))
                    LegendKey.MISSED -> Box(sample.border(1.5.dp, colors.main.copy(alpha = 0.45f), CircleShape))
                    LegendKey.CLEAN -> Box(sample.background(colors.container))
                    LegendKey.SLIP -> Box(contentAlignment = Alignment.Center, modifier = sample.border(1.5.dp, colors.main, CircleShape)) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(colors.main))
                    }
                    LegendKey.WEEK_MET ->
                        Icon(Icons.Filled.Check, contentDescription = null, tint = colors.main, modifier = Modifier.size(14.dp))
                }
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
