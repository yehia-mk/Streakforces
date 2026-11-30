package com.streakforces.app.ui.stats

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {

    // 18:00 in Cairo on Saturday Nov 28, 2026. Monday-first weeks: this week is Nov 23–29.
    private val time = FakeTimeSource("2026-11-28T18:00", "Africa/Cairo")
    private val cairo = ZoneId.of("Africa/Cairo")
    private val repository = FakeHabitRepository(time)
    private val today = MutableStateFlow(LocalDate.of(2026, 11, 28))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)
    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(cairo).toInstant()
    private fun days(from: LocalDate, to: LocalDate): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toSet()

    private fun habit(id: Long, type: HabitType, name: String, cleanSince: Instant? = null, archived: Boolean = false) = Habit(
        id = id, type = type, name = name, emoji = null, colorKey = "teal", sortOrder = id.toInt(),
        createdAt = at("2026-10-01T08:00"), archivedAt = if (archived) at("2026-11-20T08:00") else null,
        cleanSince = cleanSince, cleanSinceZone = cleanSince?.let { "Africa/Cairo" },
    )

    /** Every day since Oct 1; Nov 20 – 27 done. Last 30 days: 8 of 29. */
    private val gym = HabitWithHistory(
        habit = habit(1, HabitType.BUILD, "Gym"),
        goals = listOf(Goal.everyDay(d(10, 1))),
        completions = days(d(11, 20), d(11, 27)),
    )

    /** Every day since Oct 1; done every day since Oct 1 except Nov 25. */
    private val read = HabitWithHistory(
        habit = habit(2, HabitType.BUILD, "Read"),
        goals = listOf(Goal.everyDay(d(10, 1))),
        completions = days(d(10, 1), d(11, 27)) - d(11, 25),
    )

    private val smoking = HabitWithHistory(
        habit = habit(3, HabitType.QUIT, "Smoking", cleanSince = at("2026-11-01T09:00")),
        slips = listOf(Slip(1, at("2026-11-10T21:15"), cairo, "stress"), Slip(2, at("2026-11-18T08:00"), cairo, null)),
    )

    private val archivedRun = HabitWithHistory(
        habit = habit(4, HabitType.BUILD, "Run", archived = true),
        goals = listOf(Goal(d(10, 1), GoalPeriod.WEEK, 3)),
        completions = days(d(10, 1), d(11, 27)),
    )

    private fun TestScope.open(vararg items: HabitWithHistory): StatsViewModel {
        repository.items.value = items.toList()
        val viewModel = StatsViewModel(
            habitRepository = repository,
            today = today,
            now = today.map { time.nowZoned() },
            firstDayOfWeek = flowOf(DayOfWeek.MONDAY),
            initialToday = today.value,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val StatsViewModel.state get() = uiState.value

    @Test
    fun `no habits shows the empty state`() = runTest {
        val state = open().state
        assertFalse(state.isLoading)
        assertTrue(state.isEmpty)
        assertNull(state.heatmap)
        assertNull(state.weekRate)
    }

    @Test
    fun `rates so far for this week and this month`() = runTest {
        val state = open(gym, read).state
        // Week Mon Nov 23 – Fri Nov 27: gym 5 of 5, read 4 of 5.
        assertEquals(9.0 / 10, state.weekRate!!, 1e-9)
        // Month Nov 1 – 27: gym 8 of 27, read 26 of 27.
        assertEquals(34.0 / 54, state.monthRate!!, 1e-9)
    }

    @Test
    fun `ranking puts the strongest habit first`() = runTest {
        val state = open(gym, read).state
        assertEquals(listOf("Read", "Gym"), state.ranking.map { it.name })
        assertEquals(28.0 / 29, state.ranking[0].rate!!, 1e-9) // Oct 30 – Nov 27, all but Nov 25
        assertEquals(8.0 / 29, state.ranking[1].rate!!, 1e-9)
        assertEquals(8, state.ranking[1].streak.current)
    }

    @Test
    fun `heatmap covers 13 weeks of the build habits`() = runTest {
        val heatmap = open(gym, read, smoking).state.heatmap
        assertNotNull(heatmap)
        assertEquals(13, heatmap!!.weeks.size)
        val byDate = heatmap.weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }
        assertEquals(2 to 2, byDate.getValue(d(11, 24)).let { it.done to it.total })
        assertEquals(1 to 2, byDate.getValue(d(11, 25)).let { it.done to it.total })
        assertEquals(0 to 2, byDate.getValue(d(11, 28)).let { it.done to it.total })
    }

    @Test
    fun `quit habits show their total clean days`() = runTest {
        val state = open(smoking).state
        assertTrue(state.ranking.isEmpty())
        assertNull(state.heatmap)
        val row = state.quitTotals.single()
        assertEquals("Smoking", row.name)
        assertEquals(25L, row.totalCleanDays) // Nov 2 – 28, minus Nov 10 and Nov 18
        assertEquals(10L, row.current.days)
        assertEquals(2, row.slips)
        assertFalse(state.isEmpty)
    }

    @Test
    fun `archived habits are left out`() = runTest {
        val state = open(gym, archivedRun).state
        assertEquals(listOf("Gym"), state.ranking.map { it.name })
    }

    @Test
    fun `checking off today updates everything right away`() = runTest {
        val viewModel = open(gym, read)
        assertEquals(0, viewModel.state.heatmap!!.weeks.last().days[5]!!.done)
        repository.setCompleted(1, d(11, 28), true)
        val state = viewModel.state
        assertEquals(1, state.heatmap!!.weeks.last().days[5]!!.done)
        assertEquals(10.0 / 11, state.weekRate!!, 1e-9) // today now counts for gym
        assertEquals(9, state.ranking.single { it.name == "Gym" }.streak.current)
    }

    @Test
    fun `a new day moves the week`() = runTest {
        val viewModel = open(gym, read)
        time.instant = at("2026-11-30T09:00") // Monday
        today.value = d(11, 30)
        val state = viewModel.state
        assertEquals(d(11, 30), state.heatmap!!.weeks.last().start)
        assertNull(state.weekRate) // a new week, nothing done yet
    }
}
