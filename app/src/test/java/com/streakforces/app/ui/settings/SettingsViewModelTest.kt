package com.streakforces.app.ui.settings

import com.streakforces.app.data.backup.BackupCodec
import com.streakforces.app.data.backup.BackupManager
import com.streakforces.app.data.backup.BackupSamples
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.testutil.FakeBackupFiles
import com.streakforces.app.testutil.FakeBackupStore
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeSettingsRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    // 23:50 on Sunday Nov 29, 2026 in Cairo (21:50 UTC).
    private val time = FakeTimeSource("2026-11-29T23:50", "Africa/Cairo")
    private val repository = FakeHabitRepository(time)
    private val settings = FakeSettingsRepository()
    private val store = FakeBackupStore(repository)
    private val files = FakeBackupFiles()
    private var region = DayOfWeek.SUNDAY

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.createViewModel(fillSampleData: (suspend () -> Int)? = null): SettingsViewModel {
        val viewModel = SettingsViewModel(
            habitRepository = repository,
            settingsRepository = settings,
            backupManager = BackupManager(store, settings, time, appVersion = "0.1.0"),
            backupFiles = files,
            timeSource = time,
            appVersion = "0.1.0",
            regionalFirstDay = { region },
            fillSampleData = fillSampleData,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val SettingsViewModel.state get() = uiState.value
    private val SettingsViewModel.backupState get() = backup.value

    // ---- Theme and first day of the week ----

    @Test
    fun `starts with the phone's theme and the region's first day`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.state.isLoading)
        assertEquals(ThemeMode.SYSTEM, viewModel.state.theme)
        assertEquals(DayOfWeek.SUNDAY, viewModel.state.firstDayOfWeek)
        assertTrue(viewModel.state.firstDayFromRegion)
        assertEquals("0.1.0", viewModel.state.appVersion)
    }

    @Test
    fun `picking a theme saves it and shows it`() = runTest {
        val viewModel = createViewModel()
        viewModel.setTheme(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, settings.current.value.theme)
        assertEquals(ThemeMode.DARK, viewModel.state.theme)
        viewModel.setTheme(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, viewModel.state.theme)
        viewModel.setTheme(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, viewModel.state.theme)
    }

    @Test
    fun `picking a first day replaces the region's day`() = runTest {
        val viewModel = createViewModel()
        viewModel.setFirstDayOfWeek(DayOfWeek.SATURDAY)
        assertEquals(DayOfWeek.SATURDAY, settings.current.value.firstDayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, viewModel.state.firstDayOfWeek)
        assertFalse(viewModel.state.firstDayFromRegion)
    }

    @Test
    fun `picking the same day as the region still counts as a choice`() = runTest {
        val viewModel = createViewModel()
        viewModel.setFirstDayOfWeek(DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, viewModel.state.firstDayOfWeek)
        assertFalse(viewModel.state.firstDayFromRegion)
    }

    @Test
    fun `a region starting on Friday shows Monday`() = runTest {
        region = DayOfWeek.FRIDAY
        val viewModel = createViewModel()
        assertEquals(DayOfWeek.MONDAY, viewModel.state.firstDayOfWeek)
        assertTrue(viewModel.state.firstDayFromRegion)
    }

    @Test
    fun `shows how many habits are archived`() = runTest {
        val viewModel = createViewModel()
        assertEquals(0, viewModel.state.archivedCount)

        val read = repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.WEEK, 3)
        repository.archiveHabit(read)
        assertEquals(1, viewModel.state.archivedCount)

        repository.restoreHabit(read)
        assertEquals(0, viewModel.state.archivedCount)
    }

    // ---- Export ----

    @Test
    fun `the suggested file name uses today's date in the phone's time zone`() = runTest {
        // 21:50 UTC is still Nov 29, but 00:10 Cairo time after 20 minutes is Nov 30.
        val viewModel = createViewModel()
        assertEquals("streakforces-backup-2026-11-29.json", viewModel.exportFileName())
        time.advance(java.time.Duration.ofMinutes(20))
        assertEquals("streakforces-backup-2026-11-30.json", viewModel.exportFileName())
    }

    @Test
    fun `cancelling the save picker does nothing`() = runTest {
        val viewModel = createViewModel()
        viewModel.exportTo(null)
        assertTrue(files.files.isEmpty())
        assertNull(viewModel.backupState.message)
    }

    @Test
    fun `export writes the whole backup to the picked file`() = runTest {
        repository.items.value = BackupSamples.data.habits
        settings.current.value = AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY)
        val viewModel = createViewModel()

        viewModel.exportTo("content://files/backup.json")

        assertEquals(BackupMessage.Exported, viewModel.backupState.message)
        assertFalse(viewModel.backupState.isWorking)
        val written = BackupCodec.decode(files.files.getValue("content://files/backup.json"))
        val data = (written as com.streakforces.app.data.backup.BackupReadResult.Ok).data
        assertEquals(BackupSamples.data.habits.sortedBy { it.habit.sortOrder }, data.habits)
        assertEquals(AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY), data.settings)
        assertEquals(time.now(), data.exportedAt)

        viewModel.backupMessageShown(BackupMessage.Exported)
        assertNull(viewModel.backupState.message)
    }

    @Test
    fun `marking an old message as seen keeps a newer one`() = runTest {
        val viewModel = createViewModel()
        files.failWrites = true
        viewModel.exportTo("content://b")
        files.failWrites = false
        viewModel.exportTo("content://b")
        viewModel.backupMessageShown(BackupMessage.ExportFailed)
        assertEquals(BackupMessage.Exported, viewModel.backupState.message)
    }

    @Test
    fun `a failed save says so and changes nothing`() = runTest {
        repository.items.value = BackupSamples.data.habits
        files.failWrites = true
        val viewModel = createViewModel()
        viewModel.exportTo("content://files/backup.json")
        assertEquals(BackupMessage.ExportFailed, viewModel.backupState.message)
        assertFalse(viewModel.backupState.isWorking)
        assertEquals(BackupSamples.data.habits, repository.items.value)
    }

    // ---- Import ----

    private fun givenOwnData() {
        repository.items.value = listOf(BackupSamples.read)
        settings.current.value = AppSettings(theme = ThemeMode.LIGHT)
    }

    @Test
    fun `picking a backup asks first and changes nothing yet`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        val viewModel = createViewModel()

        viewModel.importFrom("content://b")

        // Exported at 21:45 UTC on Nov 29 = 23:45 in Cairo, still Nov 29.
        assertEquals(ImportPreview(exportedOn = LocalDate.of(2026, 11, 29), habitCount = 3), viewModel.backupState.pendingImport)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
        assertEquals(ThemeMode.LIGHT, settings.current.value.theme)
    }

    @Test
    fun `the backup's date is shown on this phone's calendar`() = runTest {
        // 21:45 UTC on Nov 29 is already Nov 30 in Tokyo.
        time.zoneId = java.time.ZoneId.of("Asia/Tokyo")
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        val viewModel = createViewModel()
        viewModel.importFrom("content://b")
        assertEquals(LocalDate.of(2026, 11, 30), viewModel.backupState.pendingImport?.exportedOn)
    }

    @Test
    fun `Replace swaps in the backup's habits and settings`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        val viewModel = createViewModel()

        viewModel.importFrom("content://b")
        viewModel.confirmImport()

        assertNull(viewModel.backupState.pendingImport)
        assertEquals(BackupMessage.Imported(3), viewModel.backupState.message)
        assertEquals(BackupSamples.data.habits, repository.items.value)
        assertEquals(BackupSamples.data.settings, settings.current.value)
        // Archived count and first day follow at once.
        assertEquals(1, viewModel.state.archivedCount)
        assertEquals(DayOfWeek.SATURDAY, viewModel.state.firstDayOfWeek)
        assertEquals(ThemeMode.DARK, viewModel.state.theme)
    }

    @Test
    fun `Cancel keeps everything as it was`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        val viewModel = createViewModel()

        viewModel.importFrom("content://b")
        viewModel.cancelImport()
        viewModel.confirmImport() // a late tap after Cancel does nothing

        assertNull(viewModel.backupState.pendingImport)
        assertNull(viewModel.backupState.message)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
        assertEquals(ThemeMode.LIGHT, settings.current.value.theme)
    }

    @Test
    fun `a second Replace tap imports only once`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        val viewModel = createViewModel()
        viewModel.importFrom("content://b")
        viewModel.confirmImport()
        repository.addBuildHabit("Added after import")
        viewModel.confirmImport()
        assertEquals(4, repository.items.value.size)
    }

    @Test
    fun `a broken file is rejected without changing anything`() = runTest {
        givenOwnData()
        files.files["content://b"] = "{\"app\":\"Streakforces\",\"formatVersion\":1,\"habits\":[{\"id\":"
        val viewModel = createViewModel()

        viewModel.importFrom("content://b")

        assertEquals(BackupMessage.Broken, viewModel.backupState.message)
        assertNull(viewModel.backupState.pendingImport)
        assertFalse(viewModel.backupState.isWorking)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
        assertEquals(ThemeMode.LIGHT, settings.current.value.theme)
    }

    @Test
    fun `a file from a newer version is rejected without changing anything`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data).replace("\"formatVersion\": 1", "\"formatVersion\": 2")
        val viewModel = createViewModel()

        viewModel.importFrom("content://b")

        assertEquals(BackupMessage.Newer, viewModel.backupState.message)
        assertNull(viewModel.backupState.pendingImport)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
    }

    @Test
    fun `a file that can't be opened is reported`() = runTest {
        givenOwnData()
        files.failReads = true
        val viewModel = createViewModel()
        viewModel.importFrom("content://b")
        assertEquals(BackupMessage.ReadFailed, viewModel.backupState.message)
        assertNull(viewModel.backupState.pendingImport)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
    }

    @Test
    fun `cancelling the open picker does nothing`() = runTest {
        val viewModel = createViewModel()
        viewModel.importFrom(null)
        assertNull(viewModel.backupState.message)
        assertNull(viewModel.backupState.pendingImport)
    }

    @Test
    fun `a failed replace is reported and keeps the old data`() = runTest {
        givenOwnData()
        files.files["content://b"] = BackupCodec.encode(BackupSamples.data)
        store.failNextReplace = true
        val viewModel = createViewModel()
        viewModel.importFrom("content://b")
        viewModel.confirmImport()
        assertEquals(BackupMessage.ImportFailed, viewModel.backupState.message)
        assertEquals(listOf(BackupSamples.read), repository.items.value)
        assertEquals(ThemeMode.LIGHT, settings.current.value.theme)
    }

    @Test
    fun `export then import on an emptied phone brings everything back`() = runTest {
        repository.items.value = BackupSamples.data.habits
        settings.current.value = BackupSamples.data.settings
        val viewModel = createViewModel()
        viewModel.exportTo("content://b")

        repository.deleteHabit(BackupSamples.read.habit.id)
        repository.deleteHabit(BackupSamples.smoking.habit.id)
        settings.current.value = AppSettings()
        viewModel.backupMessageShown(BackupMessage.Exported)

        viewModel.importFrom("content://b")
        viewModel.confirmImport()
        assertEquals(BackupSamples.data.habits.sortedBy { it.habit.sortOrder }, repository.items.value)
        assertEquals(BackupSamples.data.settings, settings.current.value)
    }

    // ---- Debug: sample data ----

    @Test
    fun `sample data is hidden when the build has no debug tools`() = runTest {
        val viewModel = createViewModel(fillSampleData = null)
        assertEquals(false, viewModel.sampleData.value.isAvailable)
        viewModel.askFillSampleData()
        assertEquals(false, viewModel.sampleData.value.isConfirming)
    }

    @Test
    fun `sample data asks first, then fills once and reports how many were added`() = runTest {
        var calls = 0
        val viewModel = createViewModel(fillSampleData = { calls++; 7 })
        assertTrue(viewModel.sampleData.value.isAvailable)

        viewModel.askFillSampleData()
        assertTrue(viewModel.sampleData.value.isConfirming)
        viewModel.cancelFillSampleData()
        assertEquals(0, calls)

        viewModel.askFillSampleData()
        viewModel.confirmFillSampleData()
        assertEquals(1, calls)
        assertEquals(7, viewModel.sampleData.value.added)
        viewModel.sampleDataShown()
        assertNull(viewModel.sampleData.value.added)
    }
}
