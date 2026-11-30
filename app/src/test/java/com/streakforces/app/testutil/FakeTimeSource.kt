package com.streakforces.app.testutil

import com.streakforces.app.domain.time.TimeSource
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** A clock that only moves when a test moves it. */
class FakeTimeSource(var instant: Instant, var zoneId: ZoneId) : TimeSource {
    constructor(local: String, zone: String) : this(
        ZonedDateTime.of(java.time.LocalDateTime.parse(local), ZoneId.of(zone)).toInstant(),
        ZoneId.of(zone),
    )

    override fun now(): Instant = instant

    override fun zone(): ZoneId = zoneId

    fun nowZoned(): ZonedDateTime = instant.atZone(zoneId)

    fun advance(by: Duration) {
        instant = instant.plus(by)
    }
}
