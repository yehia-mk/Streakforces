package com.streakforces.app.ui.edit

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.ui.theme.StreakforcesTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Add form with a recording fake repository (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class AddHabitScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private data class Added(val name: String, val emoji: String?, val colorKey: String, val period: GoalPeriod, val times: Int)

    private class RecordingRepository : HabitRepository {
        val added = mutableListOf<Added>()
        override fun observeActiveHabits(): Flow<List<Habit>> = emptyFlow()
        override fun observeActiveHabitsWithHistory(): Flow<List<HabitWithHistory>> = emptyFlow()
        override suspend fun addBuildHabit(name: String, emoji: String?, colorKey: String, period: GoalPeriod, times: Int): Long {
            added += Added(name, emoji, colorKey, period, times)
            return added.size.toLong()
        }
        val addedQuit = mutableListOf<Pair<String, Instant>>()
        override suspend fun addQuitHabit(name: String, emoji: String?, colorKey: String, cleanSince: Instant): Long {
            addedQuit += name to cleanSince
            return addedQuit.size.toLong()
        }
        override suspend fun addSlip(habitId: Long, occurredAt: Instant, note: String?): Long = 1
        override suspend fun deleteSlip(slipId: Long) = Unit
        override suspend fun setCompleted(habitId: Long, date: LocalDate, completed: Boolean) = Unit
        override suspend fun deleteHabit(id: Long) = Unit
        override fun observeArchivedHabits(): Flow<List<Habit>> = emptyFlow()
        override suspend fun getHabit(id: Long): HabitWithHistory? = null
        override fun observeHabit(id: Long): Flow<HabitWithHistory?> = emptyFlow()
        override suspend fun updateBuildHabit(
            id: Long, name: String, emoji: String?, colorKey: String, period: GoalPeriod, times: Int, firstDayOfWeek: DayOfWeek,
        ) = Unit
        override suspend fun updateQuitHabit(id: Long, name: String, emoji: String?, colorKey: String, cleanSince: Instant) = Unit
        override suspend fun archiveHabit(id: Long) = Unit
        override suspend fun restoreHabit(id: Long) = Unit
    }

    private val repository = RecordingRepository()

    // A fixed clock: 18:42 in Cairo on Saturday Nov 28, 2026.
    private val time = object : TimeSource {
        override fun now(): Instant = Instant.parse("2026-11-28T16:42:30Z")
        override fun zone(): ZoneId = ZoneId.of("Africa/Cairo")
    }
    private var closed = false

    private fun showForm() {
        val viewModel = AddHabitViewModel(repository, time)
        compose.setContent {
            StreakforcesTheme {
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                if (state.isSaved) closed = true
                AddHabitScreen(
                    state = state,
                    actions = AddHabitActions(
                        onTypeChange = viewModel::setType,
                        onNameChange = viewModel::setName,
                        onEmojiChange = viewModel::setEmoji,
                        onColorChange = viewModel::setColor,
                        onPeriodChange = viewModel::setPeriod,
                        onStepTimes = viewModel::stepTimes,
                        onCleanSinceDateChange = viewModel::setCleanSinceDate,
                        onCleanSinceTimeChange = viewModel::setCleanSinceTime,
                        onSave = viewModel::save,
                        onClose = { closed = true },
                    ),
                )
            }
        }
    }

    @Test
    fun saveNeedsAName() {
        showForm()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Habit name").performTextInput("Read")
        compose.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun fillsInAWeeklyHabitAndSavesIt() {
        showForm()
        compose.onNodeWithText("Habit name").performTextInput("Gym")
        compose.onNodeWithContentDescription("💪").performScrollTo().performClick()
        compose.onNodeWithContentDescription("💪").assertIsSelected()
        compose.onNodeWithContentDescription("Blue").performScrollTo().performClick()
        compose.onNodeWithText("Per week").performScrollTo().performClick()
        compose.onNodeWithText("3 days a week").assertExists()
        compose.onNodeWithContentDescription("More days").performScrollTo().performClick()
        compose.onNodeWithText("4 days a week").assertExists()
        compose.onNodeWithContentDescription("Fewer days").performClick()
        compose.onNodeWithText("3 days a week").assertExists()
        // Two taps in a row can be missed right after the emulator boots; leave a real gap.
        compose.mainClock.advanceTimeBy(DOUBLE_TAP_GAP_MS)
        compose.onNodeWithContentDescription("Fewer days").performClick()
        compose.onNodeWithText("2 days a week").assertExists()

        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()

        assertEquals(listOf(Added("Gym", "💪", "blue", GoalPeriod.WEEK, 2)), repository.added)
        assertTrue(closed)
    }

    @Test
    fun weeklyGoalStopsAtSix() {
        showForm()
        compose.onNodeWithText("Per week").performScrollTo().performClick()
        repeat(5) { compose.onNodeWithContentDescription("More days").performScrollTo().performClick() }
        compose.onNodeWithText("6 days a week").assertExists()
        compose.onNodeWithContentDescription("More days").assertIsNotEnabled()
    }

    @Test
    fun typedEmojiIsUsed() {
        showForm()
        compose.onNodeWithText("Habit name").performTextInput("Walk the dog")
        compose.onNodeWithText("Or type your own emoji").performScrollTo().performTextInput("🐕🐈")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals("🐕", repository.added.single().emoji)
    }

    @Test
    fun closeSavesNothing() {
        showForm()
        compose.onNodeWithText("Habit name").performTextInput("Gym")
        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(closed)
        assertEquals(emptyList<Added>(), repository.added)
    }

    @Test
    fun quitHabitAsksForCleanSinceInsteadOfAGoal() {
        showForm()
        compose.onNodeWithText("Quit").performClick()
        compose.onNodeWithText("Goal").assertDoesNotExist()
        compose.onNodeWithText("Clean since").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Date: Today").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("🚬").performScrollTo().assertExists()

        compose.onNodeWithText("Habit name").performTextInput("Smoking")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()

        // Saved as clean since "now" (to the minute) in the phone's zone.
        assertEquals(listOf("Smoking" to Instant.parse("2026-11-28T16:42:00Z")), repository.addedQuit)
        assertEquals(emptyList<Added>(), repository.added)
        assertTrue(closed)
    }

    @Test
    fun switchingBackToBuildShowsTheGoalAgain() {
        showForm()
        compose.onNodeWithText("Quit").performClick()
        compose.onNodeWithText("Build").performClick()
        compose.onNodeWithText("Goal").performScrollTo().assertExists()
        compose.onNodeWithText("Clean since").assertDoesNotExist()
    }

    private companion object {
        /** Longer than a double tap, so two separate taps are never merged. */
        const val DOUBLE_TAP_GAP_MS = 500L
    }
}
