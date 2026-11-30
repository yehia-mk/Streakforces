package com.streakforces.app.domain.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TimeSourceTest {

    private class FakeTimeSource(var instant: Instant, var zoneId: ZoneId) : TimeSource {
        override fun now(): Instant = instant
        override fun zone(): ZoneId = zoneId
    }

    @Test
    fun `today uses the phone's current time zone`() {
        // 23:30 UTC on Nov 27 is already 01:30 on Nov 28 in Cairo (UTC+2).
        val time = FakeTimeSource(Instant.parse("2026-11-27T23:30:00Z"), ZoneId.of("UTC"))
        assertEquals(LocalDate.of(2026, 11, 27), time.today())

        time.zoneId = ZoneId.of("Africa/Cairo")
        assertEquals(LocalDate.of(2026, 11, 28), time.today())
    }

    @Test
    fun `day ends exactly at midnight`() {
        val zone = ZoneId.of("Europe/London")
        val time = FakeTimeSource(Instant.parse("2026-11-27T23:59:59Z"), zone)
        assertEquals(LocalDate.of(2026, 11, 27), time.today())

        time.instant = Instant.parse("2026-11-28T00:00:00Z")
        assertEquals(LocalDate.of(2026, 11, 28), time.today())
    }

    @Test
    fun `new year and leap day roll over correctly`() {
        val utc = ZoneId.of("UTC")
        assertEquals(
            LocalDate.of(2027, 1, 1),
            FakeTimeSource(Instant.parse("2027-01-01T00:00:00Z"), utc).today(),
        )
        assertEquals(
            LocalDate.of(2028, 2, 29),
            FakeTimeSource(Instant.parse("2028-02-29T12:00:00Z"), utc).today(),
        )
    }
}
