package com.streakforces.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.domain.calc.Heatmap
import com.streakforces.app.domain.calc.HeatmapCalculator
import com.streakforces.app.domain.calc.HeatmapDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LABEL_COLUMN_WIDTH = 34.dp
private val CELL_SHAPE = RoundedCornerShape(3.dp)
private val monthShort = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

/** Test tag of a heatmap square: "heatmap-2026-11-26". */
fun heatmapCellTag(date: LocalDate) = "heatmap-$date"

/** The color of a heatmap level: a faint square for 0, then the app color, stronger for higher levels (darker in light mode, brighter in dark mode). */
@Composable
fun heatmapColor(level: Int): Color {
    val scheme = MaterialTheme.colorScheme
    return when (level.coerceIn(0, HeatmapCalculator.LEVELS)) {
        0 -> scheme.onSurface.copy(alpha = 0.07f)
        1 -> scheme.primary.copy(alpha = 0.28f)
        2 -> scheme.primary.copy(alpha = 0.5f)
        3 -> scheme.primary.copy(alpha = 0.75f)
        else -> scheme.primary
    }
}

/**
 * A GitHub-style heatmap: a column per week (oldest left), a row per weekday (the week's first
 * day on top), month names over the weeks where a month begins. Future days are left blank.
 * Tapping a square selects it; [selected] gets an outline.
 */
@Composable
fun HeatmapGrid(
    heatmap: Heatmap,
    today: LocalDate,
    selected: LocalDate?,
    onDayClick: (HeatmapDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Its labels stop growing at DENSE_MAX_FONT_SCALE, so they fit beside and over the squares.
    CappedFontScale { HeatmapGridContent(heatmap, today, selected, onDayClick, modifier) }
}

@Composable
private fun HeatmapGridContent(
    heatmap: Heatmap,
    today: LocalDate,
    selected: LocalDate?,
    onDayClick: (HeatmapDay) -> Unit,
    modifier: Modifier,
) {
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val weeks = heatmap.weeks
    val firstDay = weeks.firstOrNull()?.start?.dayOfWeek ?: return
    Column(modifier = modifier.fillMaxWidth()) {
        // Month names, over the week that holds the 1st (the first column always gets one unless a 1st is right next to it).
        Row(modifier = Modifier.fillMaxWidth().height(labelHeight + 2.dp)) {
            Box(Modifier.width(LABEL_COLUMN_WIDTH))
            weeks.forEachIndexed { index, week ->
                val firstOfMonth = (0L until 7L).map { week.start.plusDays(it) }.firstOrNull { it.dayOfMonth == 1 }
                val nextHasFirst = weeks.drop(index + 1).take(2).any { w -> (0L until 7L).any { w.start.plusDays(it).dayOfMonth == 1 } }
                val label = when {
                    firstOfMonth != null -> firstOfMonth.format(monthShort)
                    index == 0 && !nextHasFirst -> week.start.format(monthShort)
                    else -> null
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.BottomStart) {
                    label?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true).clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
        // One row per weekday (the week's first day on top), names on every other row like GitHub's.
        (0 until 7).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.width(LABEL_COLUMN_WIDTH)) {
                    if (row % 2 == 0) {
                        Text(
                            text = formatWeekdayShort(firstDay.plus(row.toLong())),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
                weeks.forEach { week ->
                    Box(modifier = Modifier.weight(1f).aspectRatio(1f).padding(1.5.dp)) {
                        week.days[row]?.let { day -> HeatmapCell(day, day.date == selected, onDayClick, today) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapCell(day: HeatmapDay, isSelected: Boolean, onDayClick: (HeatmapDay) -> Unit, today: LocalDate) {
    val description = heatmapDayText(day, today)
    var modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .clip(CELL_SHAPE)
        .background(heatmapColor(day.level))
    if (isSelected) modifier = modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CELL_SHAPE)
    else if (day.isToday) modifier = modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CELL_SHAPE)
    Box(
        modifier
            .clickable { onDayClick(day) }
            .testTag(heatmapCellTag(day.date))
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                this.selected = isSelected
            },
    )
}

/** "Thu, Nov 26: 3 of 5 done", or "...: nothing to do" before any habit existed. */
@Composable
fun heatmapDayText(day: HeatmapDay, today: LocalDate): String {
    val date = formatShortDate(
        date = day.date,
        today = today,
        todayLabel = stringResource(R.string.nav_today),
        yesterdayLabel = stringResource(R.string.day_yesterday),
    )
    return if (day.total == 0) {
        stringResource(R.string.heatmap_day_nothing, date)
    } else {
        stringResource(R.string.heatmap_day_done, date, day.done, day.total)
    }
}

/** "Less ▢▢▢▢▢ More". */
@Composable
fun HeatmapLegend(modifier: Modifier = Modifier) {
    val less = stringResource(R.string.heatmap_less)
    val more = stringResource(R.string.heatmap_more)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(less, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        (0..HeatmapCalculator.LEVELS).forEach { level ->
            Box(Modifier.size(12.dp).clip(CELL_SHAPE).background(heatmapColor(level)))
        }
        Text(more, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
