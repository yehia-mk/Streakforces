package com.streakforces.app.ui.detail

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.ui.theme.StreakforcesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The habit detail screen with fake state built from made-up habits (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class HabitDetailScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val cairo = ZoneId.of("Africa/Cairo")
    private val today = LocalDate.of(2026, 11, 28)
    private val now = LocalDateTime.parse("2026-11-28T18:00").atZone(cairo)

    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)
    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(cairo).toInstant()

    private fun habit(id: Long, type: HabitType, name: String, cleanSince: Instant? = null) = Habit(
        id = id, type = type, name = name, emoji = "💪", colorKey = "blue", sortOrder = 0,
        createdAt = at("2026-10-01T08:00"), archivedAt = null, cleanSince = cleanSince,
        cleanSinceZone = cleanSince?.let { "Africa/Cairo" },
    )

    /** Every day since Oct 1, done Nov 20 – 27 (8 in a row) and Oct 1 – 3. */
    private val gym = HabitWithHistory(
        habit = habit(1, HabitType.BUILD, "Gym"),
        goals = listOf(Goal.everyDay(d(10, 1))),
        completions = (20..27).map { d(11, it) }.toSet() + setOf(d(10, 1), d(10, 2), d(10, 3)),
    )

    /** Clean since Oct 20; slips on Nov 10 and Nov 18. */
    private val smoking = HabitWithHistory(
        habit = habit(2, HabitType.QUIT, "Smoking", cleanSince = at("2026-10-20T09:00")),
        slips = listOf(Slip(1, at("2026-11-10T21:15"), cairo, "stress"), Slip(2, at("2026-11-18T08:00"), cairo, null)),
    )

    private fun stateOf(item: HabitWithHistory) = HabitDetailViewModel.buildState(item, today, now, DayOfWeek.MONDAY)

    private fun show(state: HabitDetailUiState, actions: HabitDetailActions = HabitDetailActions()) {
        compose.setContent { StreakforcesTheme { HabitDetailScreen(state, actions) } }
    }

    /** Scrolls the screen's list until a node matching [matcher] is on screen. */
    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNodeWithTag(DETAIL_LIST_TAG).performScrollToNode(matcher)
    }

    @Test
    fun buildHabitShowsItsNumbers() {
        show(stateOf(gym))
        compose.onNodeWithText("Gym").assertExists()
        compose.onNodeWithText("Every day").assertExists()
        compose.onNodeWithText("🔥 8 days").assertExists()
        compose.onNodeWithText("Best streak").assertExists()
        compose.onNodeWithText("28%").assertExists() // last 30 days: 8 of 29
        compose.onNodeWithText("19%").assertExists() // all time: 11 of 58
        compose.onNodeWithText("November 2026").assertExists()
    }

    @Test
    fun tappingARecentDayTogglesItButOlderDaysStayAsTheyAre() {
        val tapped = mutableListOf<LocalDate>()
        show(stateOf(gym), HabitDetailActions(onToggleDay = { tapped += it }))
        scrollTo(hasContentDescription("Yesterday"))
        compose.onNodeWithContentDescription("Yesterday").performClick()
        compose.onNodeWithContentDescription("Sat, Nov 21").performClick() // 7 days back: still allowed
        compose.onNodeWithContentDescription("Thu, Nov 19").performClick() // 9 days back: no
        assertEquals(listOf(d(11, 27), d(11, 21)), tapped)
    }

    @Test
    fun monthArrowsMoveBetweenMonths() {
        show(stateOf(gym))
        compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("October 2026").assertExists()
        compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
    }

    @Test
    fun weeklyHabitTicksTheWeeksThatMetTheGoal() {
        val swim = gym.copy(
            habit = gym.habit.copy(name = "Swim"),
            goals = listOf(Goal(d(11, 2), GoalPeriod.WEEK, 2)),
            completions = setOf(d(11, 2), d(11, 4), d(11, 10), d(11, 11)),
        )
        show(stateOf(swim))
        compose.onNodeWithText("2 days a week").assertExists()
        compose.onAllNodesWithContentDescription("Week goal met").assertCountEquals(2)
        compose.onNodeWithText("🔥 0 weeks", substring = true).assertDoesNotExist()
    }

    @Test
    fun quitHabitShowsBadgesAndSlips() {
        val deleted = mutableListOf<Long>()
        show(stateOf(smoking), HabitDetailActions(onDeleteSlip = { deleted += it }))
        compose.onNodeWithText("Habit to quit").assertExists()
        compose.onNodeWithText("Clean now").assertExists()
        compose.onNodeWithText("10 days").assertExists()
        compose.onNodeWithText("21 days").assertExists() // best: Oct 20 – Nov 10
        scrollTo(hasContentDescription("Earned: 1 week, on Nov 25"))
        compose.onNodeWithContentDescription("Earned: 1 week, on Nov 25").assertExists()
        compose.onNodeWithContentDescription("Coming up: 2 weeks, on Dec 2").assertExists()
        scrollTo(hasText("stress"))
        compose.onNodeWithText("stress").assertExists()
        compose.onNodeWithContentDescription("Delete slip from Tue, Nov 10", substring = true).performClick()
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun deletingASlipIsConfirmedFirst() {
        var confirmed = false
        val state = stateOf(smoking).let { it.copy(dialog = DetailDialog.DeleteSlip(it.quit!!.slips.last())) }
        show(state, HabitDetailActions(onConfirmDialog = { confirmed = true }))
        compose.onNodeWithText("Delete this slip?").assertExists()
        compose.onNodeWithText("Tue, Nov 10", substring = true).assertExists()
        compose.onAllNodesWithText("Delete").onFirst().performClick()
        assertEquals(true, confirmed)
    }

    @Test
    fun menuOffersEditArchiveAndDelete() {
        val calls = mutableListOf<String>()
        show(
            stateOf(gym),
            HabitDetailActions(onEdit = { calls += "edit $it" }, onArchive = { calls += "archive" }, onDelete = { calls += "delete" }),
        )
        compose.onNodeWithContentDescription("Options for Gym").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Options for Gym").performClick()
        compose.onNodeWithText("Archive").performClick()
        assertEquals(listOf("edit 1", "archive"), calls)
    }

    @Test
    fun archiveFromHereAsksFirst() {
        var confirmed = false
        show(stateOf(gym).copy(dialog = DetailDialog.Archive), HabitDetailActions(onConfirmDialog = { confirmed = true }))
        compose.onNodeWithText("Archive Gym?").assertExists()
        compose.onAllNodesWithText("Archive").onFirst().performClick()
        assertEquals(true, confirmed)
    }

    @Test
    fun buildHabitShowsTheLast12Weeks() {
        show(stateOf(gym))
        scrollTo(hasTestTag(WEEKS_CHART_TAG))
        compose.onNodeWithText("Last 12 weeks").assertExists()
        // Weeks since the habit started (Sep 28 week holds Oct 1–3), oldest first.
        compose.onNodeWithTag(WEEKS_CHART_TAG)
            .assertContentDescriptionEquals("Days done per week, last 12 weeks: 3, 0, 0, 0, 0, 0, 0, 3, 5. This week so far: 5.")
        compose.onNodeWithText("Average: 0.8 a week").assertExists() // 6 days over 8 finished weeks
    }

    @Test
    fun weeklyHabitChartShowsTheGoal() {
        val swim = gym.copy(habit = gym.habit.copy(name = "Swim"), goals = listOf(Goal(d(11, 2), GoalPeriod.WEEK, 2)))
        show(stateOf(swim))
        scrollTo(hasTestTag(WEEKS_CHART_TAG))
        compose.onNodeWithText("- - Goal: 2 days a week").assertExists()
    }

    @Test
    fun quitHabitShowsABarPerCleanStreak() {
        show(stateOf(smoking))
        scrollTo(hasTestTag(STREAKS_CHART_TAG))
        compose.onNodeWithText("Clean streaks").assertExists()
        compose.onNodeWithTag(STREAKS_CHART_TAG)
            .assertContentDescriptionEquals("Clean streaks in days, oldest first: 21, 8, 10. Current streak: 10 days.")
    }
}
