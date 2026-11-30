package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.GoalPeriod.DAY
import com.streakforces.app.domain.model.GoalPeriod.MONTH
import com.streakforces.app.domain.model.GoalPeriod.WEEK
import com.streakforces.app.domain.model.Slip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** 2026-11-28 is a Saturday. Monday-first weeks: Nov 2–8, 9–15, 16–22, 23–29, Nov 30–Dec 6. */
class HabitCalendarTest {

    private fun d(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

    private fun goal(from: LocalDate, period: GoalPeriod = DAY, times: Int = 1) = Goal(from, period, times)

    private val november = YearMonth.of(2026, 11)

    private fun build(goals: List<Goal>, done: Set<LocalDate>, today: LocalDate = d(11, 28), firstDay: DayOfWeek = MONDAY) =
        BuildCalendar(goals, done, today, firstDay)

    private fun CalendarMonth.day(date: LocalDate): CalendarDay =
        weeks.flatMap { it.days }.filterNotNull().single { it.date == date }

    private fun CalendarMonth.weekOf(date: LocalDate): CalendarWeek =
        weeks.single { week -> week.days.any { it?.date == date } }

    // ---- Build: every day ---------------------------------------------------------------------

    @Test
    fun `every-day habit marks done, missed and untouched days`() {
        val calendar = build(listOf(goal(d(11, 2))), setOf(d(11, 3), d(11, 4), d(11, 6)))
        val month = calendar.month(november)

        assertEquals(DayMark.NONE, month.day(d(11, 1)).mark) // before the habit
        assertEquals(DayMark.NONE, month.day(d(11, 2)).mark) // creation day: a free pass, not missed
        assertEquals(DayMark.DONE, month.day(d(11, 3)).mark)
        assertEquals(DayMark.MISSED, month.day(d(11, 5)).mark)
        assertEquals(DayMark.MISSED, month.day(d(11, 27)).mark)
        assertEquals(DayMark.NONE, month.day(d(11, 28)).mark) // today: never missed until midnight
        assertTrue(month.day(d(11, 28)).isToday)
        assertEquals(DayMark.NONE, month.day(d(11, 29)).mark)
        assertTrue(month.day(d(11, 29)).isFuture)
        assertFalse(month.showWeekColumn)
        assertNull(month.monthGoal)
    }

    @Test
    fun `days outside the month are blanks`() {
        val month = build(listOf(goal(d(11, 2))), emptySet()).month(november)
        assertEquals(6, month.weeks.size)
        assertEquals(List(6) { null }, month.weeks.first().days.take(6)) // Oct 26 – 31
        assertEquals(d(11, 1), month.weeks.first().days[6]?.date)
        assertEquals(d(11, 30), month.weeks.last().days[0]?.date)
        assertEquals(List(6) { null }, month.weeks.last().days.drop(1)) // Dec 1 – 6
    }

    @Test
    fun `today checked off shows as done`() {
        val month = build(listOf(goal(d(11, 2))), setOf(d(11, 28))).month(november)
        assertEquals(DayMark.DONE, month.day(d(11, 28)).mark)
    }

    @Test
    fun `a day checked off before the habit existed is done, and gaps after it are missed`() {
        val calendar = build(listOf(goal(d(11, 26))), setOf(d(11, 24), d(11, 26)))
        val month = calendar.month(november)
        assertEquals(DayMark.DONE, month.day(d(11, 24)).mark)
        assertEquals(DayMark.MISSED, month.day(d(11, 25)).mark)
        assertEquals(DayMark.NONE, month.day(d(11, 23)).mark)
    }

    // ---- Build: weekly and monthly -----------------------------------------------------------

    @Test
    fun `weekly goals tick the weeks that met it and never mark missed days`() {
        val done = setOf(
            d(11, 2), d(11, 4), d(11, 6), // met
            d(11, 9), // 1 of 3
            d(11, 16), d(11, 17), d(11, 18), // met
        )
        val month = build(listOf(goal(d(11, 2), WEEK, 3)), done).month(november)
        assertTrue(month.showWeekColumn)
        assertTrue(month.weekOf(d(11, 2)).goalMet)
        assertFalse(month.weekOf(d(11, 9)).goalMet)
        assertTrue(month.weekOf(d(11, 16)).goalMet)
        assertFalse(month.weekOf(d(11, 23)).goalMet) // this week, not met yet
        assertFalse(month.weekOf(d(11, 1)).goalMet) // Oct 26 – Nov 1: before the habit
        assertEquals(DayMark.NONE, month.day(d(11, 10)).mark)
        assertEquals(DayMark.DONE, month.day(d(11, 9)).mark)
    }

    @Test
    fun `a week across two months is ticked in both`() {
        val done = setOf(d(11, 30), d(12, 1), d(12, 2))
        val calendar = build(listOf(goal(d(11, 2), WEEK, 3)), done, today = d(12, 10))
        assertTrue(calendar.month(november).weekOf(d(11, 30)).goalMet)
        assertTrue(calendar.month(YearMonth.of(2026, 12)).weekOf(d(12, 1)).goalMet)
    }

    @Test
    fun `this week shows its tick as soon as the goal is met`() {
        val done = setOf(d(11, 23), d(11, 24))
        val month = build(listOf(goal(d(11, 2), WEEK, 2)), done).month(november)
        assertTrue(month.weekOf(d(11, 28)).goalMet)
    }

    @Test
    fun `week rows follow a Saturday first day`() {
        // Saturday-first weeks: Nov 21–27, Nov 28 – Dec 4.
        val done = setOf(d(11, 21), d(11, 27))
        val month = build(listOf(goal(d(11, 2), WEEK, 2)), done, firstDay = SATURDAY).month(november)
        assertNull(month.weeks.first().days[0]) // Saturday Oct 31
        assertEquals(d(11, 1), month.weeks.first().days[1]?.date)
        assertTrue(month.weekOf(d(11, 21)).goalMet)
        assertFalse(month.weekOf(d(11, 28)).goalMet)
    }

    @Test
    fun `monthly goals show the month's result`() {
        val done = (1..10).map { d(10, it) }.toSet() + setOf(d(11, 3), d(11, 4), d(11, 5))
        val calendar = build(listOf(goal(d(9, 1), MONTH, 10)), done)

        assertEquals(MonthGoalResult(done = 10, target = 10, isMet = true, isRunning = false), calendar.month(YearMonth.of(2026, 10)).monthGoal)
        assertEquals(MonthGoalResult(done = 3, target = 10, isMet = false, isRunning = true), calendar.month(november).monthGoal)
        assertEquals(MonthGoalResult(done = 0, target = 10, isMet = false, isRunning = false), calendar.month(YearMonth.of(2026, 9)).monthGoal)
        assertFalse(calendar.month(november).showWeekColumn)
    }

    @Test
    fun `a goal switched from weekly to every day shows each in its own way`() {
        // 2 a week from Monday Oct 5, every day from Monday Oct 26.
        val goals = listOf(goal(d(10, 5), WEEK, 2), goal(d(10, 26)))
        val calendar = build(goals, setOf(d(10, 5), d(10, 6), d(11, 2)))
        val october = calendar.month(YearMonth.of(2026, 10))
        assertTrue(october.showWeekColumn)
        assertTrue(october.weekOf(d(10, 5)).goalMet)
        assertEquals(DayMark.NONE, october.day(d(10, 13)).mark) // weekly goal: no missed days
        assertEquals(DayMark.MISSED, october.day(d(10, 27)).mark) // every day from Oct 26
        assertFalse(calendar.month(november).showWeekColumn)
        assertEquals(DayMark.MISSED, calendar.month(november).day(d(11, 3)).mark)
    }

    // ---- Build: which months to show -----------------------------------------------------------

    @Test
    fun `months run from the start of the history to this month`() {
        val calendar = build(listOf(goal(d(11, 2))), setOf(d(10, 30)))
        assertEquals(YearMonth.of(2026, 10), calendar.firstMonth)
        assertEquals(november, calendar.lastMonth)
    }

    @Test
    fun `a habit started in December still shows January after the year end`() {
        val calendar = build(listOf(goal(d(12, 30))), setOf(d(12, 30), d(1, 1, 2027)), today = d(1, 2, 2027))
        assertEquals(YearMonth.of(2026, 12), calendar.firstMonth)
        assertEquals(YearMonth.of(2027, 1), calendar.lastMonth)
        assertEquals(DayMark.MISSED, calendar.month(YearMonth.of(2026, 12)).day(d(12, 31)).mark)
        assertEquals(DayMark.DONE, calendar.month(YearMonth.of(2027, 1)).day(d(1, 1, 2027)).mark)
    }

    @Test
    fun `leap February has a 29th that can be missed`() {
        val calendar = build(listOf(goal(d(2, 27, 2028))), setOf(d(2, 27, 2028), d(2, 28, 2028)), today = d(3, 2, 2028))
        val february = calendar.month(YearMonth.of(2028, 2))
        assertEquals(DayMark.MISSED, february.day(d(2, 29, 2028)).mark)
        assertEquals(29, february.weeks.flatMap { it.days }.filterNotNull().size)
    }

    // ---- Quit ---------------------------------------------------------------------------------

    private val cairo = ZoneId.of("Africa/Cairo")
    private fun at(local: String, zone: ZoneId = cairo): ZonedDateTime = LocalDateTime.parse(local).atZone(zone)
    private var nextId = 1L
    private fun slip(local: String, zone: ZoneId = cairo) = Slip(nextId++, at(local, zone).toInstant(), zone, null)

    private val now = at("2026-11-28T18:00")
    private val start = Moment(at("2026-11-20T09:00", ZoneId.of("Europe/London")).toInstant(), ZoneId.of("Europe/London"))

    @Test
    fun `quit calendar shows clean days and slip days`() {
        val slips = listOf(slip("2026-11-25T21:15"), slip("2026-11-25T22:30"))
        val month = QuitCalendar(start, slips, now, MONDAY).month(november)
        assertEquals(DayMark.NONE, month.day(d(11, 19)).mark)
        assertEquals(DayMark.CLEAN, month.day(d(11, 20)).mark)
        assertEquals(DayMark.SLIP, month.day(d(11, 25)).mark)
        assertEquals(2, month.day(d(11, 25)).slips)
        assertEquals(DayMark.CLEAN, month.day(d(11, 26)).mark)
        assertEquals(DayMark.CLEAN, month.day(d(11, 28)).mark)
        assertTrue(month.day(d(11, 28)).isToday)
        assertEquals(DayMark.NONE, month.day(d(11, 29)).mark)
    }

    @Test
    fun `a slip shows on the date where it happened`() {
        // 01:00 on Nov 27 in Tokyo is still Nov 26 in Cairo.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val month = QuitCalendar(start, listOf(slip("2026-11-27T01:00", tokyo)), now, MONDAY).month(november)
        assertEquals(DayMark.SLIP, month.day(d(11, 27)).mark)
        assertEquals(DayMark.CLEAN, month.day(d(11, 26)).mark)
    }

    @Test
    fun `slips after now are ignored`() {
        val month = QuitCalendar(start, listOf(slip("2026-11-28T20:00")), now, MONDAY).month(november)
        assertEquals(DayMark.CLEAN, month.day(d(11, 28)).mark)
    }

    @Test
    fun `quit months run from clean since to this month`() {
        val calendar = QuitCalendar(Moment(at("2026-09-30T23:00").toInstant(), cairo), emptyList(), now, MONDAY)
        assertEquals(YearMonth.of(2026, 9), calendar.firstMonth)
        assertEquals(november, calendar.lastMonth)
        assertEquals(DayMark.CLEAN, calendar.month(YearMonth.of(2026, 10)).day(d(10, 15)).mark)
    }
}
