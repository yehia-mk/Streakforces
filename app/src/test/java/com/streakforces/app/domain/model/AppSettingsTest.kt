package com.streakforces.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek

class AppSettingsTest {

    @Test
    fun `defaults follow the phone for theme and week start`() {
        val settings = AppSettings()
        assertEquals(ThemeMode.SYSTEM, settings.theme)
        assertNull(settings.firstDayOfWeek)
    }

    @Test
    fun `until a day is picked the week starts on the region's day`() {
        assertEquals(DayOfWeek.SUNDAY, AppSettings().effectiveFirstDayOfWeek(DayOfWeek.SUNDAY))
        assertEquals(DayOfWeek.MONDAY, AppSettings().effectiveFirstDayOfWeek(DayOfWeek.MONDAY))
        assertEquals(DayOfWeek.SATURDAY, AppSettings().effectiveFirstDayOfWeek(DayOfWeek.SATURDAY))
    }

    @Test
    fun `a region whose week starts on another day falls back to Monday`() {
        // E.g. the Maldives start the week on Friday, which isn't one of the choices.
        assertEquals(DayOfWeek.MONDAY, AppSettings().effectiveFirstDayOfWeek(DayOfWeek.FRIDAY))
    }

    @Test
    fun `a picked day wins over the region`() {
        val settings = AppSettings(firstDayOfWeek = DayOfWeek.SATURDAY)
        assertEquals(DayOfWeek.SATURDAY, settings.effectiveFirstDayOfWeek(DayOfWeek.SUNDAY))
        assertEquals(DayOfWeek.SATURDAY, settings.effectiveFirstDayOfWeek(DayOfWeek.FRIDAY))
    }

    @Test
    fun `the three choices are Saturday, Sunday and Monday in that order`() {
        assertEquals(listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY), AppSettings.FIRST_DAY_CHOICES)
    }

    @Test
    fun `stored names are read back`() {
        assertEquals(AppSettings(ThemeMode.DARK, DayOfWeek.SATURDAY), AppSettings.fromStored("DARK", "SATURDAY"))
        assertEquals(AppSettings(ThemeMode.LIGHT, DayOfWeek.MONDAY), AppSettings.fromStored("LIGHT", "MONDAY"))
    }

    @Test
    fun `missing or unknown stored values fall back to the defaults`() {
        assertEquals(AppSettings(), AppSettings.fromStored(null, null))
        assertEquals(AppSettings(), AppSettings.fromStored("SEPIA", "FRIDAY"))
        assertEquals(AppSettings(), AppSettings.fromStored("dark", "saturday"))
    }
}
