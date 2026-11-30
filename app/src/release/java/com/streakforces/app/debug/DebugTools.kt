package com.streakforces.app.debug

import com.streakforces.app.di.AppContainer

/** Release builds have no debug tools (see the debug copy of this file). */
object DebugTools {
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun sampleDataFiller(container: AppContainer): (suspend () -> Int)? = null
}
