package com.streakforces.app.ui.theme

import android.app.UiModeManager
import com.streakforces.app.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemNightModeTest {
    @Test
    fun systemDefaultFollowsThePhone() {
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, systemNightModeFor(ThemeMode.SYSTEM))
    }

    @Test
    fun lightAndDarkAreFixed() {
        assertEquals(UiModeManager.MODE_NIGHT_NO, systemNightModeFor(ThemeMode.LIGHT))
        assertEquals(UiModeManager.MODE_NIGHT_YES, systemNightModeFor(ThemeMode.DARK))
    }

    @Test
    fun everyThemeHasItsOwnMode() {
        assertEquals(ThemeMode.entries.size, ThemeMode.entries.map(::systemNightModeFor).toSet().size)
    }
}
