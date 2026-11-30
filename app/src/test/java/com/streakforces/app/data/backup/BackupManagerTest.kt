package com.streakforces.app.data.backup

import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.testutil.FakeBackupStore
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeSettingsRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class BackupManagerTest {

    private val time = FakeTimeSource("2026-11-29T23:45:10", "Africa/Cairo")

    private class Phone(time: FakeTimeSource, settings: AppSettings = AppSettings()) {
        val habits = FakeHabitRepository(time)
        val settings = FakeSettingsRepository(settings)
        val manager = BackupManager(FakeBackupStore(habits), this.settings, time, appVersion = "0.1.0")
    }

    @Test
    fun `export from one phone and import on another gives the same habits and settings`() = runTest {
        val old = Phone(time, AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY))
        old.habits.items.value = BackupSamples.data.habits
        val text = old.manager.exportText()

        val new = Phone(time)
        new.habits.addBuildHabit("Something else")
        val result = new.manager.read(text) as BackupReadResult.Ok
        new.manager.import(result.data)

        assertEquals(old.habits.items.value.sortedBy { it.habit.sortOrder }, new.habits.items.value)
        assertEquals(AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY), new.settings.current.value)
        assertEquals("0.1.0", result.data.appVersion)
        assertEquals(time.now(), result.data.exportedAt)
    }

    @Test
    fun `archived habits are part of the backup`() = runTest {
        val phone = Phone(time)
        phone.habits.items.value = BackupSamples.data.habits
        val data = (phone.manager.read(phone.manager.exportText()) as BackupReadResult.Ok).data
        assertEquals(1, data.habits.count { it.habit.archivedAt != null })
        assertEquals(3, data.habits.size)
    }

    @Test
    fun `reading a file never changes anything`() = runTest {
        val phone = Phone(time, AppSettings(theme = ThemeMode.LIGHT))
        phone.habits.items.value = BackupSamples.data.habits
        val before = phone.habits.items.value

        phone.manager.read(BackupCodec.encode(BackupSamples.data.copy(habits = emptyList())))
        phone.manager.read("not a backup")

        assertEquals(before, phone.habits.items.value)
        assertEquals(AppSettings(theme = ThemeMode.LIGHT), phone.settings.current.value)
    }

    @Test
    fun `the suggested file name has today's date on the phone's calendar`() {
        assertEquals("streakforces-backup-2026-11-29.json", BackupManager.fileName(time.today()))
        assertEquals("streakforces-backup-2028-02-29.json", BackupManager.fileName(LocalDate.of(2028, 2, 29)))
    }
}
