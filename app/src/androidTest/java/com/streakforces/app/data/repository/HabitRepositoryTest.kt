package com.streakforces.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.data.db.AppDatabase
import com.streakforces.app.data.db.HabitEntity
import com.streakforces.app.data.db.HabitGoalEntity
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Room-backed repository on a throwaway in-memory database (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class HabitRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomHabitRepository

    // 23:30 UTC on Nov 27 is already Nov 28 in Cairo: the habit's first goal must start on the 28th.
    private val time = object : TimeSource {
        override fun now(): Instant = Instant.parse("2026-11-27T23:30:00Z")
        override fun zone(): ZoneId = ZoneId.of("Africa/Cairo")
    }
    private val today = LocalDate.of(2026, 11, 28)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = RoomHabitRepository(db.habitDao(), db.completionDao(), db.slipDao(), time)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun newHabitComesBackWithItsGoalStartingToday() = runTest {
        val id = repository.addBuildHabit(" Gym ", "💪", "blue", GoalPeriod.WEEK, 3)
        val item = repository.observeActiveHabitsWithHistory().first().single()
        assertEquals(id, item.habit.id)
        assertEquals("Gym", item.habit.name)
        assertEquals("💪", item.habit.emoji)
        assertEquals("blue", item.habit.colorKey)
        assertEquals(listOf(Goal(today, GoalPeriod.WEEK, 3)), item.goals)
        assertEquals(emptySet<LocalDate>(), item.completions)
    }

    @Test
    fun checkInsAreAddedAndRemovedPerHabit() = runTest {
        val read = repository.addBuildHabit("Read")
        val gym = repository.addBuildHabit("Gym", period = GoalPeriod.WEEK, times = 2)

        repository.setCompleted(read, today, completed = true)
        repository.setCompleted(read, today, completed = true) // twice is harmless
        repository.setCompleted(read, today.minusDays(1), completed = true)
        repository.setCompleted(gym, today, completed = true)

        var items = repository.observeActiveHabitsWithHistory().first().associateBy { it.habit.name }
        assertEquals(setOf(today, today.minusDays(1)), items.getValue("Read").completions)
        assertEquals(setOf(today), items.getValue("Gym").completions)

        repository.setCompleted(read, today, completed = false)
        items = repository.observeActiveHabitsWithHistory().first().associateBy { it.habit.name }
        assertEquals(setOf(today.minusDays(1)), items.getValue("Read").completions)
        assertEquals(setOf(today), items.getValue("Gym").completions)
    }

    @Test
    fun habitsKeepTheirCreationOrder() = runTest {
        listOf("Read", "Gym", "Water").forEach { repository.addBuildHabit(it) }
        assertEquals(
            listOf("Read", "Gym", "Water"),
            repository.observeActiveHabitsWithHistory().first().map { it.habit.name },
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun goalOutsideTheAllowedRangeIsRefused() = runTest {
        repository.addBuildHabit("Gym", period = GoalPeriod.WEEK, times = 7)
    }

    // ---- Quit habits and slips --------------------------------------------------------------

    private val now: Instant = time.now()
    private val threeDaysAgo: Instant = now.minus(Duration.ofDays(3))

    @Test
    fun quitHabitKeepsCleanSinceAndTheZoneItWasSetIn() = runTest {
        val id = repository.addQuitHabit("Smoking", "🚬", "red", cleanSince = threeDaysAgo)
        val item = repository.observeActiveHabitsWithHistory().first().single()
        assertEquals(id, item.habit.id)
        assertEquals(HabitType.QUIT, item.habit.type)
        assertEquals(threeDaysAgo, item.habit.cleanSince)
        assertEquals("Africa/Cairo", item.habit.cleanSinceZone)
        assertEquals(emptyList<Goal>(), item.goals)
        assertEquals(emptyList<Slip>(), item.slips)
    }

    @Test(expected = IllegalArgumentException::class)
    fun cleanSinceInTheFutureIsRefused() = runTest {
        repository.addQuitHabit("Smoking", cleanSince = now.plusSeconds(60))
    }

    @Test
    fun slipsAreSavedWithZoneAndTrimmedNoteAndCanBeUndone() = runTest {
        val id = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)
        val slipId = repository.addSlip(id, now.minus(Duration.ofHours(2)), "  stress  ")
        repository.addSlip(id, now.minus(Duration.ofDays(1)), "   ")

        val slips = repository.observeActiveHabitsWithHistory().first().single().slips
        assertEquals(2, slips.size)
        val saved = slips.single { it.id == slipId }
        assertEquals(now.minus(Duration.ofHours(2)), saved.occurredAt)
        assertEquals(ZoneId.of("Africa/Cairo"), saved.zone)
        assertEquals("stress", saved.note)
        assertEquals(null, slips.single { it.id != slipId }.note)

        repository.deleteSlip(slipId)
        assertEquals(1, repository.observeActiveHabitsWithHistory().first().single().slips.size)
    }

    @Test
    fun slipsBeforeTheStartOrInTheFutureAreRefused() = runTest {
        val id = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)
        val refused = listOf(threeDaysAgo.minusSeconds(60), now.plusSeconds(60)).count { at ->
            runCatching { repository.addSlip(id, at, null) }.isFailure
        }
        assertEquals(2, refused)
        assertEquals(emptyList<Slip>(), repository.observeActiveHabitsWithHistory().first().single().slips)
        // Exactly at the start and exactly now are both fine.
        repository.addSlip(id, threeDaysAgo, null)
        repository.addSlip(id, now, null)
        assertEquals(2, repository.observeActiveHabitsWithHistory().first().single().slips.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildHabitsCannotHaveSlips() = runTest {
        val id = repository.addBuildHabit("Read")
        repository.addSlip(id, now, null)
    }

    // ---- Edit, archive, delete (M4) ---------------------------------------------------------

    /** "Gym", 3 a week since Mon Nov 2, stored directly so its history starts weeks ago. */
    private suspend fun oldWeeklyHabit(): Long = db.habitDao().insertHabitWithGoal(
        HabitEntity(
            type = HabitType.BUILD, name = "Gym", emoji = null, colorKey = "blue", sortOrder = 0,
            createdAt = Instant.parse("2026-11-02T08:00:00Z"), archivedAt = null, cleanSince = null, cleanSinceZone = null,
        ),
        HabitGoalEntity(habitId = 0, effectiveFrom = LocalDate.of(2026, 11, 2), period = GoalPeriod.WEEK, times = 3),
    )

    @Test
    fun editingAGoalAddsAGoalFromThisWeekAndKeepsTheCheckIns() = runTest {
        val id = oldWeeklyHabit()
        val done = setOf(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 24))
        done.forEach { repository.setCompleted(id, it, true) }

        repository.updateBuildHabit(id, " Gym time ", "💪", "green", GoalPeriod.WEEK, 4, DayOfWeek.MONDAY)

        val item = requireNotNull(repository.getHabit(id))
        assertEquals("Gym time", item.habit.name)
        assertEquals("💪", item.habit.emoji)
        assertEquals("green", item.habit.colorKey)
        assertEquals(
            listOf(
                Goal(LocalDate.of(2026, 11, 2), GoalPeriod.WEEK, 3),
                Goal(LocalDate.of(2026, 11, 23), GoalPeriod.WEEK, 4),
            ),
            item.goals,
        )
        assertEquals(done, item.completions)
    }

    @Test
    fun editingTheGoalOnTheDayItWasCreatedReplacesIt() = runTest {
        val id = repository.addBuildHabit("Read")
        repository.updateBuildHabit(id, "Read", null, "teal", GoalPeriod.MONTH, 12, DayOfWeek.MONDAY)
        assertEquals(listOf(Goal(today, GoalPeriod.MONTH, 12)), requireNotNull(repository.getHabit(id)).goals)
    }

    @Test
    fun editingAQuitHabitKeepsItsSlips() = runTest {
        val id = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)
        repository.addSlip(id, now.minus(Duration.ofDays(1)), "stress")
        val earlier = threeDaysAgo.minus(Duration.ofDays(4))
        repository.updateQuitHabit(id, "Cigarettes", "🚬", "red", cleanSince = earlier)

        val item = requireNotNull(repository.getHabit(id))
        assertEquals("Cigarettes", item.habit.name)
        assertEquals(earlier, item.habit.cleanSince)
        assertEquals(1, item.slips.size)
    }

    @Test
    fun cleanSinceAfterTheFirstSlipIsRefusedAndNothingChanges() = runTest {
        val id = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)
        repository.addSlip(id, now.minus(Duration.ofDays(2)), null)
        val refused = runCatching {
            repository.updateQuitHabit(id, "Renamed", null, "red", cleanSince = now.minus(Duration.ofDays(1)))
        }
        assertTrue(refused.isFailure)
        val item = requireNotNull(repository.getHabit(id))
        assertEquals("Smoking", item.habit.name)
        assertEquals(threeDaysAgo, item.habit.cleanSince)
    }

    @Test
    fun archivedHabitsLeaveTodayAndComeBackWithTheirHistory() = runTest {
        val read = repository.addBuildHabit("Read")
        val gym = repository.addBuildHabit("Gym")
        repository.setCompleted(read, today, true)
        repository.setCompleted(read, today.minusDays(1), true)

        repository.archiveHabit(read)
        assertEquals(listOf("Gym"), repository.observeActiveHabitsWithHistory().first().map { it.habit.name })
        val archived = repository.observeArchivedHabits().first().single()
        assertEquals(read, archived.id)
        assertEquals(now, archived.archivedAt)

        repository.restoreHabit(read)
        assertEquals(emptyList<Any>(), repository.observeArchivedHabits().first())
        val active = repository.observeActiveHabitsWithHistory().first()
        assertEquals(listOf(read, gym), active.map { it.habit.id }) // back in its old place
        assertEquals(setOf(today, today.minusDays(1)), active.first().completions)
    }

    @Test
    fun deletingAHabitRemovesOnlyItsOwnHistory() = runTest {
        val read = repository.addBuildHabit("Read")
        val gym = repository.addBuildHabit("Gym")
        val smoking = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)
        repository.setCompleted(read, today, true)
        repository.setCompleted(gym, today, true)
        repository.addSlip(smoking, now, null)

        repository.deleteHabit(read)
        assertEquals(null, repository.getHabit(read))
        assertEquals(setOf(today), requireNotNull(repository.getHabit(gym)).completions)
        assertEquals(1, requireNotNull(repository.getHabit(smoking)).slips.size)
    }

    @Test
    fun oneHabitCanBeWatchedLiveUntilItIsDeleted() = runTest {
        val read = repository.addBuildHabit("Read")
        val smoking = repository.addQuitHabit("Smoking", cleanSince = threeDaysAgo)

        repository.setCompleted(read, today, true)
        var item = requireNotNull(repository.observeHabit(read).first())
        assertEquals("Read", item.habit.name)
        assertEquals(listOf(Goal(today, GoalPeriod.DAY, 1)), item.goals)
        assertEquals(setOf(today), item.completions)

        val slipId = repository.addSlip(smoking, now, "stress")
        item = requireNotNull(repository.observeHabit(smoking).first())
        assertEquals(listOf("stress"), item.slips.map { it.note })
        repository.deleteSlip(slipId)
        assertEquals(emptyList<Slip>(), repository.observeHabit(smoking).first()?.slips)

        repository.archiveHabit(read)
        assertTrue(repository.observeHabit(read).first()?.habit?.archivedAt != null)
        repository.deleteHabit(read)
        assertEquals(null, repository.observeHabit(read).first())
        assertEquals(null, repository.observeHabit(999).first())
    }
}
