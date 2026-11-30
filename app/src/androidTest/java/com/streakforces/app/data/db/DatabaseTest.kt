package com.streakforces.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/** Database behavior, on a throwaway in-memory database (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    private lateinit var db: AppDatabase
    private lateinit var habits: HabitDao
    private lateinit var completions: CompletionDao
    private lateinit var slips: SlipDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        habits = db.habitDao()
        completions = db.completionDao()
        slips = db.slipDao()
    }

    @After
    fun tearDown() = db.close()

    private val day1: LocalDate = LocalDate.of(2026, 11, 27)
    private val day2: LocalDate = LocalDate.of(2026, 11, 28)

    private fun habit(name: String, sortOrder: Int, type: HabitType = HabitType.BUILD) = HabitEntity(
        type = type,
        name = name,
        emoji = "📚",
        colorKey = "teal",
        sortOrder = sortOrder,
        createdAt = Instant.parse("2026-11-28T08:00:00Z"),
        archivedAt = null,
        cleanSince = if (type == HabitType.QUIT) Instant.parse("2026-11-01T20:30:00Z") else null,
        cleanSinceZone = if (type == HabitType.QUIT) "Africa/Cairo" else null,
    )

    private fun everyDay(from: LocalDate) =
        HabitGoalEntity(habitId = 0, effectiveFrom = from, period = GoalPeriod.DAY, times = 1)

    @Test
    fun habitIsSavedWithItsGoalAndReadBackExactly() = runTest {
        val id = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))

        val saved = habits.getHabit(id)!!
        assertEquals(habit("Read", 0).copy(id = id), saved)
        assertEquals(
            listOf(HabitGoalEntity(id = 1, habitId = id, effectiveFrom = day1, period = GoalPeriod.DAY, times = 1)),
            habits.observeGoals(id).first(),
        )
    }

    @Test
    fun quitHabitKeepsCleanSinceMomentAndZone() = runTest {
        val id = habits.insertHabitWithGoal(habit("Smoking", 0, HabitType.QUIT), goal = null)
        val saved = habits.getHabit(id)!!
        assertEquals(Instant.parse("2026-11-01T20:30:00Z"), saved.cleanSince)
        assertEquals("Africa/Cairo", saved.cleanSinceZone)
        assertEquals(emptyList<HabitGoalEntity>(), habits.observeGoals(id).first())
    }

    @Test
    fun activeHabitsComeInOrderAndSkipArchived() = runTest {
        val gym = habits.insertHabitWithGoal(habit("Gym", 1), everyDay(day1))
        val read = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))
        val water = habits.insertHabitWithGoal(habit("Water", 2), everyDay(day1))
        assertEquals(2, habits.maxSortOrder())

        habits.setArchivedAt(water, Instant.parse("2026-11-28T09:00:00Z"))

        assertEquals(listOf(read, gym), habits.observeActiveHabits().first().map { it.id })
        assertEquals(listOf(water), habits.observeArchivedHabits().first().map { it.id })
    }

    @Test
    fun archivingKeepsHistoryAndRestoreBringsItBack() = runTest {
        val id = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))
        completions.insert(CompletionEntity(id, day1))

        habits.setArchivedAt(id, Instant.parse("2026-11-28T09:00:00Z"))
        assertEquals(1, completions.observeForHabit(id).first().size)

        habits.setArchivedAt(id, null)
        assertEquals(listOf(id), habits.observeActiveHabits().first().map { it.id })
        assertEquals(1, completions.observeForHabit(id).first().size)
    }

    @Test
    fun markingADayTwiceKeepsOneRowAndUnmarkingRemovesIt() = runTest {
        val id = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))
        completions.insert(CompletionEntity(id, day2))
        completions.insert(CompletionEntity(id, day2))
        assertEquals(listOf(CompletionEntity(id, day2)), completions.observeForHabit(id).first())

        completions.delete(id, day2)
        assertEquals(emptyList<CompletionEntity>(), completions.observeForHabit(id).first())
    }

    @Test
    fun completionsBetweenDatesIncludeBothEnds() = runTest {
        val id = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))
        listOf(day1.minusDays(1), day1, day2, day2.plusDays(1)).forEach {
            completions.insert(CompletionEntity(id, it))
        }
        assertEquals(listOf(day1, day2), completions.observeBetween(day1, day2).first().map { it.date })
    }

    @Test
    fun slipsKeepTimeZoneAndNote() = runTest {
        val id = habits.insertHabitWithGoal(habit("Smoking", 0, HabitType.QUIT), goal = null)
        val slipId = slips.insert(
            SlipEntity(
                habitId = id,
                occurredAt = Instant.parse("2026-11-20T21:15:00Z"),
                zoneId = "Europe/London",
                note = "stress",
            ),
        )
        val saved = slips.observeForHabit(id).first().single()
        assertEquals(slipId, saved.id)
        assertEquals(Instant.parse("2026-11-20T21:15:00Z"), saved.occurredAt)
        assertEquals("Europe/London", saved.zoneId)
        assertEquals("stress", saved.note)

        slips.delete(slipId)
        assertEquals(emptyList<SlipEntity>(), slips.observeForHabit(id).first())
    }

    @Test
    fun deletingAHabitRemovesOnlyItsOwnHistory() = runTest {
        val read = habits.insertHabitWithGoal(habit("Read", 0), everyDay(day1))
        val smoking = habits.insertHabitWithGoal(habit("Smoking", 1, HabitType.QUIT), goal = null)
        val gym = habits.insertHabitWithGoal(habit("Gym", 2), everyDay(day1))
        completions.insert(CompletionEntity(read, day1))
        completions.insert(CompletionEntity(gym, day1))
        completions.insert(CompletionEntity(gym, day2))
        slips.insert(SlipEntity(habitId = smoking, occurredAt = Instant.EPOCH, zoneId = "UTC", note = null))

        habits.deleteHabit(gym)

        assertNull(habits.getHabit(gym))
        assertEquals(emptyList<HabitGoalEntity>(), habits.observeGoals(gym).first())
        assertEquals(emptyList<CompletionEntity>(), completions.observeForHabit(gym).first())
        // Everything else is untouched.
        assertEquals(listOf(read, smoking), habits.observeActiveHabits().first().map { it.id })
        assertEquals(listOf(CompletionEntity(read, day1)), completions.observeAll().first())
        assertEquals(1, slips.observeAll().first().size)
        assertEquals(1, habits.observeGoals(read).first().size)
    }
}
