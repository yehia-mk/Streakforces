package com.streakforces.app.widget

import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WidgetTapRulesTest {
    private val today = LocalDate.parse("2026-11-30")

    private fun habit(type: HabitType = HabitType.BUILD, archivedAt: Instant? = null) = Habit(
        id = 1,
        type = type,
        name = "Read",
        emoji = null,
        colorKey = "teal",
        sortOrder = 0,
        createdAt = Instant.parse("2026-11-01T08:00:00Z"),
        archivedAt = archivedAt,
        cleanSince = if (type == HabitType.QUIT) Instant.parse("2026-11-01T08:00:00Z") else null,
        cleanSinceZone = if (type == HabitType.QUIT) "Africa/Cairo" else null,
    )

    @Test
    fun aTapOnTodaysWidgetTicks() {
        assertEquals(WidgetTap.CHECK_IN, WidgetTapRules.decide(today, today, habit()))
    }

    @Test
    fun aWidgetStillShowingYesterdayOnlyRefreshes() {
        assertEquals(WidgetTap.REFRESH_ONLY, WidgetTapRules.decide(today.minusDays(1), today, habit()))
    }

    @Test
    fun aWidgetFromTheNewYearsEveOnlyRefreshesOnNewYearsDay() {
        val jan1 = LocalDate.parse("2027-01-01")
        assertEquals(WidgetTap.REFRESH_ONLY, WidgetTapRules.decide(LocalDate.parse("2026-12-31"), jan1, habit()))
    }

    @Test
    fun afterFlyingWestAWidgetShowingTomorrowOnlyRefreshes() {
        // Drawn in Tokyo on Jan 1; tapped in Los Angeles, where it's still Dec 31.
        assertEquals(
            WidgetTap.REFRESH_ONLY,
            WidgetTapRules.decide(LocalDate.parse("2027-01-01"), LocalDate.parse("2026-12-31"), habit()),
        )
    }

    @Test
    fun aDeletedHabitOnlyRefreshes() {
        assertEquals(WidgetTap.REFRESH_ONLY, WidgetTapRules.decide(today, today, habit = null))
    }

    @Test
    fun anArchivedHabitOnlyRefreshes() {
        assertEquals(
            WidgetTap.REFRESH_ONLY,
            WidgetTapRules.decide(today, today, habit(archivedAt = Instant.parse("2026-11-30T09:00:00Z"))),
        )
    }

    @Test
    fun aQuitHabitIsNeverTicked() {
        assertEquals(WidgetTap.REFRESH_ONLY, WidgetTapRules.decide(today, today, habit(type = HabitType.QUIT)))
    }
}
