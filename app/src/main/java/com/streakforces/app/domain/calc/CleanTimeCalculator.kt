package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Slip
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** An exact moment plus the time zone it happened in (a start, or a slip). */
data class Moment(val at: Instant, val zone: ZoneId) {
    /** The calendar date where it happened. */
    val localDate: LocalDate get() = at.atZone(zone).toLocalDate()
}

/** The current clean streak of a Quit habit. */
data class CleanTime(
    /** When the current streak started: the last slip, or "clean since" if there was none. */
    val since: Moment,
    /** Calendar days from [since]'s date to today (the next date = 1 day). Never negative. */
    val days: Long,
    /** Exact time since [since], shown as hours on the same date. Never negative. */
    val elapsed: Duration,
)

/** One stretch without a slip. [end] is null for the current, still-running stretch. */
data class CleanStretch(val start: Moment, val end: Moment?, val days: Long)

/**
 * Clean-time rules (SPEC.md):
 * - Days clean are calendar days between the start's (or last slip's) date, in the zone where it
 *   happened, and today's date in the phone's current zone. A slip at 11 PM shows 1 day the
 *   next morning. If a time-zone change puts today before that date, it's 0 (never negative).
 * - Slips after "now" (e.g. after a clock change) are ignored until their time comes.
 */
object CleanTimeCalculator {

    fun current(cleanSince: Moment, slips: List<Slip>, now: ZonedDateTime): CleanTime {
        val since = lastReset(cleanSince, slips, now.toInstant())
        return CleanTime(
            since = since,
            days = daysBetween(since, now.toLocalDate()),
            elapsed = Duration.between(since.at, now.toInstant()).coerceAtLeast(Duration.ZERO),
        )
    }

    /** Every clean stretch, oldest first; the last one is still running. */
    fun stretches(cleanSince: Moment, slips: List<Slip>, now: ZonedDateTime): List<CleanStretch> {
        val resets = slips
            .filter { it.occurredAt >= cleanSince.at && it.occurredAt <= now.toInstant() }
            .sortedBy { it.occurredAt }
            .map { Moment(it.occurredAt, it.zone) }
        val starts = listOf(cleanSince) + resets
        return starts.mapIndexed { index, start ->
            val end = resets.getOrNull(index)
            val days = if (end != null) daysBetween(start, end.localDate) else daysBetween(start, now.toLocalDate())
            CleanStretch(start, end, days)
        }
    }

    /** The longest stretch ever, in days (the current one included). */
    fun bestDays(cleanSince: Moment, slips: List<Slip>, now: ZonedDateTime): Long =
        stretches(cleanSince, slips, now).maxOf { it.days }

    /**
     * Total clean days (SPEC.md Stats): every date after the start date, up to today, with no
     * slip on it (dates where it happened, like the counter). With no slips this equals the
     * "days clean" counter. The start date itself is day 0, as on the counter.
     */
    fun totalCleanDays(cleanSince: Moment, slips: List<Slip>, now: ZonedDateTime): Long {
        val start = cleanSince.localDate
        val today = now.toLocalDate()
        if (today <= start) return 0
        val slipDates = slips
            .filter { it.occurredAt >= cleanSince.at && it.occurredAt <= now.toInstant() }
            .map { Moment(it.occurredAt, it.zone).localDate }
            .filter { it > start && it <= today }
            .toSet()
        return ChronoUnit.DAYS.between(start, today) - slipDates.size
    }

    private fun lastReset(cleanSince: Moment, slips: List<Slip>, now: Instant): Moment =
        slips
            .filter { it.occurredAt >= cleanSince.at && it.occurredAt <= now }
            .maxByOrNull { it.occurredAt }
            ?.let { Moment(it.occurredAt, it.zone) }
            ?: cleanSince

    private fun daysBetween(start: Moment, date: LocalDate): Long =
        ChronoUnit.DAYS.between(start.localDate, date).coerceAtLeast(0)
}

/** Why a chosen time can't be used. */
enum class TimeProblem {
    /** A slip before the habit's "clean since" moment. */
    BEFORE_START,

    /** A moment that hasn't happened yet. */
    IN_FUTURE,

    /** "Clean since" moved to after a slip that's already logged. */
    AFTER_SLIP,
}

object QuitRules {
    /** Max length of a slip note. */
    const val MAX_NOTE_LENGTH = 200

    /**
     * "Clean since" can be any moment up to now. When editing a habit that has slips, it can't
     * move past the first one ([firstSlip]), or that slip would drop out of the history.
     */
    fun checkCleanSince(at: Instant, now: Instant, firstSlip: Instant? = null): TimeProblem? = when {
        at > now -> TimeProblem.IN_FUTURE
        firstSlip != null && at > firstSlip -> TimeProblem.AFTER_SLIP
        else -> null
    }

    /** A slip must be between "clean since" and now (SPEC.md rule 4). */
    fun checkSlipTime(at: Instant, cleanSince: Instant, now: Instant): TimeProblem? = when {
        at > now -> TimeProblem.IN_FUTURE
        at < cleanSince -> TimeProblem.BEFORE_START
        else -> null
    }

    /** A trimmed note, or null when empty. */
    fun cleanNote(note: String?): String? = note?.trim()?.take(MAX_NOTE_LENGTH)?.ifEmpty { null }
}
