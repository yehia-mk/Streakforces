package com.streakforces.app.ui.stats

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.ui.components.heatmapCellTag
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

/** The Stats tab with fake state built from made-up habits (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class StatsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val cairo = ZoneId.of("Africa/Cairo")
    private val today = LocalDate.of(2026, 11, 28)
    private val now = LocalDateTime.parse("2026-11-28T18:00").atZone(cairo)

    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)
    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(cairo).toInstant()
    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    private fun habit(id: Long, type: HabitType, name: String, cleanSince: Instant? = null) = Habit(
        id = id, type = type, name = name, emoji = null, colorKey = "blue", sortOrder = id.toInt(),
        createdAt = at("2026-10-01T08:00"), archivedAt = null, cleanSince = cleanSince,
        cleanSinceZone = cleanSince?.let { "Africa/Cairo" },
    )

    private val gym = HabitWithHistory(habit(1, HabitType.BUILD, "Gym"), listOf(Goal.everyDay(d(10, 1))), days(d(11, 20), d(11, 27)))
    private val read = HabitWithHistory(habit(2, HabitType.BUILD, "Read"), listOf(Goal.everyDay(d(10, 1))), days(d(10, 1), d(11, 27)) - d(11, 25))
    private val smoking = HabitWithHistory(
        habit = habit(3, HabitType.QUIT, "Smoking", cleanSince = at("2026-11-01T09:00")),
        slips = listOf(Slip(1, at("2026-11-10T21:15"), cairo, null), Slip(2, at("2026-11-18T08:00"), cairo, null)),
    )

    private fun show(habits: List<HabitWithHistory>, onOpen: (Long) -> Unit = {}) {
        val state = StatsViewModel.buildState(habits, today, now, DayOfWeek.MONDAY)
        compose.setContent { StreakforcesTheme { StatsScreen(state, onOpenHabit = onOpen) } }
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNodeWithTag(STATS_LIST_TAG).performScrollToNode(matcher)
    }

    @Test
    fun emptyStateWithoutHabits() {
        show(emptyList())
        compose.onNodeWithText("Nothing to show yet").assertExists()
    }

    @Test
    fun showsThisWeekAndThisMonthSoFar() {
        show(listOf(gym, read))
        compose.onNodeWithText("This week").assertExists()
        compose.onNodeWithText("90%").assertExists() // 9 of 10
        compose.onNodeWithText("63%").assertExists() // 34 of 54
    }

    @Test
    fun tappingAHeatmapSquareDescribesThatDay() {
        show(listOf(gym, read))
        compose.onNodeWithTag(heatmapCellTag(d(11, 25))).performClick()
        compose.onNodeWithTag(HEATMAP_SELECTION_TAG).assertTextEquals("Wed, Nov 25: 1 of 2 done")
        compose.onNodeWithContentDescription("Yesterday: 2 of 2 done").assertExists()
    }

    @Test
    fun rankingListsTheStrongestFirstAndOpensTheHabit() {
        val opened = mutableListOf<Long>()
        show(listOf(gym, read), onOpen = { opened += it })
        scrollTo(hasTestTag(rankRowTag(1)))
        compose.onNodeWithContentDescription("Number 1: Read, 97% in the last 30 days, streak 🔥 2 days").assertExists()
        compose.onNodeWithContentDescription("Number 2: Gym, 28% in the last 30 days, streak 🔥 8 days").assertExists()
        compose.onNodeWithTag(rankRowTag(1)).performClick()
        assertEquals(listOf(1L), opened)
    }

    @Test
    fun quitHabitsShowTotalCleanDays() {
        show(listOf(gym, smoking))
        scrollTo(hasText("25 clean days in total"))
        compose.onNodeWithText("25 clean days in total").assertExists()
        compose.onNodeWithText("Now: 10 days clean  ·  2 slips").assertExists()
    }

    @Test
    fun onlyQuitHabitsSkipTheBuildSections() {
        show(listOf(smoking))
        compose.onNodeWithText("This week").assertDoesNotExist()
        compose.onNodeWithText("25 clean days in total").assertExists()
    }
}
