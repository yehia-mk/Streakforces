package com.streakforces.app.data.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun `dates round-trip through epoch days`() {
        listOf(
            LocalDate.of(1970, 1, 1),
            LocalDate.of(2028, 2, 29),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2099, 1, 1),
        ).forEach { date ->
            assertEquals(date, converters.epochDayToLocalDate(converters.localDateToEpochDay(date)))
        }
        assertEquals(0L, converters.localDateToEpochDay(LocalDate.of(1970, 1, 1)))
    }

    @Test
    fun `moments round-trip through epoch milliseconds`() {
        val instant = Instant.parse("2026-11-28T23:59:59.123Z")
        assertEquals(instant, converters.epochMilliToInstant(converters.instantToEpochMilli(instant)))
    }

    @Test
    fun `nulls stay null`() {
        assertNull(converters.localDateToEpochDay(null))
        assertNull(converters.epochDayToLocalDate(null))
        assertNull(converters.instantToEpochMilli(null))
        assertNull(converters.epochMilliToInstant(null))
    }
}
