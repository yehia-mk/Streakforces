package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Slip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CleanTimeCalculatorTest {

    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")
    private val london: ZoneId = ZoneId.of("Europe/London")
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")

    private fun at(local: String, zone: ZoneId = cairo): ZonedDateTime = LocalDateTime.parse(local).atZone(zone)
    private fun moment(local: String, zone: ZoneId = cairo) = Moment(at(local, zone).toInstant(), zone)
    private var nextId = 1L
    private fun slip(local: String, zone: ZoneId = cairo, note: String? = null) =
        Slip(nextId++, at(local, zone).toInstant(), zone, note)

    private val start = moment("2026-11-01T08:00")

    @Test
    fun `days clean are calendar days, not 24-hour blocks`() {
        val clean = CleanTimeCalculator.current(moment("2026-11-27T23:00"), emptyList(), at("2026-11-28T07:00"))
        assertEquals(1, clean.days) // 8 hours later, but the next date
        assertEquals(Duration.ofHours(8), clean.elapsed)

        assertEquals(27, CleanTimeCalculator.current(start, emptyList(), at("2026-11-28T07:00")).days)
    }

    @Test
    fun `same date shows elapsed time and zero days`() {
        val clean = CleanTimeCalculator.current(moment("2026-11-28T09:15"), emptyList(), at("2026-11-28T14:45"))
        assertEquals(0, clean.days)
        assertEquals(Duration.ofMinutes(330), clean.elapsed)
    }

    @Test
    fun `the last slip restarts the count`() {
        val slips = listOf(slip("2026-11-10T20:00"), slip("2026-11-20T23:30"), slip("2026-11-05T12:00"))
        val clean = CleanTimeCalculator.current(start, slips, at("2026-11-28T10:00"))
        assertEquals(moment("2026-11-20T23:30"), clean.since)
        assertEquals(8, clean.days)
    }

    @Test
    fun `a slip in the future is ignored until its time comes`() {
        // Happens after a manual clock change: the slip was logged "later" than the clock now says.
        val slips = listOf(slip("2026-11-28T12:00"))
        assertEquals(27, CleanTimeCalculator.current(start, slips, at("2026-11-28T10:00")).days)
        assertEquals(0, CleanTimeCalculator.current(start, slips, at("2026-11-28T12:30")).days)
    }

    @Test
    fun `slip dates are taken where the slip happened`() {
        // 23:30 in London on Nov 27 is 01:30 on Nov 28 in Cairo. The slip's own date is Nov 27,
        // so on the morning of Nov 28 in Cairo it's 1 day clean.
        val slips = listOf(slip("2026-11-27T23:30", london))
        assertEquals(1, CleanTimeCalculator.current(start, slips, at("2026-11-28T10:00", cairo)).days)
    }

    @Test
    fun `flying east or west never makes days negative`() {
        // Slipped at 08:00 on Nov 28 in Tokyo (Nov 27 23:00 in London). Back in London it's still Nov 27.
        val slips = listOf(slip("2026-11-28T08:00", tokyo))
        val clean = CleanTimeCalculator.current(start, slips, at("2026-11-27T23:30", london))
        assertEquals(0, clean.days)
        assertEquals(Duration.ofMinutes(30), clean.elapsed)
    }

    @Test
    fun `elapsed is never negative`() {
        // The clock was set back to before "clean since".
        val clean = CleanTimeCalculator.current(moment("2026-11-28T10:00"), emptyList(), at("2026-11-28T09:00"))
        assertEquals(Duration.ZERO, clean.elapsed)
        assertEquals(0, clean.days)
    }

    @Test
    fun `stretches and the best clean streak`() {
        val slips = listOf(slip("2026-11-04T22:00"), slip("2026-11-20T09:00"))
        val now = at("2026-11-28T10:00")
        val stretches = CleanTimeCalculator.stretches(start, slips, now)
        assertEquals(listOf(3L, 16L, 8L), stretches.map { it.days })
        assertNull(stretches.last().end)
        assertEquals(16, CleanTimeCalculator.bestDays(start, slips, now))
    }

    @Test
    fun `best streak is the current one when it is the longest`() {
        val slips = listOf(slip("2026-11-02T22:00"))
        assertEquals(26, CleanTimeCalculator.bestDays(start, slips, at("2026-11-28T10:00")))
        assertEquals(27, CleanTimeCalculator.bestDays(start, emptyList(), at("2026-11-28T10:00")))
    }

    @Test
    fun `two slips on the same day make a zero-day stretch`() {
        val slips = listOf(slip("2026-11-10T09:00"), slip("2026-11-10T21:00"))
        val stretches = CleanTimeCalculator.stretches(start, slips, at("2026-11-11T08:00"))
        assertEquals(listOf(9L, 0L, 1L), stretches.map { it.days })
    }

    @Test
    fun `counting crosses month, year and leap day`() {
        val newYear = CleanTimeCalculator.current(moment("2026-12-31T23:59"), emptyList(), at("2027-01-01T00:00"))
        assertEquals(1, newYear.days)
        val leap = CleanTimeCalculator.current(moment("2028-02-28T12:00"), emptyList(), at("2028-03-01T12:00"))
        assertEquals(2, leap.days)
        val noLeap = CleanTimeCalculator.current(moment("2027-02-28T12:00"), emptyList(), at("2027-03-01T12:00"))
        assertEquals(1, noLeap.days)
    }

    @Test
    fun `daylight saving days still count as one day`() {
        val newYork = ZoneId.of("America/New_York")
        // Clocks fell back on Nov 1, 2026 (a 25-hour day).
        val clean = CleanTimeCalculator.current(
            Moment(at("2026-10-31T12:00", newYork).toInstant(), newYork),
            emptyList(),
            at("2026-11-02T12:00", newYork),
        )
        assertEquals(2, clean.days)
        assertEquals(Duration.ofHours(49), clean.elapsed)
    }

    // ---- Rules for times and notes ----------------------------------------------------------

    private val cleanSince = Instant.parse("2026-11-25T08:00:00Z")
    private val now = Instant.parse("2026-11-28T08:00:00Z")

    @Test
    fun `slips must be between clean since and now`() {
        assertNull(QuitRules.checkSlipTime(Instant.parse("2026-11-26T08:00:00Z"), cleanSince, now))
        assertNull(QuitRules.checkSlipTime(cleanSince, cleanSince, now))
        assertNull(QuitRules.checkSlipTime(now, cleanSince, now))
        assertEquals(TimeProblem.BEFORE_START, QuitRules.checkSlipTime(cleanSince.minusSeconds(60), cleanSince, now))
        assertEquals(TimeProblem.IN_FUTURE, QuitRules.checkSlipTime(now.plusSeconds(60), cleanSince, now))
    }

    @Test
    fun `clean since can't be in the future`() {
        assertNull(QuitRules.checkCleanSince(now, now))
        assertNull(QuitRules.checkCleanSince(now.minusSeconds(86_400 * 400L), now))
        assertEquals(TimeProblem.IN_FUTURE, QuitRules.checkCleanSince(now.plusSeconds(1), now))
    }

    @Test
    fun `notes are trimmed, empty ones dropped, long ones cut`() {
        assertEquals("stress", QuitRules.cleanNote("  stress \n"))
        assertNull(QuitRules.cleanNote("   "))
        assertNull(QuitRules.cleanNote(null))
        assertEquals(QuitRules.MAX_NOTE_LENGTH, QuitRules.cleanNote("x".repeat(500))!!.length)
    }
}
