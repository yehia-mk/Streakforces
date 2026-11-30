package com.streakforces.app.domain.time

import com.streakforces.app.testutil.VirtualTimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class TodayFlowTest {

    private val utc: ZoneId = ZoneOffset.UTC

    private fun TestScope.collect(
        time: TimeSource,
        changes: kotlinx.coroutines.flow.Flow<Unit> = emptyFlow(),
    ): MutableList<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            todayFlow(time, changes).toList(dates)
        }
        return dates
    }

    private fun day(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    @Test
    fun `emits today right away`() = runTest {
        val time = VirtualTimeSource(testScheduler, Instant.parse("2026-11-28T10:00:00Z"), utc)
        val dates = collect(time)
        assertEquals(listOf(day(11, 28)), dates)
    }

    @Test
    fun `rolls over exactly at midnight`() = runTest {
        val time = VirtualTimeSource(testScheduler, Instant.parse("2026-11-28T23:59:30Z"), utc)
        val dates = collect(time)

        advanceTimeBy(29_999)
        runCurrent()
        assertEquals(listOf(day(11, 28)), dates)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(day(11, 28), day(11, 29)), dates)
    }

    @Test
    fun `keeps rolling over across month and year ends`() = runTest {
        val time = VirtualTimeSource(testScheduler, Instant.parse("2026-12-30T12:00:00Z"), utc)
        val dates = collect(time)

        advanceTimeBy(Duration.ofDays(3).toMillis())
        runCurrent()
        assertEquals(
            listOf(day(12, 30), day(12, 31), day(1, 1, 2027), day(1, 2, 2027)),
            dates,
        )
    }

    @Test
    fun `time zone change updates the date and re-aligns the midnight timer`() = runTest {
        val changes = MutableSharedFlow<Unit>()
        val time = VirtualTimeSource(testScheduler, Instant.parse("2026-11-27T23:30:00Z"), utc)
        val dates = collect(time, changes)
        assertEquals(listOf(day(11, 27)), dates)

        // Flying to Cairo (UTC+2): it's already 01:30 on the 28th there.
        time.zoneId = ZoneId.of("Africa/Cairo")
        changes.emit(Unit)
        runCurrent()
        assertEquals(listOf(day(11, 27), day(11, 28)), dates)

        // The next change is Cairo's midnight: 22:00 UTC on the 28th.
        advanceTimeBy(Duration.ofMinutes(30 + 22 * 60).toMillis() - 1)
        runCurrent()
        assertEquals(listOf(day(11, 27), day(11, 28)), dates)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(day(11, 27), day(11, 28), day(11, 29)), dates)
    }

    @Test
    fun `manual clock change to another day is picked up, same-day changes are ignored`() = runTest {
        val changes = MutableSharedFlow<Unit>()
        val time = VirtualTimeSource(testScheduler, Instant.parse("2026-11-28T08:00:00Z"), utc)
        val dates = collect(time, changes)

        time.jump(Duration.ofHours(2))
        changes.emit(Unit)
        runCurrent()
        assertEquals(listOf(day(11, 28)), dates)

        time.jump(Duration.ofDays(-1))
        changes.emit(Unit)
        runCurrent()
        assertEquals(listOf(day(11, 28), day(11, 27)), dates)
    }

    @Test
    fun `daylight saving days are 23 and 25 hours long`() {
        val newYork = ZoneId.of("America/New_York")
        val fixed = { instant: String ->
            object : TimeSource {
                override fun now() = Instant.parse(instant)
                override fun zone() = newYork
            }
        }
        // 2027-03-14: clocks spring forward. Local midnight is 05:00 UTC.
        assertEquals(
            Duration.ofHours(23).toMillis(),
            millisUntilNextMidnight(fixed("2027-03-14T05:00:00Z")),
        )
        // 2026-11-01: clocks fall back. Local midnight is 04:00 UTC.
        assertEquals(
            Duration.ofHours(25).toMillis(),
            millisUntilNextMidnight(fixed("2026-11-01T04:00:00Z")),
        )
    }

    @Test
    fun `rolls over on the spring-forward day`() = runTest {
        val time = VirtualTimeSource(
            testScheduler,
            Instant.parse("2027-03-14T05:00:00Z"),
            ZoneId.of("America/New_York"),
        )
        val dates = collect(time)
        advanceTimeBy(Duration.ofHours(23).toMillis() + 1)
        runCurrent()
        assertEquals(listOf(day(3, 14, 2027), day(3, 15, 2027)), dates)
    }

    @Test
    fun `leap day comes between February 28 and March 1`() = runTest {
        val time = VirtualTimeSource(testScheduler, Instant.parse("2028-02-28T12:00:00Z"), utc)
        val dates = collect(time)
        advanceTimeBy(Duration.ofDays(2).toMillis())
        runCurrent()
        assertEquals(listOf(day(2, 28, 2028), day(2, 29, 2028), day(3, 1, 2028)), dates)
    }
}
