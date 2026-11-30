package com.streakforces.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.domain.calc.DaySummary
import com.streakforces.app.ui.components.BuildHabitCard
import com.streakforces.app.ui.components.DeleteHabitDialog
import com.streakforces.app.ui.components.EmptyState
import com.streakforces.app.ui.components.HabitMenuActions
import com.streakforces.app.ui.components.QuitHabitCard
import com.streakforces.app.ui.components.ScreenHeader
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun TodayRoute(
    viewModel: TodayViewModel,
    onAddHabit: () -> Unit,
    onEditHabit: (habitId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenHabit: (habitId: Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TodayScreen(
        state = state,
        actions = TodayActions(
            onAddHabit = onAddHabit,
            onToggle = viewModel::setDone,
            onPreviousDay = viewModel::previousDay,
            onNextDay = viewModel::nextDay,
            onBackToToday = viewModel::goToToday,
            onSlip = viewModel::openSlip,
            onSlipDate = viewModel::setSlipDate,
            onSlipTime = viewModel::setSlipTime,
            onSlipNote = viewModel::setSlipNote,
            onSlipSave = viewModel::saveSlip,
            onSlipCancel = viewModel::cancelSlip,
            onUndoSlip = viewModel::undoSlip,
            onFreshStartShown = viewModel::freshStartShown,
            onEdit = onEditHabit,
            onOpen = onOpenHabit,
            onArchive = viewModel::archive,
            onUndoArchive = viewModel::undoArchive,
            onArchivedShown = viewModel::archivedShown,
            onDelete = viewModel::askDelete,
            onDeleteConfirm = viewModel::confirmDelete,
            onDeleteCancel = viewModel::cancelDelete,
        ),
        modifier = modifier,
    )
}

data class TodayActions(
    val onAddHabit: () -> Unit = {},
    val onToggle: (habitId: Long, done: Boolean) -> Unit = { _, _ -> },
    val onPreviousDay: () -> Unit = {},
    val onNextDay: () -> Unit = {},
    val onBackToToday: () -> Unit = {},
    val onSlip: (habitId: Long) -> Unit = {},
    val onSlipDate: (LocalDate) -> Unit = {},
    val onSlipTime: (LocalTime) -> Unit = {},
    val onSlipNote: (String) -> Unit = {},
    val onSlipSave: () -> Unit = {},
    val onSlipCancel: () -> Unit = {},
    val onUndoSlip: (slipId: Long) -> Unit = {},
    val onFreshStartShown: () -> Unit = {},
    val onEdit: (habitId: Long) -> Unit = {},
    val onOpen: (habitId: Long) -> Unit = {},
    val onArchive: (habitId: Long) -> Unit = {},
    val onUndoArchive: (habitId: Long) -> Unit = {},
    val onArchivedShown: () -> Unit = {},
    val onDelete: (habitId: Long) -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteCancel: () -> Unit = {},
) {
    fun menuFor(habitId: Long) = HabitMenuActions(
        onEdit = { onEdit(habitId) },
        onArchive = { onArchive(habitId) },
        onDelete = { onDelete(habitId) },
    )
}

@Composable
fun TodayScreen(state: TodayUiState, actions: TodayActions, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    FreshStartMessage(state.freshStart, snackbarHostState, actions)
    ArchivedMessage(state.archived, snackbarHostState, actions)

    // The outer app Scaffold already handles the system bars, so this one adds no insets.
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = actions.onAddHabit) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_habit))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // Bottom padding keeps the last card clear of the + button.
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
        ) {
            item(key = "header") { DayHeader(state, actions) }

            if (!state.isLoading && state.isEmpty) {
                item(key = "empty") {
                    EmptyState(
                        emoji = "🌱",
                        title = stringResource(R.string.today_empty_title),
                        body = stringResource(R.string.today_empty),
                        actionLabel = stringResource(R.string.today_empty_action),
                        onAction = actions.onAddHabit,
                    )
                }
            }

            if (state.summary.total > 0) {
                item(key = "summary") { SummaryArea(state) }
            }

            // Section titles only help when both kinds are on screen.
            val showSections = state.habits.isNotEmpty() && state.quitHabits.isNotEmpty()
            if (showSections) {
                item(key = "build-title") { SectionTitle(stringResource(R.string.section_build)) }
            }
            items(state.habits, key = { "build-${it.id}" }) { row ->
                BuildHabitCard(
                    row = row,
                    onToggle = { done -> actions.onToggle(row.id, done) },
                    menu = actions.menuFor(row.id),
                    onOpen = { actions.onOpen(row.id) },
                    modifier = Modifier
                        .padding(vertical = 5.dp)
                        .animateItem(),
                )
            }

            if (showSections) {
                item(key = "quit-title") { SectionTitle(stringResource(R.string.section_quit)) }
            }
            items(state.quitHabits, key = { "quit-${it.id}" }) { row ->
                QuitHabitCard(
                    row = row,
                    onSlip = { actions.onSlip(row.id) },
                    menu = actions.menuFor(row.id),
                    onOpen = { actions.onOpen(row.id) },
                    modifier = Modifier
                        .padding(vertical = 5.dp)
                        .animateItem(),
                )
            }
        }
    }

    state.slipDraft?.let { SlipDialog(draft = it, today = state.today, actions = actions) }
    state.pendingDelete?.let {
        DeleteHabitDialog(habitName = it.habitName, onConfirm = actions.onDeleteConfirm, onDismiss = actions.onDeleteCancel)
    }
}

