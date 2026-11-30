package com.streakforces.app.ui.detail

import com.streakforces.app.domain.calc.DayMark
import com.streakforces.app.domain.calc.Milestone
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
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HabitDetailViewModelTest {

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
    private fun at(local: String, zone: ZoneId = cairo): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    private fun habit(id: Long, type: HabitType, name: String, cleanSince: Instant? = null) = Habit(
        id = id, type = type, name = name, emoji = "🏃", colorKey = "blue", sortOrder = id.toInt(),
        createdAt = at("2026-10-01T08:00"), archivedAt = null, cleanSince = cleanSince, cleanSinceZone = cleanSince?.let { "Africa/Cairo" },
    )

    /** Every day since Oct 1; done Nov 20 – 27 (8 in a row) and a few October days. */
    private val gym = HabitWithHistory(
        habit = habit(1, HabitType.BUILD, "Gym"),
        goals = listOf(Goal.everyDay(d(10, 1))),
        completions = (20..27).map { d(11, it) }.toSet() + setOf(d(10, 1), d(10, 2), d(10, 3)),
    )

    private val smoking = HabitWithHistory(
        habit = habit(2, HabitType.QUIT, "Smoking", cleanSince = at("2026-11-01T09:00")),
        slips = listOf(
            Slip(1, at("2026-11-10T21:15"), cairo, "stress"),
            Slip(2, at("2026-11-18T08:00"), cairo, null),
        ),
    )

    private fun TestScope.open(id: Long): HabitDetailViewModel {
        repository.items.value = listOf(gym, smoking)
        val viewModel = HabitDetailViewModel(
            habitRepository = repository,
            habitId = id,
            today = today,
            now = today.map { time.nowZoned() },
            firstDayOfWeek = flowOf(DayOfWeek.MONDAY),
            initialToday = today.value,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val HabitDetailViewModel.state get() = uiState.value

    @Test
    fun `build habit shows its streaks, rates and goal`() = runTest {
        val state = open(1).state
        assertFalse(state.isLoading)
        assertEquals("Gym", state.header?.name)
        val build = state.build!!
        assertEquals(Goal.everyDay(d(10, 1)), build.goal)
        assertEquals(8, build.streak.current)
        assertEquals(8, build.streak.best)
        // Oct 1 – Nov 27: 58 days judged, 11 done.
        assertEquals(11.0 / 58, build.rates.allTime!!, 1e-9)
        // Oct 30 – Nov 27: 29 days, 8 done.
        assertEquals(8.0 / 29, build.rates.last30Days!!, 1e-9)
        assertNull(state.quit)
    }

    @Test
    fun `calendar months run from the first month to this month`() = runTest {
        val state = open(1).state
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), state.months)
        val november = state.calendar!!.month(YearMonth.of(2026, 11))
        val days = november.weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }
        assertEquals(DayMark.DONE, days.getValue(d(11, 20)).mark)
        assertEquals(DayMark.MISSED, days.getValue(d(11, 19)).mark)
        assertEquals(DayMark.NONE, days.getValue(d(11, 28)).mark)
    }

    @Test
    fun `tapping a day in the last week checks it off and tapping again undoes it`() = runTest {
        val viewModel = open(1)
        viewModel.toggleDay(d(11, 28))
        assertTrue(d(11, 28) in repository.items.value.first().completions)
        assertEquals(9, viewModel.state.build!!.streak.current)

        viewModel.toggleDay(d(11, 28))
        assertFalse(d(11, 28) in repository.items.value.first().completions)

        viewModel.toggleDay(d(11, 21)) // 7 days back: allowed
        assertFalse(d(11, 21) in repository.items.value.first().completions)
    }

    @Test
    fun `days more than a week back and future days can't be toggled`() = runTest {
        val viewModel = open(1)
        assertTrue(viewModel.state.canToggle(d(11, 21)))
        assertFalse(viewModel.state.canToggle(d(11, 20)))
        assertFalse(viewModel.state.canToggle(d(11, 29)))

        viewModel.toggleDay(d(11, 20))
        viewModel.toggleDay(d(11, 29))
        assertEquals(gym.completions, repository.items.value.first().completions)
    }

    @Test
    fun `the editable week follows today across midnight`() = runTest {
        val viewModel = open(1)
        today.value = d(11, 29)
        assertFalse(viewModel.state.canToggle(d(11, 21)))
        assertTrue(viewModel.state.canToggle(d(11, 22)))
    }

    @Test
    fun `quit habit shows clean days, best streak, badges and slips newest first`() = runTest {
        val state = open(2).state
        val quit = state.quit!!
        assertEquals(10, quit.clean.days) // since Nov 18
        assertEquals(10, quit.bestDays) // the current stretch: 9, 8, then 10 days
        assertEquals(LocalDateTime.parse("2026-11-01T09:00"), quit.cleanSince)
        assertEquals(listOf(2L, 1L), quit.slips.map { it.id })
        assertEquals(LocalDateTime.parse("2026-11-10T21:15"), quit.slips.last().at)
        assertEquals("stress", quit.slips.last().note)
        val earned = quit.badges.filter { it.isEarned }.map { it.milestone }
        assertEquals(listOf(Milestone.DAY_1, Milestone.DAYS_3, Milestone.WEEK_1), earned)
        assertEquals(d(12, 2), quit.badges.single { it.milestone == Milestone.WEEKS_2 }.date)
        assertNull(state.build)
        assertFalse(state.canToggle(d(11, 28)))
    }

    @Test
    fun `quit calendar marks slip days`() = runTest {
        val state = open(2).state
        val days = state.calendar!!.month(YearMonth.of(2026, 11)).weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }
        assertEquals(DayMark.SLIP, days.getValue(d(11, 10)).mark)
        assertEquals(DayMark.CLEAN, days.getValue(d(11, 11)).mark)
        assertEquals(listOf(YearMonth.of(2026, 11)), state.months)
    }

    @Test
    fun `deleting a slip asks first and then counts again without it`() = runTest {
        val viewModel = open(2)
        viewModel.askDeleteSlip(2)
        assertEquals(DetailDialog.DeleteSlip(viewModel.state.quit!!.slips.first()), viewModel.state.dialog)
        viewModel.dismissDialog()
        assertNull(viewModel.state.dialog)
        assertEquals(2, viewModel.state.quit!!.slips.size)

        viewModel.askDeleteSlip(2)
        viewModel.confirmDialog()
        assertEquals(listOf(1L), viewModel.state.quit!!.slips.map { it.id })
        assertEquals(18, viewModel.state.quit!!.clean.days) // back to counting from Nov 10
    }

    @Test
    fun `archive asks first, then closes the screen and keeps the history`() = runTest {
        val viewModel = open(1)
        viewModel.askArchive()
        assertEquals(DetailDialog.Archive, viewModel.state.dialog)
        viewModel.confirmDialog()
        assertTrue(viewModel.state.isGone)
        val stored = repository.items.value.first()
        assertNotNull(stored.habit.archivedAt)
        assertEquals(gym.completions, stored.completions)
    }

    @Test
    fun `delete asks first, then removes only this habit and closes`() = runTest {
        val viewModel = open(1)
        viewModel.askDelete()
        viewModel.dismissDialog()
        assertEquals(2, repository.items.value.size)

        viewModel.askDelete()
        viewModel.confirmDialog()
        assertTrue(viewModel.state.isGone)
        assertEquals(listOf(2L), repository.items.value.map { it.habit.id })
    }

    @Test
    fun `a habit deleted elsewhere closes the screen`() = runTest {
        val viewModel = open(1)
        repository.deleteHabit(1)
        assertTrue(viewModel.state.isGone)
    }

    @Test
    fun `a missing habit closes right away`() = runTest {
        repository.items.value = emptyList()
        val viewModel = HabitDetailViewModel(repository, 99, today, today.map { time.nowZoned() }, flowOf(DayOfWeek.MONDAY), today.value)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.state.isGone)
    }

    @Test
    fun `an edit made elsewhere shows up right away`() = runTest {
        val viewModel = open(1)
        repository.updateBuildHabit(1, "Gym time", null, "green", GoalPeriod.WEEK, 3, DayOfWeek.MONDAY)
        assertEquals("Gym time", viewModel.state.header?.name)
        // An every-day goal changes from today (SPEC.md "Rules added in M4" 1).
        assertEquals(Goal(d(11, 28), GoalPeriod.WEEK, 3), viewModel.state.build?.goal)
    }

    @Test
    fun `build habit has a 12-week chart that updates when a day is checked off`() = runTest {
        val viewModel = open(1)
        val weeks = viewModel.state.build!!.weeks
        assertEquals(12, weeks.size)
        assertEquals(d(11, 23), weeks.last().weekStart)
        assertEquals(5, weeks.last().done) // Nov 23–27
        assertEquals(3, weeks[10].done) // Nov 20–22
        assertTrue(weeks.all { it.goal == null })

        viewModel.toggleDay(d(11, 28))
        assertEquals(6, viewModel.state.build!!.weeks.last().done)
    }

    @Test
    fun `quit habit has one bar per clean streak`() = runTest {
        val bars = open(2).state.quit!!.streakBars
        assertEquals(0, bars.olderHidden)
        // Nov 1 → Nov 10 slip → Nov 18 slip → today.
        assertEquals(listOf(9L, 8L, 10L), bars.bars.map { it.days })
        assertTrue(bars.bars.last().isCurrent)
    }

    @Test
    fun `deleting a slip joins two streaks into one bar`() = runTest {
        val viewModel = open(2)
        viewModel.askDeleteSlip(1)
        viewModel.confirmDialog()
        assertEquals(listOf(17L, 10L), viewModel.state.quit!!.streakBars.bars.map { it.days })
    }

    @Test
    fun `chart averages are shown with one decimal`() {
        assertEquals("4.5", formatOneDecimal(4.5))
        assertEquals("4", formatOneDecimal(4.0))
        assertEquals("2.7", formatOneDecimal(8.0 / 3))
        assertEquals("0", formatOneDecimal(0.0))
        assertEquals("7", formatOneDecimal(6.96))
    }
}
