package com.streakforces.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.ui.components.BackTopBar
import com.streakforces.app.ui.components.DeleteHabitDialog
import com.streakforces.app.ui.components.EmptyState
import com.streakforces.app.ui.components.HabitAvatar
import com.streakforces.app.ui.components.formatShortDate
import java.time.LocalDate

@Composable
fun ArchivedHabitsRoute(viewModel: ArchivedHabitsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ArchivedHabitsScreen(
        state = state,
        actions = ArchivedHabitsActions(
            onBack = onBack,
            onRestore = viewModel::restore,
            onRestoredShown = viewModel::restoredShown,
            onDelete = viewModel::askDelete,
            onDeleteConfirm = viewModel::confirmDelete,
            onDeleteCancel = viewModel::cancelDelete,
        ),
        modifier = modifier,
    )
}

data class ArchivedHabitsActions(
    val onBack: () -> Unit = {},
    val onRestore: (habitId: Long) -> Unit = {},
    val onRestoredShown: () -> Unit = {},
    val onDelete: (habitId: Long) -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteCancel: () -> Unit = {},
)

/** Settings → Archived habits: each one with Restore, and a bin to delete it for good. */
@Composable
fun ArchivedHabitsScreen(state: ArchivedHabitsUiState, actions: ArchivedHabitsActions, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val restoredMessage = state.restoredName?.let { stringResource(R.string.restored_message, it) }
    LaunchedEffect(restoredMessage) {
        if (restoredMessage == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(restoredMessage)
        actions.onRestoredShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { BackTopBar(title = stringResource(R.string.archived_habits), onBack = actions.onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            if (!state.isLoading && state.habits.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        emoji = "📦",
                        title = stringResource(R.string.archived_empty_title),
                        body = stringResource(R.string.archived_empty),
                    )
                }
            }
            items(state.habits, key = { it.id }) { row ->
                ArchivedHabitCard(
                    row = row,
                    today = state.today,
                    onRestore = { actions.onRestore(row.id) },
                    onDelete = { actions.onDelete(row.id) },
                    modifier = Modifier
                        .padding(vertical = 5.dp)
                        .animateItem(),
                )
            }
        }
    }

    state.pendingDelete?.let {
        DeleteHabitDialog(habitName = it.name, onConfirm = actions.onDeleteConfirm, onDismiss = actions.onDeleteCancel)
    }
}

@Composable
private fun ArchivedHabitCard(
    row: ArchivedHabitRow,
    today: LocalDate,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val date = formatShortDate(
        date = row.archivedOn,
        today = today,
        todayLabel = stringResource(R.string.date_today_lower),
        yesterdayLabel = stringResource(R.string.date_yesterday_lower),
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        ) {
            HabitAvatar(name = row.name, emoji = row.emoji, colorKey = row.colorKey)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.archived_on, date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onRestore) { Text(stringResource(R.string.action_restore)) }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.delete_title, row.name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
