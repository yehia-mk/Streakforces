package com.streakforces.app.domain.model

import java.time.DayOfWeek

/** Light or dark look: follow the phone, or always one of them. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The owner's choices in Settings.
 *
 * [firstDayOfWeek] is null until a day is picked; the week then starts on the phone's region's
 * day (see [effectiveFirstDayOfWeek]).
 */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val firstDayOfWeek: DayOfWeek? = null,
) {
    /** The week's first day actually used, given the phone region's [regional] first day. */
    fun effectiveFirstDayOfWeek(regional: DayOfWeek): DayOfWeek =
        firstDayOfWeek ?: regional.takeIf { it in FIRST_DAY_CHOICES } ?: DayOfWeek.MONDAY

    companion object {
        /** The days a week can start on (SPEC.md: Saturday / Sunday / Monday), in the order shown. */
        val FIRST_DAY_CHOICES: List<DayOfWeek> = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY)

        /** Reads stored names leniently: anything unknown falls back to the default. */
        fun fromStored(theme: String?, firstDayOfWeek: String?): AppSettings = AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == theme } ?: ThemeMode.SYSTEM,
            firstDayOfWeek = FIRST_DAY_CHOICES.firstOrNull { it.name == firstDayOfWeek },
        )
    }
}
