package com.streakforces.app.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.domain.calc.CompletionRate
import com.streakforces.app.domain.calc.Heatmap
import com.streakforces.app.ui.components.EmptyState
import com.streakforces.app.ui.components.HabitAvatar
import com.streakforces.app.ui.components.HeatmapGrid
import com.streakforces.app.ui.components.HeatmapLegend
import com.streakforces.app.ui.components.ScreenHeader
import com.streakforces.app.ui.components.cleanText
import com.streakforces.app.ui.components.heatmapDayText
import com.streakforces.app.ui.components.streakText
import com.streakforces.app.ui.theme.habitColors
import java.time.LocalDate

@Composable
fun StatsRoute(viewModel: StatsViewModel, onOpenHabit: (habitId: Long) -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatsScreen(state = state, onOpenHabit = onOpenHabit, modifier = modifier)
}

/** The Stats list (UI tests scroll it). */
const val STATS_LIST_TAG = "stats-list"

/** Test tag of a ranking row: "rank-3" for the habit with id 3. */
fun rankRowTag(habitId: Long) = "rank-$habitId"

/** The Stats tab: this week / this month so far, a 13-week heatmap, the ranking, and clean-day totals. */
@Composable
fun StatsScreen(state: StatsUiState, onOpenHabit: (habitId: Long) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(STATS_LIST_TAG),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { ScreenHeader(title = stringResource(R.string.nav_stats), modifier = Modifier.padding(bottom = 0.dp)) }
        if (state.isLoading) return@LazyColumn
        if (state.isEmpty) {
            item(key = "empty") {
                EmptyState(
                    emoji = "📊",
                    title = stringResource(R.string.stats_empty_title),
                    body = stringResource(R.string.stats_empty),
                )
            }
            return@LazyColumn
        }

        if (state.ranking.isNotEmpty()) {
            item(key = "rates") { RateTiles(state) }
            state.heatmap?.let { heatmap -> item(key = "heatmap") { HeatmapCard(heatmap, state.today) } }
            item(key = "ranking-title") {
                SectionTitle(stringResource(R.string.stats_ranking_title), stringResource(R.string.stats_ranking_help))
            }
            itemsIndexed(state.ranking, key = { _, row -> "rank-${row.id}" }) { index, row ->
                RankCard(position = index + 1, row = row, onClick = { onOpenHabit(row.id) })
            }
        }
        if (state.quitTotals.isNotEmpty()) {
            item(key = "quit-title") { SectionTitle(stringResource(R.string.stats_quit_title), help = null) }
            items(state.quitTotals, key = { "quit-${it.id}" }) { row ->
                QuitTotalCard(row = row, onClick = { onOpenHabit(row.id) })
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, help: String?) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        help?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun rateText(rate: Double?): String =
    rate?.let { stringResource(R.string.percent, CompletionRate.percent(it)) } ?: stringResource(R.string.detail_no_rate)

@Composable
private fun RateTiles(state: StatsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RateTile(stringResource(R.string.stats_this_week), state.weekRate, Modifier.weight(1f))
            RateTile(stringResource(R.string.stats_this_month), state.monthRate, Modifier.weight(1f))
        }
        Text(
            text = stringResource(R.string.stats_rates_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun RateTile(label: String, rate: Double?, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(rateText(rate), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                if (rate != null) {
                    Text(
                        text = stringResource(R.string.stats_so_far),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors) { content() }
    } else {
        Card(modifier = modifier.fillMaxWidth(), colors = colors) { content() }
    }
}

@Composable
private fun HeatmapCard(heatmap: Heatmap, today: LocalDate) {
    var selected by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val selectedDay = selected?.let { date -> heatmap.weeks.flatMap { it.days }.firstOrNull { it?.date == date } }
    StatsCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.stats_heatmap_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .semantics { heading() },
            )
            Text(
                text = stringResource(R.string.stats_heatmap_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
            HeatmapGrid(
                heatmap = heatmap,
                today = today,
                selected = selected,
                onDayClick = { day -> selected = if (selected == day.date) null else day.date },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 8.dp)
                    .height(24.dp),
            ) {
                Text(
                    text = selectedDay?.let { heatmapDayText(it, today) }.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag(HEATMAP_SELECTION_TAG),
                )
                HeatmapLegend()
            }
        }
    }
}

/** The line under the heatmap that describes the tapped day. */
const val HEATMAP_SELECTION_TAG = "heatmap-selection"

@Composable
private fun RankCard(position: Int, row: RankRow, onClick: () -> Unit) {
    val rate = rateText(row.rate)
    val streak = streakText(row.streak.current, row.streak.unit)
    val description = stringResource(R.string.stats_rank_description, position, row.name, rate, streak)
    StatsCard(onClick = onClick, modifier = Modifier.testTag(rankRowTag(row.id))) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            Text(
                text = position.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(20.dp),
            )
            HabitAvatar(name = row.name, emoji = row.emoji, colorKey = row.colorKey)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(rate, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                val colors = habitColors(row.colorKey)
                LinearProgressIndicator(
                    progress = { row.rate?.toFloat() ?: 0f },
                    color = colors.main,
                    trackColor = colors.container,
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(streak, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuitTotalCard(row: QuitTotalRow, onClick: () -> Unit) {
    val total = row.totalCleanDays.toInt()
    StatsCard(onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) {},
        ) {
            HabitAvatar(name = row.name, emoji = row.emoji, colorKey = row.colorKey)
            Column(modifier = Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = pluralStringResource(R.plurals.stats_total_clean, total, total),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.stats_quit_now, cleanText(row.current)) + "  ·  " +
                        pluralStringResource(R.plurals.stats_slip_count, row.slips, row.slips),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
