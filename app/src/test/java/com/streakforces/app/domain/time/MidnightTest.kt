package com.streakforces.app.domain.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class MidnightTest {
    private val cairo = ZoneId.of("Africa/Cairo")

    private fun at(local: String, zone: ZoneId): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    private fun next(local: String, zone: ZoneId = cairo): ZonedDateTime = nextMidnight(at(local, zone), zone).atZone(zone)

    @Test
    fun anOrdinaryDayEndsAtMidnight() {
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2026-12-01T00:00"), cairo), next("2026-11-30T14:25"))
    }

    @Test
    fun justAfterMidnightTheNextOneIsADayAway() {
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2026-12-02T00:00"), cairo), next("2026-12-01T00:00"))
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2026-12-02T00:00"), cairo), next("2026-12-01T00:00:00.001"))
    }

    @Test
    fun oneMillisecondBeforeMidnight() {
        val now = at("2026-11-30T23:59:59.999", cairo)
        assertEquals(1L, nextMidnight(now, cairo).toEpochMilli() - now.toEpochMilli())
    }

    @Test
    fun newYear() {
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2027-01-01T00:00"), cairo), next("2026-12-31T23:59:50"))
    }

    @Test
    fun leapDayAndTheDayAfter() {
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2028-02-29T00:00"), cairo), next("2028-02-28T21:00"))
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2028-03-01T00:00"), cairo), next("2028-02-29T21:00"))
        // Not a leap year: February 28 goes straight to March 1.
        assertEquals(ZonedDateTime.of(LocalDateTime.parse("2027-03-01T00:00"), cairo), next("2027-02-28T21:00"))
    }

    @Test
    fun whenClocksJumpForwardAtMidnightTheDayStartsAtOne() {
        // Chile moves its clocks from 00:00 to 01:00 on the first Sunday of September.
        val santiago = ZoneId.of("America/Santiago")
        val start = next("2026-09-05T20:00", santiago)
        assertEquals(LocalDateTime.parse("2026-09-06T01:00"), start.toLocalDateTime())
    }

    @Test
    fun whenClocksGoBackAtOneTheFirstMidnightCounts() {
        // Cuba moves its clocks from 01:00 back to 00:00 on the first Sunday of November,
        // so midnight happens twice; the day starts at the first one.
        val havana = ZoneId.of("America/Havana")
        val now = at("2026-10-31T22:00", havana)
        val start = nextMidnight(now, havana)
        assertEquals(LocalDateTime.parse("2026-11-01T00:00"), start.atZone(havana).toLocalDateTime())
        assertEquals(2 * 3_600_000L, start.toEpochMilli() - now.toEpochMilli())
    }

    @Test
    fun aDayWithAnHourMissingEndsAtTheUsualMidnight() {
        // Clocks jump forward at 02:00 in Berlin; the next day still starts at 00:00.
        val berlin = ZoneId.of("Europe/Berlin")
        val now = at("2027-03-28T01:00", berlin)
        val start = nextMidnight(now, berlin)
        assertEquals(LocalDateTime.parse("2027-03-29T00:00"), start.atZone(berlin).toLocalDateTime())
        assertEquals(22 * 3_600_000L, start.toEpochMilli() - now.toEpochMilli())
    }

    @Test
    fun theSameMomentHasADifferentMidnightInAnotherZone() {
        val now = at("2026-12-31T20:00", cairo) // Jan 1, 03:00 in Tokyo.
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(LocalDateTime.parse("2027-01-01T00:00"), nextMidnight(now, cairo).atZone(cairo).toLocalDateTime())
        assertEquals(LocalDateTime.parse("2027-01-02T00:00"), nextMidnight(now, tokyo).atZone(tokyo).toLocalDateTime())
        // Flying west: still Dec 31 in Los Angeles, so its midnight is Jan 1.
        val losAngeles = ZoneId.of("America/Los_Angeles")
        assertEquals(
            LocalDateTime.parse("2027-01-01T00:00"),
            nextMidnight(now, losAngeles).atZone(losAngeles).toLocalDateTime(),
        )
    }
}
