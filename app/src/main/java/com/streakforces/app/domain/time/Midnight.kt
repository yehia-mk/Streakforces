package com.streakforces.app.domain.time

import java.time.Instant
import java.time.ZoneId

/**
 * The moment the next day starts in [zone], seen from [now]. Usually 00:00 tomorrow; in zones
 * whose clocks jump forward at midnight (e.g. America/Santiago, Asia/Beirut) the day starts at
 * the first time that exists, such as 01:00.
 */
fun nextMidnight(now: Instant, zone: ZoneId): Instant =
    now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
