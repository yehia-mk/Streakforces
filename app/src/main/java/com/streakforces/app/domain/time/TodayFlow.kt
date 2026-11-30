package com.streakforces.app.domain.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate

/**
 * Today's date as a live value. It emits right away, again at every midnight, and whenever
 * [timeChanges] fires (the clock or time zone was changed). Repeats of the same date are dropped.
 */
fun todayFlow(timeSource: TimeSource, timeChanges: Flow<Unit>): Flow<LocalDate> =
    channelFlow {
        launch { timeChanges.collect { send(timeSource.today()) } }
        while (true) {
            send(timeSource.today())
            delay(millisUntilNextMidnight(timeSource))
        }
    }.distinctUntilChanged()

/** Time left until the next local midnight (handles 23- and 25-hour DST days). At least 1 ms. */
internal fun millisUntilNextMidnight(timeSource: TimeSource): Long {
    val now = timeSource.now()
    return Duration.between(now, nextMidnight(now, timeSource.zone())).toMillis().coerceAtLeast(1)
}
