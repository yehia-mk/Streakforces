package com.streakforces.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.data.backup.BackupManager
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.components.ScreenHeader
import com.streakforces.app.ui.components.formatLongDate
import com.streakforces.app.ui.components.formatWeekdayFull
import java.time.DayOfWeek

/** File types offered when picking a backup to import (some file apps label .json files as binary). */
private val IMPORT_MIME_TYPES = arrayOf(BackupManager.MIME_TYPE, "application/octet-stream", "text/plain")

@Composable
fun SettingsRoute(viewModel: SettingsViewModel, onOpenArchived: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val backup by viewModel.backup.collectAsStateWithLifecycle()
    val sampleData by viewModel.sampleData.collectAsStateWithLifecycle()

    // The system's own "Save as" and "Open" pickers, so no storage permission is needed.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupManager.MIME_TYPE)) {
        viewModel.exportTo(it?.toString())
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        viewModel.importFrom(it?.toString())
    }

    SettingsScreen(
        state = state,
        backup = backup,
        actions = SettingsActions(
            onThemeChange = viewModel::setTheme,
            onFirstDayChange = viewModel::setFirstDayOfWeek,
            onExport = { exportLauncher.launch(viewModel.exportFileName()) },
            onImport = { importLauncher.launch(IMPORT_MIME_TYPES) },
            onConfirmImport = viewModel::confirmImport,
            onCancelImport = viewModel::cancelImport,
            onBackupMessageShown = viewModel::backupMessageShown,
            onOpenArchived = onOpenArchived,
        ),
        sampleData = sampleData,
        sampleDataActions = SampleDataActions(
            onAsk = viewModel::askFillSampleData,
            onConfirm = viewModel::confirmFillSampleData,
            onCancel = viewModel::cancelFillSampleData,
            onShown = viewModel::sampleDataShown,
        ),
        modifier = modifier,
    )
}

data class SettingsActions(
    val onThemeChange: (ThemeMode) -> Unit = {},
    val onFirstDayChange: (DayOfWeek) -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onConfirmImport: () -> Unit = {},
    val onCancelImport: () -> Unit = {},
    val onBackupMessageShown: (BackupMessage) -> Unit = {},
    val onOpenArchived: () -> Unit = {},
)

data class SampleDataActions(
    val onAsk: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onShown: () -> Unit = {},
)

