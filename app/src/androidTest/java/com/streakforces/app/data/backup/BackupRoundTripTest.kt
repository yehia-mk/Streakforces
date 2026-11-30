package com.streakforces.app.data.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.data.db.AppDatabase
import com.streakforces.app.data.db.CompletionEntity
import com.streakforces.app.data.db.DatabaseSnapshot
import com.streakforces.app.data.repository.RoomHabitRepository
import com.streakforces.app.data.settings.DataStoreSettingsRepository
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Export → import on real Room and DataStore, with throwaway copies (an in-memory database and
 * a settings file in the test's cache folder), never the app's real data.
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {

    private class Clock(var instant: Instant, var zoneId: ZoneId) : TimeSource {
        override fun now(): Instant = instant
        override fun zone(): ZoneId = zoneId
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val time = Clock(Instant.parse("2024-02-26T10:00:00Z"), ZoneId.of("Africa/Cairo"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settingsFiles = mutableListOf<File>()
    private val databases = mutableListOf<AppDatabase>()

    private class Phone(val db: AppDatabase, val settings: DataStoreSettingsRepository, val manager: BackupManager) {
        val habits get() = db.habitDao()
        val dao get() = db.backupDao()
    }

    private fun newPhone(): Phone {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build().also { databases += it }
        val file = File(context.cacheDir, "backup-test-${UUID.randomUUID()}.preferences_pb").also { settingsFiles += it }
        val settings = DataStoreSettingsRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
        return Phone(db, settings, BackupManager(RoomBackupStore(db.backupDao()), settings, time, appVersion = "0.1.0"))
    }

    private lateinit var phone: Phone
    private lateinit var repository: RoomHabitRepository

    @Before
    fun setUp() {
        phone = newPhone()
        repository = RoomHabitRepository(phone.db.habitDao(), phone.db.completionDao(), phone.db.slipDao(), time)
    }

    @After
    fun tearDown() {
        databases.forEach { it.close() }
        scope.cancel()
        settingsFiles.forEach { it.delete() }
    }

    /** Fills the database the way the app does: goal changes, check-ins, slips in two zones, an archived habit. */
    private suspend fun fillLikeTheApp() {
        val read = repository.addBuildHabit("Read 10 pages", "📚", "teal", GoalPeriod.DAY, 1)
        repository.setCompleted(read, LocalDate.of(2024, 2, 28), true)
        repository.setCompleted(read, LocalDate.of(2024, 2, 29), true)
        time.instant = Instant.parse("2024-03-06T10:00:00Z")
        repository.updateBuildHabit(read, "Read 10 pages", "📚", "teal", GoalPeriod.WEEK, 3, DayOfWeek.MONDAY)
        repository.setCompleted(read, LocalDate.of(2024, 3, 6), true)

        val smoking = repository.addQuitHabit("Smoking", "🚬", "red", cleanSince = time.instant.minus(Duration.ofDays(3)))
        time.instant = time.instant.plus(Duration.ofDays(2))
        repository.addSlip(smoking, time.instant.minus(Duration.ofHours(5)), "stress \"work\"\nlate")
        time.zoneId = ZoneId.of("America/Los_Angeles")
        time.instant = time.instant.plus(Duration.ofDays(10))
        repository.addSlip(smoking, time.instant.minus(Duration.ofMinutes(1)), null)

        val swim = repository.addBuildHabit("Swim", null, "blue", GoalPeriod.MONTH, 28)
        repository.setCompleted(swim, LocalDate.of(2024, 3, 17), true)
        repository.archiveHabit(swim)

        phone.settings.setTheme(ThemeMode.DARK)
        phone.settings.setFirstDayOfWeek(DayOfWeek.SATURDAY)
    }

    /** Goal rows get new row IDs when re-inserted; everything else must match exactly. */
    private fun DatabaseSnapshot.comparable() = copy(goals = goals.map { it.copy(id = 0) })

    @Test
    fun exportThenImportGivesBackIdenticalData() = runTest {
        fillLikeTheApp()
        val before = phone.dao.snapshot()
        val text = phone.manager.exportText()

        // Change everything: delete a habit, add one, check off a day, reset the settings.
        repository.deleteHabit(before.habits.first().id)
        val other = repository.addBuildHabit("Something new")
        repository.setCompleted(other, LocalDate.of(2024, 3, 20), true)
        phone.settings.replaceAll(AppSettings())
        assertNotEquals(before.comparable(), phone.dao.snapshot().comparable())

        val result = phone.manager.read(text)
        assertTrue(result is BackupReadResult.Ok)
        phone.manager.import((result as BackupReadResult.Ok).data)

        assertEquals(before.comparable(), phone.dao.snapshot().comparable())
        assertEquals(AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY), phone.settings.settings.first())
        // Sanity: the data really had every kind of row in it.
        assertEquals(3, before.habits.size)
        assertEquals(2, before.goals.count { it.habitId == before.habits.first().id })
        assertEquals(4, before.completions.size)
        assertEquals(2, before.slips.size)
        assertEquals(setOf("Africa/Cairo", "America/Los_Angeles"), before.slips.map { it.zoneId }.toSet())
        assertEquals(1, before.habits.count { it.archivedAt != null })
    }

    @Test
    fun importOnANewPhoneGivesTheSameHabitsAndHistory() = runTest {
        fillLikeTheApp()
        val text = phone.manager.exportText()
        val oldData = RoomBackupStore(phone.dao).readAll()

        val newPhone = newPhone()
        newPhone.manager.import((newPhone.manager.read(text) as BackupReadResult.Ok).data)

        assertEquals(oldData, RoomBackupStore(newPhone.dao).readAll())
        assertEquals(phone.dao.snapshot().comparable(), newPhone.dao.snapshot().comparable())
        assertEquals(phone.settings.settings.first(), newPhone.settings.settings.first())

        // The imported habits work normally afterwards: new IDs don't clash with imported ones.
        val newRepository = RoomHabitRepository(newPhone.db.habitDao(), newPhone.db.completionDao(), newPhone.db.slipDao(), time)
        val added = newRepository.addBuildHabit("Walk")
        assertTrue(added > oldData.maxOf { it.habit.id })
        val smoking = oldData.single { it.habit.name == "Smoking" }.habit.id
        val slip = newRepository.addSlip(smoking, time.instant, null)
        assertTrue(slip > oldData.flatMap { it.slips }.maxOf { it.id })
    }

    @Test
    fun brokenAndNewerFilesChangeNothing() = runTest {
        fillLikeTheApp()
        val before = phone.dao.snapshot()
        val text = phone.manager.exportText()

        assertEquals(BackupReadResult.Broken, phone.manager.read(text.dropLast(40)))
        assertEquals(BackupReadResult.Broken, phone.manager.read(text.replace("\"WEEK\"", "\"FORTNIGHT\"")))
        assertEquals(BackupReadResult.Newer, phone.manager.read(text.replace("\"formatVersion\": 1", "\"formatVersion\": 2")))

        assertEquals(before, phone.dao.snapshot())
        assertEquals(AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY), phone.settings.settings.first())
    }

    @Test
    fun aFailedReplaceLeavesTheOldDataUntouched() = runTest {
        fillLikeTheApp()
        val before = phone.dao.snapshot()
        val habit = before.habits.first().id
        // Two rows for the same day break the database's rules halfway through the replace.
        val bad = before.copy(completions = before.completions + CompletionEntity(habit, LocalDate.of(2024, 2, 28)))
        try {
            phone.dao.replaceAll(bad)
            fail("expected the replace to fail")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            // expected
        }
        assertEquals(before, phone.dao.snapshot())
    }

    @Test
    fun settingsAreStoredAndCanGoBackToFollowingThePhone() = runTest {
        assertEquals(AppSettings(), phone.settings.settings.first())
        phone.settings.setTheme(ThemeMode.LIGHT)
        phone.settings.setFirstDayOfWeek(DayOfWeek.MONDAY)
        assertEquals(AppSettings(ThemeMode.LIGHT, DayOfWeek.MONDAY), phone.settings.settings.first())
        phone.settings.replaceAll(AppSettings(theme = ThemeMode.SYSTEM, firstDayOfWeek = null))
        assertEquals(AppSettings(), phone.settings.settings.first())
    }
}
