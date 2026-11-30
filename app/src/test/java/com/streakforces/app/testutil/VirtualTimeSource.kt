package com.streakforces.app.testutil

import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * A clock that moves with the coroutine test scheduler's virtual time, so `delay()`
 * and "now" stay in sync. [jump] simulates the user changing the phone's clock.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VirtualTimeSource(
    private val scheduler: TestCoroutineScheduler,
    private val start: Instant,
    var zoneId: ZoneId,
) : TimeSource {
    private var manualOffset: Duration = Duration.ZERO

    override fun now(): Instant = start.plusMillis(scheduler.currentTime).plus(manualOffset)

    override fun zone(): ZoneId = zoneId

    fun jump(by: Duration) {
        manualOffset = manualOffset.plus(by)
    }
}