/** Which choice dialog is open. */
private enum class OpenChoice { NONE, THEME, FIRST_DAY }

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
    backup: BackupUi = BackupUi(),
    actions: SettingsActions = SettingsActions(),
    sampleData: SampleDataUi = SampleDataUi(),
    sampleDataActions: SampleDataActions = SampleDataActions(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var openChoice by rememberSaveable { mutableStateOf(OpenChoice.NONE) }

    // Each message counts as seen once it has been on screen, even if the tab is left meanwhile,
    // so it never shows a second time.
    val addedMessage = sampleData.added?.let { pluralStringResource(R.plurals.sample_data_added, it, it) }
    LaunchedEffect(addedMessage) {
        if (addedMessage == null) return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(addedMessage)
        } finally {
            sampleDataActions.onShown()
        }
    }
    val message = backup.message
    val messageText = message?.let { backupMessageText(it) }
    LaunchedEffect(message) {
        if (message == null || messageText == null) return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(messageText, withDismissAction = true, duration = SnackbarDuration.Long)
        } finally {
            actions.onBackupMessageShown(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(title = stringResource(R.string.nav_settings), modifier = Modifier.padding(horizontal = 20.dp))

            SectionTitle(stringResource(R.string.settings_section_look))
            SettingsRow(
                title = stringResource(R.string.settings_theme),
                value = stringResource(state.theme.label()),
                onClick = { openChoice = OpenChoice.THEME },
                enabled = !state.isLoading,
            )
            SettingsRow(
                title = stringResource(R.string.settings_first_day),
                value = if (state.firstDayFromRegion) {
                    stringResource(R.string.settings_first_day_region, dayName(state.firstDayOfWeek))
                } else {
                    dayName(state.firstDayOfWeek)
                },
                onClick = { openChoice = OpenChoice.FIRST_DAY },
                enabled = !state.isLoading,
            )

            SectionDivider()
            SectionTitle(stringResource(R.string.settings_section_data))
            SettingsRow(
                title = stringResource(R.string.backup_export),
                value = stringResource(R.string.backup_export_help),
                onClick = actions.onExport,
                enabled = !backup.isWorking,
            )
            SettingsRow(
                title = stringResource(R.string.backup_import),
                value = stringResource(R.string.backup_import_help),
                onClick = actions.onImport,
                enabled = !backup.isWorking,
            )
            SettingsRow(
                title = stringResource(R.string.archived_habits),
                value = when (val count = state.archivedCount) {
                    null -> ""
                    0 -> stringResource(R.string.archived_none)
                    else -> pluralStringResource(R.plurals.archived_count, count, count)
                },
                onClick = actions.onOpenArchived,
                showArrow = true,
            )

            SectionDivider()
            SectionTitle(stringResource(R.string.settings_section_about))
            ListItem(
                headlineContent = { Text(stringResource(R.string.app_name)) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.about_version, state.appVersion))
                        Text(stringResource(R.string.about_body), modifier = Modifier.padding(top = 4.dp))
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            if (sampleData.isAvailable) {
                SectionDivider()
                ListItem(
                    overlineContent = { Text(stringResource(R.string.debug_tools)) },
                    headlineContent = { Text(stringResource(R.string.sample_data)) },
                    supportingContent = { Text(stringResource(R.string.sample_data_help)) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .clickable(role = Role.Button, enabled = !sampleData.isFilling, onClick = sampleDataActions.onAsk)
                        .padding(horizontal = 4.dp),
                )
            }
        }
    }

    when (openChoice) {
        OpenChoice.NONE -> Unit
        OpenChoice.THEME -> ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries.map { stringResource(it.label()) },
            selected = ThemeMode.entries.indexOf(state.theme),
            onPick = {
                openChoice = OpenChoice.NONE
                actions.onThemeChange(ThemeMode.entries[it])
            },
            onDismiss = { openChoice = OpenChoice.NONE },
        )
        OpenChoice.FIRST_DAY -> ChoiceDialog(
            title = stringResource(R.string.settings_first_day),
            options = AppSettings.FIRST_DAY_CHOICES.map { dayName(it) },
            selected = AppSettings.FIRST_DAY_CHOICES.indexOf(state.firstDayOfWeek),
            help = stringResource(R.string.settings_first_day_help),
            onPick = {
                openChoice = OpenChoice.NONE
                actions.onFirstDayChange(AppSettings.FIRST_DAY_CHOICES[it])
            },
            onDismiss = { openChoice = OpenChoice.NONE },
        )
    }

    backup.pendingImport?.let { preview ->
        AlertDialog(
            onDismissRequest = actions.onCancelImport,
            title = { Text(stringResource(R.string.import_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.import_body,
                        formatLongDate(preview.exportedOn),
                        pluralStringResource(R.plurals.import_habits, preview.habitCount, preview.habitCount),
                    ),
                )
            },
            confirmButton = { TextButton(onClick = actions.onConfirmImport) { Text(stringResource(R.string.import_confirm)) } },
            dismissButton = { TextButton(onClick = actions.onCancelImport) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (sampleData.isConfirming) {
        AlertDialog(
            onDismissRequest = sampleDataActions.onCancel,
            title = { Text(stringResource(R.string.sample_data_title)) },
            text = { Text(stringResource(R.string.sample_data_body)) },
            confirmButton = { TextButton(onClick = sampleDataActions.onConfirm) { Text(stringResource(R.string.sample_data_confirm)) } },
            dismissButton = { TextButton(onClick = sampleDataActions.onCancel) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun backupMessageText(message: BackupMessage): String = when (message) {
    BackupMessage.Exported -> stringResource(R.string.backup_exported)
    BackupMessage.ExportFailed -> stringResource(R.string.backup_export_failed)
    is BackupMessage.Imported -> pluralStringResource(R.plurals.backup_imported, message.habitCount, message.habitCount)
    BackupMessage.ImportFailed -> stringResource(R.string.backup_import_failed)
    BackupMessage.ReadFailed -> stringResource(R.string.backup_read_failed)
    BackupMessage.Broken -> stringResource(R.string.backup_broken)
    BackupMessage.Newer -> stringResource(R.string.backup_newer)
}

private fun ThemeMode.label(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun dayName(day: DayOfWeek): String = formatWeekdayFull(day)

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun SectionDivider() = HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))

@Composable
private fun SettingsRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    showArrow: Boolean = false,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        trailingContent = if (showArrow) {
            { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
    )
}

/** A small dialog with one radio button per option; picking one closes it. */
@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    help: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (help != null) {
                    Text(help, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                }
                Column(modifier = Modifier.selectableGroup()) {
                    options.forEachIndexed { index, label ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = index == selected, role = Role.RadioButton, onClick = { onPick(index) })
                                .padding(vertical = 4.dp),
                        ) {
                            RadioButton(selected = index == selected, onClick = null)
                            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