/** "Read archived. Restore it any time in Settings." with Undo. */
@Composable
private fun ArchivedMessage(archived: ArchivedNotice?, host: SnackbarHostState, actions: TodayActions) {
    val message = archived?.let { stringResource(R.string.archived_message, it.habitName) }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(archived) {
        if (archived == null || message == null) return@LaunchedEffect
        val result = host.showSnackbar(message = message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndoArchive(archived.habitId) else actions.onArchivedShown()
    }
}

/** The kind "Fresh start" message after a slip, with Undo for a few seconds (SPEC.md rule 4). */
@Composable
private fun FreshStartMessage(freshStart: FreshStart?, host: SnackbarHostState, actions: TodayActions) {
    val message = stringResource(R.string.fresh_start)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(freshStart?.slipId) {
        if (freshStart == null) return@LaunchedEffect
        val result = host.showSnackbar(message = message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) actions.onUndoSlip(freshStart.slipId) else actions.onFreshStartShown()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun DayHeader(state: TodayUiState, actions: TodayActions) {
    ScreenHeader(
        label = dayLabel(state.daysBack),
        title = formatDayHeader(state.selectedDate),
    ) {
        IconButton(onClick = actions.onPreviousDay, enabled = state.canGoBack) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.previous_day),
            )
        }
        IconButton(onClick = actions.onNextDay, enabled = state.canGoForward) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.next_day),
            )
        }
    }
    if (!state.isToday) {
        TextButton(onClick = actions.onBackToToday, modifier = Modifier.padding(bottom = 4.dp)) {
            Text(stringResource(R.string.back_to_today))
        }
    }
}

@Composable
private fun dayLabel(daysBack: Int): String = when (daysBack) {
    0 -> stringResource(R.string.nav_today)
    1 -> stringResource(R.string.day_yesterday)
    else -> pluralStringResource(R.plurals.day_days_ago, daysBack, daysBack)
}

/**
 * "X of Y done" with a progress bar. When every daily habit is done today, the same spot turns
 * into the celebration, so the habit cards below never jump while you're tapping them.
 */
@Composable
private fun SummaryArea(state: TodayUiState) {
    CelebrationHaptic(state.showCelebration, state.selectedDate)
    AnimatedContent(
        targetState = state.showCelebration,
        transitionSpec = {
            if (targetState) {
                (fadeIn() + scaleIn(initialScale = 0.85f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)))
                    .togetherWith(fadeOut())
            } else {
                fadeIn().togetherWith(fadeOut())
            }
        },
        contentAlignment = Alignment.TopStart,
        label = "summary",
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SUMMARY_HEIGHT)
            .padding(bottom = 8.dp),
    ) { celebrate ->
        if (celebrate) CelebrationBanner(state.summary) else SummaryBar(state.summary)
    }
}

private val SUMMARY_HEIGHT = 72.dp

/**
 * A short "confirm" buzz when the last daily habit is ticked and the celebration appears.
 * Opening Today, or arrowing back to it, when everything is already done stays quiet.
 */
@Composable
private fun CelebrationHaptic(celebrating: Boolean, date: LocalDate) {
    val haptics = LocalHapticFeedback.current
    var last by remember { mutableStateOf(date to celebrating) }
    LaunchedEffect(celebrating, date) {
        val (lastDate, wasCelebrating) = last
        if (celebrating && !wasCelebrating && lastDate == date) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        last = date to celebrating
    }
}

@Composable
private fun SummaryBar(summary: DaySummary) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.summary_done, summary.done, summary.total),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        LinearProgressIndicator(
            progress = { summary.done.toFloat() / summary.total },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun CelebrationBanner(summary: DaySummary) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SUMMARY_HEIGHT - 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text("🎉", fontSize = 28.sp, modifier = Modifier.padding(end = 14.dp))
            Column {
                Text(stringResource(R.string.celebration_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.celebration_body, summary.done, summary.total), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
