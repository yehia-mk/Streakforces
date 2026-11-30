package com.streakforces.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DayHeaderFormatTest {

    @Test
    fun `formats weekday, month and day`() {
        assertEquals("Saturday, November 28", formatDayHeader(LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun `formats leap day and year boundaries`() {
        assertEquals("Tuesday, February 29", formatDayHeader(LocalDate.of(2028, 2, 29)))
        assertEquals("Thursday, December 31", formatDayHeader(LocalDate.of(2026, 12, 31)))
        assertEquals("Friday, January 1", formatDayHeader(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `stays in English when the phone uses another language`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            assertEquals("Saturday, November 28", formatDayHeader(LocalDate.of(2026, 11, 28)))
        } finally {
            Locale.setDefault(original)
        }
    }
}
