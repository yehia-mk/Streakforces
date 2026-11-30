package com.streakforces.app.ui.detail

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.domain.calc.BadgeStatus
import com.streakforces.app.domain.calc.CompletionRate
import com.streakforces.app.domain.calc.DayMark
import com.streakforces.app.domain.calc.HabitCalendar
import com.streakforces.app.domain.calc.MonthGoalResult
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.ui.components.ArchiveHabitDialog
import com.streakforces.app.domain.calc.WeeklyChart
import com.streakforces.app.ui.components.BackTopBar
import com.streakforces.app.ui.components.BarChart
import com.streakforces.app.ui.components.CalendarLegend
import com.streakforces.app.ui.components.ChartBar
import com.streakforces.app.ui.components.DeleteHabitDialog
import com.streakforces.app.ui.components.HabitAvatar
import com.streakforces.app.ui.components.HabitMenu
import com.streakforces.app.ui.components.HabitMenuActions
import com.streakforces.app.ui.components.LegendKey
import com.streakforces.app.ui.components.MonthCalendar
import com.streakforces.app.ui.components.formatMonthDay
import com.streakforces.app.ui.components.formatMonthTitle
import com.streakforces.app.ui.components.formatShortDate
import com.streakforces.app.ui.components.formatTime
import com.streakforces.app.ui.components.milestoneLabel
import com.streakforces.app.ui.components.showsAxisLabel
import com.streakforces.app.ui.theme.habitColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

@Composable
fun HabitDetailRoute(
    viewModel: HabitDetailViewModel,
    onBack: () -> Unit,
    onEdit: (habitId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isGone) { if (state.isGone) onBack() }
    HabitDetailScreen(
        state = state,
        actions = HabitDetailActions(
            onBack = onBack,
            onEdit = onEdit,
            onToggleDay = viewModel::toggleDay,
            onArchive = viewModel::askArchive,
            onDelete = viewModel::askDelete,
            onDeleteSlip = viewModel::askDeleteSlip,
            onConfirmDialog = viewModel::confirmDialog,
            onDismissDialog = viewModel::dismissDialog,
        ),
        modifier = modifier,
    )
}

data class HabitDetailActions(
    val onBack: () -> Unit = {},
    val onEdit: (habitId: Long) -> Unit = {},
    val onToggleDay: (LocalDate) -> Unit = {},
    val onArchive: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDeleteSlip: (slipId: Long) -> Unit = {},
    val onConfirmDialog: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
)

/** The screen's scrolling list (UI tests scroll it to reach badges and slips). */
const val DETAIL_LIST_TAG = "habit-detail-list"

