package com.streakforces.app.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The app's only way to ask "what time is it?". Tests swap in a fake to simulate
 * midnight, time-zone changes and leap days.
 */
interface TimeSource {
    fun now(): Instant

    /** The phone's current time zone. Read fresh every time, so a zone change is picked up. */
    fun zone(): ZoneId

    /** Today's calendar date in the phone's current time zone. Days end at midnight. */
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()
}

object SystemTimeSource : TimeSource {
    override fun now(): Instant = Instant.now()

    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/**
 * A stored time-zone ID as a [ZoneId]. Zone IDs come from the phone and are always valid, but a
 * backup from another phone could hold one this phone doesn't know; UTC is the safe fallback.
 */
fun zoneIdOrUtc(id: String?): ZoneId =
    id?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: java.time.ZoneOffset.UTC
