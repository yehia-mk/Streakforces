package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Slip
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class TotalCleanDaysTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val tokyo = ZoneId.of("Asia/Tokyo")

    private fun moment(local: String, zone: ZoneId = cairo) = Moment(LocalDateTime.parse(local).atZone(zone).toInstant(), zone)
    private fun slip(id: Long, local: String, zone: ZoneId = cairo) = moment(local, zone).let { Slip(id, it.at, it.zone, null) }
    private fun now(local: String, zone: ZoneId = cairo): ZonedDateTime = LocalDateTime.parse(local).atZone(zone)

    private val start = moment("2026-11-01T09:00")
    private val now = now("2026-11-28T18:00")

    private fun total(slips: List<Slip>, at: ZonedDateTime = now, from: Moment = start) =
        CleanTimeCalculator.totalCleanDays(from, slips, at)

    @Test
    fun `with no slips it equals the days clean counter`() {
        assertEquals(27, total(emptyList()))
        assertEquals(CleanTimeCalculator.current(start, emptyList(), now).days, total(emptyList()))
    }

    @Test
    fun `each date with a slip is left out`() {
        assertEquals(25, total(listOf(slip(1, "2026-11-10T21:15"), slip(2, "2026-11-18T08:00"))))
    }

    @Test
    fun `two slips on the same date count once`() {
        assertEquals(26, total(listOf(slip(1, "2026-11-10T08:00"), slip(2, "2026-11-10T22:00"))))
    }

    @Test
    fun `a slip today leaves today out`() {
        assertEquals(26, total(listOf(slip(1, "2026-11-28T10:00"))))
    }

    @Test
    fun `a slip on the start date changes nothing, the start date is day 0`() {
        assertEquals(27, total(listOf(slip(1, "2026-11-01T20:00"))))
    }

    @Test
    fun `started today is 0`() {
        assertEquals(0, total(emptyList(), from = moment("2026-11-28T08:00")))
    }

    @Test
    fun `never negative after flying west past the start date`() {
        val started = moment("2026-11-28T08:00", tokyo) // Nov 28 in Tokyo (Nov 27, 23:00 UTC)
        val inLosAngeles = now("2026-11-27T16:30", ZoneId.of("America/Los_Angeles")) // an hour and a half later, still Nov 27 there
        assertEquals(0, total(emptyList(), at = inLosAngeles, from = started))
    }

    @Test
    fun `a slip is dated where it happened`() {
        // 8 PM in Cairo on the start date, but logged in Tokyo, where it was already Nov 2.
        val evening = slip(1, "2026-11-02T03:00", tokyo)
        assertEquals(26, total(listOf(evening)))
    }

    @Test
    fun `slips after now are ignored`() {
        assertEquals(27, total(listOf(slip(1, "2026-11-28T20:00"))))
    }

    @Test
    fun `counts across the new year and a leap day`() {
        val from = moment("2027-12-31T09:00")
        val at = now("2028-03-01T09:00")
        // Dec 31 → Mar 1 = 1 + 31 + 29 days = 61, minus the slip date.
        assertEquals(61, total(emptyList(), at = at, from = from))
        assertEquals(60, total(listOf(slip(1, "2028-02-29T12:00")), at = at, from = from))
    }
}
