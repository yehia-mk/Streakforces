package com.streakforces.app.ui.edit

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.ui.theme.StreakforcesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

/** The habit form in edit mode, with fake state (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class EditHabitScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 28)

    private fun editing(form: HabitForm, originalGoal: Goal? = null) = AddHabitUiState(
        form = form,
        today = today,
        editing = EditTarget(habitId = 1, savedName = form.name, originalGoal = originalGoal, firstSlip = null),
    )

    private val gym = HabitForm(type = HabitType.BUILD, name = "Gym", period = GoalPeriod.WEEK, weeklyTimes = 3)
    private val weekly3 = Goal(LocalDate.of(2026, 11, 2), GoalPeriod.WEEK, 3)

    private fun show(state: AddHabitUiState, actions: AddHabitActions = AddHabitActions()) {
        compose.setContent { StreakforcesTheme { AddHabitScreen(state, actions) } }
    }

    @Test
    fun editModeHasItsTitleAndNoTypeChoice() {
        show(editing(gym, weekly3))
        compose.onNodeWithText("Edit habit").assertExists()
        compose.onNodeWithText("New habit").assertDoesNotExist()
        compose.onNodeWithText("Build").assertDoesNotExist()
        compose.onNodeWithText("Quit").assertDoesNotExist()
        compose.onNodeWithText("3 days a week").assertExists()
        // No goal change yet, so no note about it.
        compose.onNodeWithText("Past weeks keep the old goal.", substring = true).assertDoesNotExist()
    }

    @Test
    fun aChangedGoalExplainsWhenItStarts() {
        show(editing(gym.copy(weeklyTimes = 4), weekly3))
        compose.onNodeWithText(
            "The new goal counts from the start of this week. Past weeks keep the old goal.",
        ).assertExists()
    }

    @Test
    fun switchingUnitWarnsAboutANewStreak() {
        show(editing(gym.copy(period = GoalPeriod.MONTH), weekly3))
        compose.onNodeWithText("starts a new streak", substring = true).assertExists()
    }

    @Test
    fun archiveAndDeleteAreConfirmedFirst() {
        val calls = mutableListOf<String>()
        show(
            editing(gym, weekly3),
            AddHabitActions(onArchive = { calls += "archive" }, onDelete = { calls += "delete" }),
        )
        compose.onNodeWithText("Archive").performScrollTo().performClick()
        compose.onNodeWithText("Archive Gym?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Archive Gym?").assertDoesNotExist()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithText("Delete").performScrollTo().performClick()
        compose.onNodeWithText("Delete Gym?").assertExists()
        compose.onNodeWithText("Delete for good").performClick()
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun quitHabitShowsTheEditHelpForCleanSince() {
        val form = HabitForm(type = HabitType.QUIT, name = "Smoking", cleanSince = LocalDateTime.of(2026, 11, 20, 11, 0))
        show(editing(form))
        compose.onNodeWithText("Slips you've logged stay as they are.", substring = true).assertExists()
        compose.onNodeWithText("Goal").assertDoesNotExist()
    }

    @Test
    fun newHabitsHaveNoArchiveOrDelete() {
        show(AddHabitUiState(form = HabitForm(), today = today))
        compose.onNodeWithText("New habit").assertExists()
        compose.onNodeWithText("Archive or delete").assertDoesNotExist()
    }
}
