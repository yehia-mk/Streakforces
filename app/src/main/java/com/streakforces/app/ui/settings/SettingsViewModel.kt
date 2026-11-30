package com.streakforces.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.streakforces.app.data.backup.BackupData
import com.streakforces.app.data.backup.BackupFiles
import com.streakforces.app.data.backup.BackupManager
import com.streakforces.app.data.backup.BackupReadResult
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.data.settings.SettingsRepository
import com.streakforces.app.debug.DebugTools
import com.streakforces.app.di.AppContainer
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.domain.time.regionalFirstDayOfWeek
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

/** Theme, first day of the week, Archived habits and About. */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** The week's first day in use. */
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    /** True until a day is picked: the week then starts on the phone region's day. */
    val firstDayFromRegion: Boolean = true,
    /** How many habits are archived, or null while loading. */
    val archivedCount: Int? = null,
    val appVersion: String = "",
)

/** Export and import. */
data class BackupUi(
    /** Saving or reading a file, or replacing the data. The buttons wait meanwhile. */
    val isWorking: Boolean = false,
    /** A checked backup file, waiting for the owner to confirm "Replace all data". */
    val pendingImport: ImportPreview? = null,
    /** A one-time message about the last export or import. */
    val message: BackupMessage? = null,
)

/** What the picked backup holds, shown in the "Replace all data?" warning. */
data class ImportPreview(
    /** The day the backup was made, on this phone's calendar. */
    val exportedOn: LocalDate,
    val habitCount: Int,
)

sealed interface BackupMessage {
    data object Exported : BackupMessage
    data object ExportFailed : BackupMessage
    data class Imported(val habitCount: Int) : BackupMessage
    data object ImportFailed : BackupMessage

    /** The file couldn't be opened or read at all. */
    data object ReadFailed : BackupMessage

    /** Not a Streakforces backup, or damaged. */
    data object Broken : BackupMessage

    /** Made by a newer version of the app. */
    data object Newer : BackupMessage
}

/** The debug-only "Fill with sample data" row. */
data class SampleDataUi(
    val isAvailable: Boolean = false,
    val isConfirming: Boolean = false,
    val isFilling: Boolean = false,
    /** How many habits were just added (shown once as a message). */
    val added: Int? = null,
)

/**
 * The Settings tab: theme, first day of the week, backup export/import, Archived habits and
 * About, plus "Fill with sample data" in debug builds.
 */
class SettingsViewModel(
    habitRepository: HabitRepository,
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager,
    private val backupFiles: BackupFiles,
    private val timeSource: TimeSource,
    appVersion: String,
    regionalFirstDay: () -> DayOfWeek = { regionalFirstDayOfWeek() },
    private val fillSampleData: (suspend () -> Int)? = null,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> =
        combine(settingsRepository.settings, habitRepository.observeArchivedHabits()) { settings, archived ->
            SettingsUiState(
                isLoading = false,
                theme = settings.theme,
                firstDayOfWeek = settings.effectiveFirstDayOfWeek(regionalFirstDay()),
                firstDayFromRegion = settings.firstDayOfWeek == null,
                archivedCount = archived.size,
                appVersion = appVersion,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(appVersion = appVersion))

    fun setTheme(theme: ThemeMode) {
        viewModelScope.launch { settingsRepository.setTheme(theme) }
    }

    fun setFirstDayOfWeek(day: DayOfWeek) {
        viewModelScope.launch { settingsRepository.setFirstDayOfWeek(day) }
    }

    // ---- Export / import ----

    private val _backup = MutableStateFlow(BackupUi())
    val backup: StateFlow<BackupUi> = _backup.asStateFlow()

    /** The checked backup behind [BackupUi.pendingImport]. */
    private var pendingData: BackupData? = null

    /** The name suggested in the "Save as" picker, e.g. `streakforces-backup-2026-11-29.json`. */
    fun exportFileName(): String = BackupManager.fileName(timeSource.today())

    /** Writes the backup into the file the owner picked ([uri] is null if they cancelled). */
    fun exportTo(uri: String?) {
        if (uri == null || _backup.value.isWorking) return
        _backup.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val ok = attempt { backupFiles.write(uri, backupManager.exportText()) }
            _backup.update { it.copy(isWorking = false, message = if (ok) BackupMessage.Exported else BackupMessage.ExportFailed) }
        }
    }

    /** Reads and checks the picked file ([uri] is null if cancelled). Nothing changes yet. */
    fun importFrom(uri: String?) {
        if (uri == null || _backup.value.isWorking) return
        _backup.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            var text: String? = null
            attempt { text = backupFiles.read(uri) }
            val result = text?.let(backupManager::read)
            pendingData = (result as? BackupReadResult.Ok)?.data
            _backup.update { state ->
                when (result) {
                    null -> state.copy(isWorking = false, message = BackupMessage.ReadFailed)
                    BackupReadResult.Broken -> state.copy(isWorking = false, message = BackupMessage.Broken)
                    BackupReadResult.Newer -> state.copy(isWorking = false, message = BackupMessage.Newer)
                    is BackupReadResult.Ok -> state.copy(
                        isWorking = false,
                        pendingImport = ImportPreview(
                            exportedOn = result.data.exportedAt.atZone(timeSource.zone()).toLocalDate(),
                            habitCount = result.data.habits.size,
                        ),
                    )
                }
            }
        }
    }

    /** "Replace": replaces all data with the checked backup. */
    fun confirmImport() {
        val data = pendingData ?: return
        if (_backup.value.isWorking) return
        pendingData = null
        _backup.update { it.copy(isWorking = true, pendingImport = null) }
        viewModelScope.launch {
            val ok = attempt { backupManager.import(data) }
            _backup.update {
                it.copy(
                    isWorking = false,
                    message = if (ok) BackupMessage.Imported(data.habits.size) else BackupMessage.ImportFailed,
                )
            }
        }
    }

    fun cancelImport() {
        pendingData = null
        _backup.update { it.copy(pendingImport = null) }
    }

    /** [message] has been shown. A newer message that arrived meanwhile is kept. */
    fun backupMessageShown(message: BackupMessage) =
        _backup.update { if (it.message == message) it.copy(message = null) else it }

    /** Runs [block]; false if it failed (a file or database problem). Cancellation is passed on. */
    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Files from the picker can fail in many ways (IOException, SecurityException, a provider
        // that went away); none of them may crash the app, and none changes any data.
        false
    }

    // ---- Debug: sample data ----

    private val _sampleData = MutableStateFlow(SampleDataUi(isAvailable = fillSampleData != null))
    val sampleData: StateFlow<SampleDataUi> = _sampleData.asStateFlow()

    fun askFillSampleData() = _sampleData.update { if (it.isAvailable && !it.isFilling) it.copy(isConfirming = true) else it }

    fun cancelFillSampleData() = _sampleData.update { it.copy(isConfirming = false) }

    fun confirmFillSampleData() {
        val fill = fillSampleData ?: return
        if (_sampleData.value.isFilling) return
        _sampleData.update { it.copy(isConfirming = false, isFilling = true) }
        viewModelScope.launch {
            val added = fill()
            _sampleData.update { it.copy(isFilling = false, added = added) }
        }
    }

    fun sampleDataShown() = _sampleData.update { it.copy(added = null) }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    habitRepository = container.habitRepository,
                    settingsRepository = container.settingsRepository,
                    backupManager = container.backupManager,
                    backupFiles = container.backupFiles,
                    timeSource = container.timeSource,
                    appVersion = container.appVersion,
                    fillSampleData = DebugTools.sampleDataFiller(container),
                )
            }
        }
    }
}
