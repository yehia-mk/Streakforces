package com.streakforces.app.ui.today

import com.streakforces.app.domain.calc.Milestone
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.testutil.FakeHabitRepository
import com.streakforces.app.testutil.FakeTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    // Saturday Nov 28, 2026, 10:00 in Cairo. Monday-first weeks: this week is Nov 23-29.
    private val time = FakeTimeSource("2026-11-28T10:00", "Africa/Cairo")
    private val saturday = LocalDate.of(2026, 11, 28)
    private val today = MutableStateFlow(time.today())
    private val now = MutableStateFlow(time.nowZoned())
    private val firstDay = MutableStateFlow(DayOfWeek.MONDAY)
    private val repository = FakeHabitRepository(time)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Moves the phone's clock and lets the live date and time flows catch up. */
    private fun setClock(local: String, zone: String = "Africa/Cairo") {
        time.zoneId = ZoneId.of(zone)
        time.instant = LocalDateTime.parse(local).atZone(time.zoneId).toInstant()
        today.value = time.today()
        now.value = time.nowZoned()
    }

    private fun TestScope.createViewModel(): TodayViewModel {
        val viewModel = TodayViewModel(repository, time, today, now, firstDay)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val TodayViewModel.state get() = uiState.value
    private fun TodayViewModel.row(name: String) = state.habits.single { it.name == name }
    private fun TodayViewModel.quit(name: String) = state.quitHabits.single { it.name == name }

    @Test
    fun `starts loading, then shows today with no habits`() = runTest {
        val viewModel = TodayViewModel(repository, time, today, now, firstDay)
        assertTrue(viewModel.state.isLoading)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertFalse(viewModel.state.isLoading)
        assertEquals(saturday, viewModel.state.selectedDate)
        assertTrue(viewModel.state.isToday)
        assertTrue(viewModel.state.isEmpty)
        assertFalse(viewModel.state.showCelebration)
    }

    // ---- Build habits (M2) ------------------------------------------------------------------

    @Test
    fun `owner's M2 walkthrough`() = runTest {
        repository.addBuildHabit("Read", "📚", "teal", GoalPeriod.DAY, 1)
        repository.addBuildHabit("Gym", "💪", "blue", GoalPeriod.WEEK, 3)
        val viewModel = createViewModel()
        val read = viewModel.row("Read").id
        val gym = viewModel.row("Gym").id

        // Gym (weekly) isn't counted until it's done today.
        assertEquals(0 to 1, viewModel.state.summary.done to viewModel.state.summary.total)
        assertEquals(RowProgress(0, 3, GoalPeriod.WEEK, isCurrentPeriod = true), viewModel.row("Gym").progress)
        assertNull(viewModel.row("Read").progress)

        viewModel.setDone(read, true)
        assertEquals(1, viewModel.row("Read").streak)
        assertTrue(viewModel.state.showCelebration)

        viewModel.setDone(read, false)
        assertEquals(0, viewModel.row("Read").streak)
        assertFalse(viewModel.state.showCelebration)

        viewModel.previousDay()
        assertEquals(saturday.minusDays(1), viewModel.state.selectedDate)
        viewModel.setDone(read, true)
        assertTrue(viewModel.row("Read").isDone)
        assertFalse(viewModel.state.showCelebration) // the celebration is only for today
        viewModel.nextDay()
        viewModel.setDone(read, true)
        assertEquals(2, viewModel.row("Read").streak)

        viewModel.setDone(gym, true)
        assertEquals(RowProgress(1, 3, GoalPeriod.WEEK, isCurrentPeriod = true), viewModel.row("Gym").progress)
        assertEquals(2 to 2, viewModel.state.summary.done to viewModel.state.summary.total)
        assertEquals(GoalPeriod.WEEK, viewModel.row("Gym").streakUnit)
    }

    @Test
    fun `can go back at most 7 days and not into the future`() = runTest {
        val viewModel = createViewModel()
        assertFalse(viewModel.state.canGoForward)
        viewModel.nextDay()
        assertEquals(saturday, viewModel.state.selectedDate)

        repeat(10) { viewModel.previousDay() }
        assertEquals(saturday.minusDays(7), viewModel.state.selectedDate)
        assertFalse(viewModel.state.canGoBack)

        viewModel.goToToday()
        assertTrue(viewModel.state.isToday)
    }

    @Test
    fun `progress for a day in last week says that week`() = runTest {
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.WEEK, 3)
        val viewModel = createViewModel()
        repeat(6) { viewModel.previousDay() } // Sunday Nov 22, in last week
        viewModel.setDone(viewModel.row("Gym").id, true)
        assertEquals(RowProgress(1, 3, GoalPeriod.WEEK, isCurrentPeriod = false), viewModel.row("Gym").progress)
    }

    @Test
    fun `midnight moves to the new day and keeps the streak`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        val viewModel = createViewModel()
        viewModel.setDone(viewModel.row("Read").id, true)
        assertTrue(viewModel.state.showCelebration)

        setClock("2026-11-29T00:00")
        assertEquals(saturday.plusDays(1), viewModel.state.selectedDate)
        assertFalse(viewModel.row("Read").isDone)
        assertEquals(1, viewModel.row("Read").streak) // yesterday still counts; today is pending
        assertFalse(viewModel.state.showCelebration)
    }

    @Test
    fun `changing the first day of the week regroups the weekly progress`() = runTest {
        setClock("2026-11-16T10:00")
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.WEEK, 3)
        setClock("2026-11-29T10:00") // Sunday
        val viewModel = createViewModel()
        val gym = viewModel.row("Gym").id
        viewModel.previousDay() // Saturday 28
        viewModel.setDone(gym, true)
        viewModel.goToToday()
        viewModel.setDone(gym, true)

        assertEquals(2, viewModel.row("Gym").progress!!.done) // Monday-first: Sat + Sun together
        firstDay.value = DayOfWeek.SUNDAY
        assertEquals(1, viewModel.row("Gym").progress!!.done) // Sunday-first: a new week began today
    }

    // ---- Quit habits (M3) -------------------------------------------------------------------

    @Test
    fun `owner's M3 walkthrough`() = runTest {
        // "Smoking", clean since 3 days ago -> 3 days clean + the 3-day badge.
        repository.addQuitHabit("Smoking", "🚬", "red", cleanSince = time.now().minus(Duration.ofDays(3)))
        val viewModel = createViewModel()
        assertEquals(3, viewModel.quit("Smoking").clean.days)
        assertEquals(Milestone.DAYS_3, viewModel.quit("Smoking").latestBadge)
        assertTrue(viewModel.state.habits.isEmpty())
        assertEquals(0, viewModel.state.summary.total) // Quit habits aren't part of "X of Y done"

        // I slipped -> the time defaults to now; add a note and save.
        viewModel.openSlip(viewModel.quit("Smoking").id)
        val draft = viewModel.state.slipDraft!!
        assertEquals(LocalDateTime.of(2026, 11, 28, 10, 0), draft.at)
        assertEquals(LocalDate.of(2026, 11, 25), draft.minDate)
        assertTrue(draft.canSave)
        viewModel.setSlipNote("  stress ")
        viewModel.saveSlip()

        assertNull(viewModel.state.slipDraft)
        val freshStart = assertNotNullAndGet(viewModel.state.freshStart)
        assertEquals("Smoking", freshStart.habitName)
        assertEquals("stress", repository.items.value.single().slips.single().note)
        assertEquals(0, viewModel.quit("Smoking").clean.days)
        assertNull(viewModel.quit("Smoking").latestBadge)

        // Two hours later the counter shows hours.
        setClock("2026-11-28T12:05")
        assertEquals(Duration.ofMinutes(125), viewModel.quit("Smoking").clean.elapsed)

        // Undo -> back to 3 days, and the slip is gone.
        viewModel.undoSlip(freshStart.slipId)
        assertNull(viewModel.state.freshStart)
        assertEquals(3, viewModel.quit("Smoking").clean.days)
        assertTrue(repository.items.value.single().slips.isEmpty())
    }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    @Test
    fun `slip at 11 PM shows 1 day clean the next morning`() = runTest {
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now().minus(Duration.ofDays(10)))
        setClock("2026-11-28T23:00")
        val viewModel = createViewModel()
        viewModel.openSlip(viewModel.quit("Smoking").id)
        viewModel.saveSlip()
        assertEquals(0, viewModel.quit("Smoking").clean.days)

        setClock("2026-11-29T07:00")
        assertEquals(1, viewModel.quit("Smoking").clean.days)
        assertEquals(Milestone.DAY_1, viewModel.quit("Smoking").latestBadge)
    }

    @Test
    fun `a slip can be logged for an earlier time but not the future or before the start`() = runTest {
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now().minus(Duration.ofDays(3))) // Nov 25 10:00
        val viewModel = createViewModel()
        val id = viewModel.quit("Smoking").id
        viewModel.openSlip(id)

        viewModel.setSlipTime(LocalTime.of(10, 1)) // a minute from now
        assertEquals(TimeProblem.IN_FUTURE, viewModel.state.slipDraft!!.problem)
        assertFalse(viewModel.state.slipDraft!!.canSave)
        viewModel.saveSlip()
        assertTrue(repository.items.value.single().slips.isEmpty())

        viewModel.setSlipDate(LocalDate.of(2026, 11, 25))
        viewModel.setSlipTime(LocalTime.of(9, 59)) // a minute before "clean since"
        assertEquals(TimeProblem.BEFORE_START, viewModel.state.slipDraft!!.problem)

        viewModel.setSlipTime(LocalTime.of(10, 0)) // exactly at "clean since" is fine
        assertNull(viewModel.state.slipDraft!!.problem)

        viewModel.setSlipDate(LocalDate.of(2026, 11, 27))
        viewModel.setSlipTime(LocalTime.of(21, 30))
        viewModel.saveSlip()
        // Slipped yesterday evening: 1 day clean this morning.
        assertEquals(1, viewModel.quit("Smoking").clean.days)
    }

    @Test
    fun `cancel logs nothing`() = runTest {
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now().minus(Duration.ofDays(3)))
        val viewModel = createViewModel()
        viewModel.openSlip(viewModel.quit("Smoking").id)
        viewModel.setSlipNote("bored")
        viewModel.cancelSlip()
        assertNull(viewModel.state.slipDraft)
        assertTrue(repository.items.value.single().slips.isEmpty())
        assertEquals(3, viewModel.quit("Smoking").clean.days)
    }

    @Test
    fun `fresh start message goes away without undo`() = runTest {
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now().minus(Duration.ofDays(3)))
        val viewModel = createViewModel()
        viewModel.openSlip(viewModel.quit("Smoking").id)
        viewModel.saveSlip()
        viewModel.freshStartShown()
        assertNull(viewModel.state.freshStart)
        assertEquals(1, repository.items.value.single().slips.size)
    }

    @Test
    fun `quit counter follows the time zone of the slip and of today`() = runTest {
        // Clean since 23:30 London time on Nov 27 (already 01:30 Nov 28 in Cairo).
        setClock("2026-11-27T23:30", "Europe/London")
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now())
        // Next morning in Cairo: the start's own date (Nov 27, London) -> 1 day.
        setClock("2026-11-28T10:00", "Africa/Cairo")
        val viewModel = createViewModel()
        assertEquals(1, viewModel.quit("Smoking").clean.days)
    }

    @Test
    fun `build and quit habits are listed separately and both count as not empty`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now())
        val viewModel = createViewModel()
        assertEquals(listOf("Read"), viewModel.state.habits.map { it.name })
        assertEquals(listOf("Smoking"), viewModel.state.quitHabits.map { it.name })
        assertFalse(viewModel.state.isEmpty)
        assertEquals(0 to 1, viewModel.state.summary.done to viewModel.state.summary.total)
    }

    // ---- Archive and delete (M4) --------------------------------------------------------------

    @Test
    fun `archiving hides a habit from Today and from the done count, and Undo brings it back`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.DAY, 1)
        val viewModel = createViewModel()
        val read = viewModel.row("Read").id
        viewModel.setDone(read, true)
        viewModel.previousDay()
        viewModel.setDone(read, true)
        viewModel.goToToday()
        assertEquals(2, viewModel.row("Read").streak)
        assertEquals(1 to 2, viewModel.state.summary.done to viewModel.state.summary.total)

        viewModel.archive(read)
        assertEquals(listOf("Gym"), viewModel.state.habits.map { it.name })
        assertEquals(0 to 1, viewModel.state.summary.done to viewModel.state.summary.total)
        assertEquals(ArchivedNotice(read, "Read"), viewModel.state.archived)

        viewModel.undoArchive(read)
        assertNull(viewModel.state.archived)
        assertEquals(listOf("Read", "Gym"), viewModel.state.habits.map { it.name }) // back in its old place
        assertEquals(2, viewModel.row("Read").streak) // with its history
        assertTrue(viewModel.row("Read").isDone)
    }

    @Test
    fun `archiving the only unfinished every-day habit shows the celebration`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.DAY, 1)
        val viewModel = createViewModel()
        viewModel.setDone(viewModel.row("Read").id, true)
        assertFalse(viewModel.state.showCelebration)
        viewModel.archive(viewModel.row("Gym").id)
        assertTrue(viewModel.state.showCelebration)
    }

    @Test
    fun `archived quit habits leave Today too`() = runTest {
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now())
        val viewModel = createViewModel()
        viewModel.archive(viewModel.quit("Smoking").id)
        assertTrue(viewModel.state.isEmpty)
        viewModel.archivedShown()
        assertNull(viewModel.state.archived)
        assertNotNull(repository.items.value.single().habit.archivedAt) // still stored
    }

    @Test
    fun `delete asks first, and Cancel keeps the habit`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        val viewModel = createViewModel()
        val read = viewModel.row("Read").id
        viewModel.askDelete(read)
        assertEquals(PendingDelete(read, "Read"), viewModel.state.pendingDelete)
        assertEquals(1, repository.items.value.size)

        viewModel.cancelDelete()
        assertNull(viewModel.state.pendingDelete)
        assertEquals(1, repository.items.value.size)
    }

    @Test
    fun `confirmed delete removes only that habit and its history`() = runTest {
        repository.addBuildHabit("Read", null, "teal", GoalPeriod.DAY, 1)
        repository.addBuildHabit("Gym", null, "blue", GoalPeriod.DAY, 1)
        repository.addQuitHabit("Smoking", null, "red", cleanSince = time.now().minus(Duration.ofDays(3)))
        val viewModel = createViewModel()
        viewModel.setDone(viewModel.row("Gym").id, true)
        viewModel.openSlip(viewModel.quit("Smoking").id)
        viewModel.saveSlip()

        viewModel.askDelete(viewModel.row("Read").id)
        viewModel.confirmDelete()
        assertNull(viewModel.state.pendingDelete)
        assertEquals(listOf("Gym"), viewModel.state.habits.map { it.name })
        assertTrue(viewModel.row("Gym").isDone)
        assertEquals(1, repository.items.value.single { it.habit.name == "Smoking" }.slips.size)
    }
}