/** A habit's own screen: its numbers, a month calendar, and (Quit) badges and slip history. */
@Composable
fun HabitDetailScreen(state: HabitDetailUiState, actions: HabitDetailActions, modifier: Modifier = Modifier) {
    val header = state.header
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            BackTopBar(title = header?.name.orEmpty(), onBack = actions.onBack) {
                if (header != null) {
                    HabitMenu(
                        habitName = header.name,
                        actions = HabitMenuActions(
                            onEdit = { actions.onEdit(header.id) },
                            onArchive = actions.onArchive,
                            onDelete = actions.onDelete,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        if (header == null) return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag(DETAIL_LIST_TAG),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { Header(state) }
            state.build?.let { build -> item(key = "build-stats") { BuildStats(build) } }
            state.quit?.let { quit -> item(key = "quit-stats") { QuitStats(quit, state.today) } }
            state.calendar?.let { calendar ->
                if (state.months.isNotEmpty()) {
                    item(key = "calendar") { CalendarCard(state, calendar, header.colorKey, actions) }
                }
            }
            state.build?.let { build ->
                if (build.weeks.isNotEmpty()) item(key = "weeks-chart") { WeeksChartCard(build, header.colorKey, state.today) }
            }
            state.quit?.let { quit ->
                if (quit.streakBars.bars.isNotEmpty()) {
                    item(key = "streaks-chart") { StreaksChartCard(quit, header.colorKey, state.today) }
                }
                item(key = "badges") { BadgesCard(quit.badges, state.today) }
                item(key = "slips-title") { SectionTitle(stringResource(R.string.detail_slip_history)) }
                if (quit.slips.isEmpty()) {
                    item(key = "slips-empty") {
                        Text(
                            text = stringResource(R.string.slip_history_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(quit.slips, key = { "slip-${it.id}" }) { slip ->
                    SlipCard(slip, state.today, onDelete = { actions.onDeleteSlip(slip.id) })
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        DetailDialog.Archive -> header?.let {
            ArchiveHabitDialog(habitName = it.name, onConfirm = actions.onConfirmDialog, onDismiss = actions.onDismissDialog)
        }
        DetailDialog.Delete -> header?.let {
            DeleteHabitDialog(habitName = it.name, onConfirm = actions.onConfirmDialog, onDismiss = actions.onDismissDialog)
        }
        is DetailDialog.DeleteSlip -> DeleteSlipDialog(dialog.slip, state.today, actions)
        null -> Unit
    }
}

@Composable
private fun Header(state: HabitDetailUiState) {
    val header = state.header ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        HabitAvatar(name = header.name, emoji = header.emoji, colorKey = header.colorKey)
        Text(
            text = state.build?.let { goalText(it.goal) } ?: stringResource(R.string.quit_habit_label),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun goalText(goal: Goal): String = when (goal.period) {
    GoalPeriod.DAY -> stringResource(R.string.goal_every_day)
    GoalPeriod.WEEK -> pluralStringResource(R.plurals.goal_times_week, goal.times, goal.times)
    GoalPeriod.MONTH -> pluralStringResource(R.plurals.goal_times_month, goal.times, goal.times)
}

@Composable
private fun countText(count: Int, unit: GoalPeriod): String = when (unit) {
    GoalPeriod.DAY -> pluralStringResource(R.plurals.count_days, count, count)
    GoalPeriod.WEEK -> pluralStringResource(R.plurals.count_weeks, count, count)
    GoalPeriod.MONTH -> pluralStringResource(R.plurals.count_months, count, count)
}

@Composable
private fun rateText(rate: Double?): String =
    rate?.let { stringResource(R.string.percent, CompletionRate.percent(it)) } ?: stringResource(R.string.detail_no_rate)

@Composable
private fun BuildStats(build: BuildDetail) {
    val streak = build.streak
    TileGrid(
        listOf(
            stringResource(R.string.detail_current_streak) to
                (if (streak.current > 0) "🔥 " else "") + countText(streak.current, streak.unit),
            stringResource(R.string.detail_best_streak) to countText(streak.best, streak.unit),
            stringResource(R.string.detail_last_30_days) to rateText(build.rates.last30Days),
            stringResource(R.string.detail_all_time) to rateText(build.rates.allTime),
        ),
    )
}

@Composable
private fun QuitStats(quit: QuitDetail, today: LocalDate) {
    val days = quit.clean.days.toInt()
    TileGrid(
        listOf(
            stringResource(R.string.detail_clean_now) to
                if (days >= 1) countText(days, GoalPeriod.DAY) else stringResource(R.string.clean_since_today_short),
            stringResource(R.string.detail_best_clean) to countText(quit.bestDays.toInt(), GoalPeriod.DAY),
            stringResource(R.string.detail_slips) to quit.slips.size.toString(),
            stringResource(R.string.detail_started) to formatMonthDay(quit.cleanSince.toLocalDate(), today),
        ),
    )
}

/** Four numbers in a 2 × 2 grid, each with a small label above it. */
@Composable
private fun TileGrid(tiles: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, value) -> StatTile(label, value, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(12.dp)) { content() }
    }
}

// ---- Calendar ----------------------------------------------------------------------------------

@Composable
private fun CalendarCard(state: HabitDetailUiState, calendar: HabitCalendar, colorKey: String, actions: HabitDetailActions) {
    val months = state.months
    val pagerState = rememberPagerState(initialPage = months.lastIndex) { months.size }
    val scope = rememberCoroutineScope()
    val shown = months.getOrElse(pagerState.currentPage) { months.last() }

    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                enabled = pagerState.currentPage > 0,
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.previous_month))
            }
            Text(
                text = formatMonthTitle(shown),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            IconButton(
                onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                enabled = pagerState.currentPage < months.lastIndex,
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.next_month))
            }
        }

        HorizontalPager(state = pagerState, key = { months[it].toString() }) { page ->
            val month = remember(calendar, months[page]) { calendar.month(months[page]) }
            MonthCalendar(
                month = month,
                firstDayOfWeek = state.firstDayOfWeek,
                colorKey = colorKey,
                today = state.today,
                canToggle = state::canToggle,
                onDayClick = actions.onToggleDay,
            )
        }

        val monthGoal = remember(calendar, shown) { calendar.month(shown).monthGoal }
        monthGoal?.let { MonthGoalLine(it, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }

        CalendarLegend(
            items = legendItems(state, calendar, shown),
            colorKey = colorKey,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
        if (state.build != null) {
            Text(
                text = stringResource(R.string.calendar_toggle_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
    }
}

@Composable
private fun legendItems(state: HabitDetailUiState, calendar: HabitCalendar, shown: YearMonth): List<Pair<LegendKey, String>> {
    if (state.quit != null) {
        return listOf(
            LegendKey.CLEAN to stringResource(R.string.calendar_clean),
            LegendKey.SLIP to stringResource(R.string.calendar_slip),
        )
    }
    val month = remember(calendar, shown) { calendar.month(shown) }
    val hasMissed = month.weeks.any { week -> week.days.any { it?.mark == DayMark.MISSED } }
    return buildList {
        add(LegendKey.DONE to stringResource(R.string.state_done))
        if (hasMissed) add(LegendKey.MISSED to stringResource(R.string.calendar_missed))
        if (month.showWeekColumn) add(LegendKey.WEEK_MET to stringResource(R.string.legend_goal_met))
    }
}

/** Monthly goals: "8 of 10 this month · Goal met ✓". */
@Composable
private fun MonthGoalLine(goal: MonthGoalResult, modifier: Modifier = Modifier) {
    val count = stringResource(
        if (goal.isRunning) R.string.month_goal_this else R.string.month_goal_that,
        goal.done,
        goal.target,
    )
    val text = if (goal.isMet) "$count  ·  ${stringResource(R.string.month_goal_met)}" else count
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
}

// ---- Charts ------------------------------------------------------------------------------------

@Composable
private fun CardTitle(title: String, help: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(start = 4.dp)
            .semantics { heading() },
    )
    Text(
        text = help,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
    )
}

/** Build: days done per week for the last 12 weeks, with a dashed line at a weekly goal. */
@Composable
private fun WeeksChartCard(build: BuildDetail, colorKey: String, today: LocalDate) {
    val weeks = build.weeks
    val now = stringResource(R.string.chart_now)
    val bars = weeks.mapIndexed { index, week ->
        ChartBar(
            value = week.done.toLong(),
            valueLabel = week.done.takeIf { it > 0 }?.toString(),
            axisLabel = when {
                week.isCurrent -> now
                showsAxisLabel(index, weeks.lastIndex) -> formatMonthDay(week.weekStart, today)
                else -> null
            },
            isHighlighted = week.isCurrent,
            goal = week.goal,
            isEmpty = week.isBeforeStart,
        )
    }
    val counts = weeks.filterNot { it.isBeforeStart }.joinToString(", ") { it.done.toString() }
    val description = stringResource(R.string.chart_weeks_description, counts, weeks.last().done)
    val currentGoal = weeks.last().goal

    DetailCard {
        CardTitle(stringResource(R.string.chart_weeks_title), stringResource(R.string.chart_weeks_help))
        BarChart(
            bars = bars,
            maxValue = 7,
            color = habitColors(colorKey).main,
            description = description,
            modifier = Modifier.padding(horizontal = 4.dp).testTag(WEEKS_CHART_TAG),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(start = 4.dp, top = 10.dp),
        ) {
            WeeklyChart.averagePerWeek(weeks)?.let { average ->
                Text(
                    text = stringResource(R.string.chart_average, formatOneDecimal(average)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (currentGoal != null) {
                Text(
                    text = "- - " + stringResource(R.string.chart_goal_legend, goalText(build.goal)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Quit: one bar per clean streak, oldest first, the current one in full color. */
@Composable
private fun StreaksChartCard(quit: QuitDetail, colorKey: String, today: LocalDate) {
    val streaks = quit.streakBars.bars
    val now = stringResource(R.string.chart_now)
    val bars = streaks.mapIndexed { index, streak ->
        ChartBar(
            value = streak.days,
            valueLabel = streak.days.toString(),
            axisLabel = when {
                streak.isCurrent -> now
                showsAxisLabel(index, streaks.lastIndex) -> formatMonthDay(streak.start, today)
                else -> null
            },
            isHighlighted = streak.isCurrent,
        )
    }
    val description = stringResource(
        R.string.chart_streaks_description,
        streaks.joinToString(", ") { it.days.toString() },
        countText(streaks.last().days.toInt(), GoalPeriod.DAY),
    )

    DetailCard {
        CardTitle(stringResource(R.string.chart_streaks_title), stringResource(R.string.chart_streaks_help))
        BarChart(
            bars = bars,
            maxValue = streaks.maxOf { it.days },
            color = habitColors(colorKey).main,
            description = description,
            modifier = Modifier.padding(horizontal = 4.dp).testTag(STREAKS_CHART_TAG),
        )
        if (quit.streakBars.olderHidden > 0) {
            Text(
                text = pluralStringResource(R.plurals.chart_streaks_hidden, quit.streakBars.olderHidden, quit.streakBars.olderHidden),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp),
            )
        }
    }
}

/** 4.5 → "4.5", 4.0 → "4" (English formatting, like the rest of the app). */
internal fun formatOneDecimal(value: Double): String {
    val rounded = Math.round(value * 10) / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else String.format(Locale.ENGLISH, "%.1f", rounded)
}

const val WEEKS_CHART_TAG = "weeks-chart"
const val STREAKS_CHART_TAG = "streaks-chart"

// ---- Quit: badges and slips ------------------------------------------------------------------

@Composable
private fun BadgesCard(badges: List<BadgeStatus>, today: LocalDate) {
    DetailCard {
        Text(
            text = stringResource(R.string.detail_badges),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = 4.dp)
                .semantics { heading() },
        )
        Text(
            text = stringResource(R.string.detail_badges_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        badges.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                row.forEach { BadgeCell(it, today, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BadgeCell(badge: BadgeStatus, today: LocalDate, modifier: Modifier = Modifier) {
    val label = milestoneLabel(badge.milestone)
    val date = formatMonthDay(badge.date, today)
    val description = stringResource(
        if (badge.isEarned) R.string.badge_earned_description else R.string.badge_upcoming_description,
        label,
        date,
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp).alpha(if (badge.isEarned) 1f else 0.3f)) {
            Text("🏅", fontSize = 28.sp)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (badge.isEarned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun slipWhen(at: LocalDateTime, today: LocalDate): String {
    val date = formatShortDate(
        date = at.toLocalDate(),
        today = today,
        todayLabel = stringResource(R.string.nav_today),
        yesterdayLabel = stringResource(R.string.day_yesterday),
    )
    val time = formatTime(at.toLocalTime(), DateFormat.is24HourFormat(LocalContext.current))
    return stringResource(R.string.slip_when_format, date, time)
}

@Composable
private fun SlipCard(slip: SlipRow, today: LocalDate, onDelete: () -> Unit) {
    val whenText = slipWhen(slip.at, today)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(whenText, style = MaterialTheme.typography.titleSmall)
                slip.note?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.delete_slip, whenText),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DeleteSlipDialog(slip: SlipRow, today: LocalDate, actions: HabitDetailActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissDialog,
        title = { Text(stringResource(R.string.delete_slip_title)) },
        text = { Text(stringResource(R.string.delete_slip_body, slipWhen(slip.at, today))) },
        confirmButton = {
            TextButton(onClick = actions.onConfirmDialog) {
                Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDialog) { Text(stringResource(R.string.cancel)) }
        },
    )
}
