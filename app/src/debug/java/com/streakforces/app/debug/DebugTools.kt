package com.streakforces.app.debug

import com.streakforces.app.di.AppContainer
import kotlinx.coroutines.flow.first

/**
 * Tools that exist only in debug builds. The release build has its own copy of this file
 * (in `src/release`) where every tool is missing, so none of this ever ships.
 */
object DebugTools {
    /** "Fill with sample data": adds example habits with history. Returns how many were added. */
    fun sampleDataFiller(container: AppContainer): (suspend () -> Int)? = {
        SampleData.fill(
            database = container.database,
            now = container.timeSource.now(),
            zone = container.timeSource.zone(),
            firstDayOfWeek = container.firstDayOfWeek.first(),
        )
    }
}
