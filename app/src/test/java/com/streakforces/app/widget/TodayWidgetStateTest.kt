package com.streakforces.app.widget

import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class TodayWidgetStateTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    private fun now(local: String, zone: ZoneId = cairo): ZonedDateTime = LocalDateTime.parse(local).atZone(zone)

    private fun date(text: String): LocalDate = LocalDate.parse(text)

    private fun build(
        id: Long,
        name: String,
        start: String = "2026-11-01",
        period: GoalPeriod = GoalPeriod.DAY,
        times: Int = 1,
        done: List<String> = emptyList(),
        emoji: String? = null,
    ) = HabitWithHistory(
        habit = Habit(
            id = id,
            type = HabitType.BUILD,
            name = name,
            emoji = emoji,
            colorKey = "teal",
            sortOrder = id.toInt(),
            createdAt = LocalDate.parse(start).atStartOfDay(cairo).toInstant(),
            archivedAt = null,
            cleanSince = null,
            cleanSinceZone = null,
        ),
        goals = listOf(Goal(effectiveFrom = date(start), period = period, times = times)),
        completions = done.map(::date).toSet(),
    )

    private fun quit(id: Long, name: String, cleanSince: String, slips: List<String> = emptyList()) = HabitWithHistory(
        habit = Habit(
            id = id,
            type = HabitType.QUIT,
            name = name,
            emoji = "🚬",
            colorKey = "red",
            sortOrder = id.toInt(),
            createdAt = LocalDateTime.parse(cleanSince).atZone(cairo).toInstant(),
            archivedAt = null,
            cleanSince = LocalDateTime.parse(cleanSince).atZone(cairo).toInstant(),
            cleanSinceZone = cairo.id,
        ),
        slips = slips.mapIndexed { i, at ->
            Slip(id = i + 1L, occurredAt = LocalDateTime.parse(at).atZone(cairo).toInstant(), zone = cairo, note = null)
        },
    )

    private fun state(
        habits: List<HabitWithHistory>,
        now: ZonedDateTime,
        settings: AppSettings = AppSettings(),
        firstDay: DayOfWeek = DayOfWeek.SATURDAY,
    ) = TodayWidgetState.build(habits, settings, firstDay, now)

    @Test
    fun noHabitsShowsTheEmptyMessage() {
        val state = state(emptyList(), now("2026-11-30T10:00"))
        assertTrue(state.isEmpty)
        assertFalse(state.showSummary)
        assertFalse(state.showCelebration)
        assertEquals(date("2026-11-30"), state.date)
    }

    @Test
    fun buildHabitsKeepTodaysOrderAndTicks() {
        val habits = listOf(
            build(1, "Read", done = listOf("2026-11-28", "2026-11-29", "2026-11-30")),
            build(2, "Gym", done = listOf("2026-11-29")),
        )
        val state = state(habits, now("2026-11-30T10:00"))
        assertEquals(listOf("Read", "Gym"), state.habits.map { it.name })
        assertEquals(listOf(true, false), state.habits.map { it.isDone })
        // Read: 3 days in a row; Gym: yesterday counts while today is still open.
        assertEquals(listOf(3, 1), state.habits.map { it.streak })
        assertEquals(1, state.summary.done)
        assertEquals(2, state.summary.total)
        assertTrue(state.showSummary)
        assertFalse(state.showCelebration)
        assertFalse(state.showSections)
    }

    @Test
    fun allEveryDayHabitsDoneCelebrates() {
        val habits = listOf(
            build(1, "Read", done = listOf("2026-11-30")),
            build(2, "Swim", period = GoalPeriod.WEEK, times = 3),
        )
        val state = state(habits, now("2026-11-30T10:00"))
        // Swim (weekly, not done today) doesn't block the celebration or count in "X of Y".
        assertTrue(state.showCelebration)
        assertEquals(1, state.summary.done)
        assertEquals(1, state.summary.total)
    }

    @Test
    fun onlyWeeklyHabitsNotDoneTodayShowNoSummary() {
        val state = state(listOf(build(1, "Swim", period = GoalPeriod.WEEK, times = 3)), now("2026-11-30T10:00"))
        assertFalse(state.isEmpty)
        assertFalse(state.showSummary)
        assertFalse(state.showCelebration)
    }

    @Test
    fun weeklyProgressFollowsTheFirstDayOfTheWeek() {
        // Mon Nov 30, 2026. Done Sat Nov 28 and Mon Nov 30.
        val swim = build(1, "Swim", period = GoalPeriod.WEEK, times = 3, done = listOf("2026-11-28", "2026-11-30"))
        val now = now("2026-11-30T10:00")
        val fromSaturday = state(listOf(swim), now, firstDay = DayOfWeek.SATURDAY).habits.single().progress
        val fromMonday = state(listOf(swim), now, firstDay = DayOfWeek.MONDAY).habits.single().progress
        assertEquals(2, fromSaturday?.done)
        assertEquals(1, fromMonday?.done)
        assertEquals(3, fromMonday?.target)
        assertTrue(fromMonday?.isCurrentPeriod == true)
    }

    @Test
    fun monthlyProgressAcrossTheNewYear() {
        val call = build(1, "Call family", period = GoalPeriod.MONTH, times = 4, done = listOf("2026-12-30", "2026-12-31"))
        val dec31 = state(listOf(call), now("2026-12-31T23:59")).habits.single()
        val jan1 = state(listOf(call), now("2027-01-01T00:01")).habits.single()
        assertEquals(2, dec31.progress?.done)
        assertEquals(0, jan1.progress?.done)
        assertEquals(GoalPeriod.MONTH, jan1.progress?.period)
    }

    @Test
    fun midnightClearsTheTicksButKeepsTheStreak() {
        val read = build(1, "Read", done = listOf("2026-11-29", "2026-11-30"))
        val before = state(listOf(read), now("2026-11-30T23:59:59")).habits.single()
        val after = state(listOf(read), now("2026-12-01T00:00:01"))
        assertTrue(before.isDone)
        assertEquals(date("2026-12-01"), after.date)
        assertFalse(after.habits.single().isDone)
        assertEquals(2, after.habits.single().streak)
        assertEquals(0, after.summary.done)
    }

    @Test
    fun leapDay() {
        val read = build(1, "Read", start = "2028-02-01", done = listOf("2028-02-28", "2028-02-29"))
        val state = state(listOf(read), now("2028-02-29T08:00"))
        assertEquals(date("2028-02-29"), state.date)
        assertTrue(state.habits.single().isDone)
        assertEquals(2, state.habits.single().streak)
    }

    @Test
    fun flyingWestGoesBackADayWithItsTicks() {
        val read = build(1, "Read", done = listOf("2026-12-31"))
        val instant = LocalDateTime.parse("2027-01-01T07:00").atZone(ZoneId.of("Asia/Tokyo"))
        val tokyo = state(listOf(read), instant)
        val losAngeles = state(listOf(read), instant.withZoneSameInstant(ZoneId.of("America/Los_Angeles")))
        assertEquals(date("2027-01-01"), tokyo.date)
        assertFalse(tokyo.habits.single().isDone)
        assertEquals(date("2026-12-31"), losAngeles.date)
        assertTrue(losAngeles.habits.single().isDone)
    }

    @Test
    fun quitHabitsShowTheirCleanDaysBelowWithSections() {
        val habits = listOf(
            build(1, "Read"),
            quit(2, "Smoking", cleanSince = "2026-11-20T09:00", slips = listOf("2026-11-27T22:00")),
            quit(3, "Soda", cleanSince = "2026-11-30T08:00"),
        )
        val state = state(habits, now("2026-11-30T10:00"))
        assertEquals(listOf("Read"), state.habits.map { it.name })
        assertEquals(listOf("Smoking", "Soda"), state.quitHabits.map { it.name })
        assertEquals(listOf(3L, 0L), state.quitHabits.map { it.clean.days })
        assertTrue(state.showSections)
    }

    @Test
    fun quitOnlyHasNoSectionsOrSummary() {
        val state = state(listOf(quit(1, "Smoking", cleanSince = "2026-11-01T09:00")), now("2026-11-30T10:00"))
        assertFalse(state.isEmpty)
        assertFalse(state.showSections)
        assertFalse(state.showSummary)
        assertEquals(29L, state.quitHabits.single().clean.days)
    }

    @Test
    fun theThemeChoiceIsCarried() {
        val habits = listOf(build(1, "Read"))
        val now = now("2026-11-30T10:00")
        for (theme in ThemeMode.entries) {
            assertEquals(theme, state(habits, now, AppSettings(theme = theme)).theme)
        }
    }

    @Test
    fun emojiAndColorPassThrough() {
        val state = state(listOf(build(1, "Read", emoji = "📚")), now("2026-11-30T10:00"))
        assertEquals("📚", state.habits.single().emoji)
        assertEquals("teal", state.habits.single().colorKey)
        assertNull(state.habits.single().progress)
    }
}
