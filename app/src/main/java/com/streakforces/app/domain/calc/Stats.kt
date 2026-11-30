package com.streakforces.app.domain.calc

import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.calendarPeriod
import com.streakforces.app.domain.time.startOfWeek
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.ceil

/** The first day of a Build habit's history: its creation day, or an earlier day checked off later. */
internal fun HabitWithHistory.historyStart(): LocalDate? {
    val created = goals.minOfOrNull { it.effectiveFrom } ?: return null
    return minOf(created, completions.minOrNull() ?: created)
}

/**
 * "This week" / "this month" on the Stats tab (SPEC.md "How the numbers work"): done so far vs.
 * what the goals ask for up to now, so a Tuesday isn't judged against a whole week.
 *
 * - Every day asks for a share of its goal: 1 for an every-day goal, 3/7 for "3 a week",
 *   4/30 for "4 a month" in a 30-day month (4/29 in a leap February). Goal changes apply per day.
 * - Counted days: from the start of the week/month (or the habit's history) up to yesterday,
 *   plus today once it's done. Today is never held against you before midnight.
 * - Each habit's done days are capped at what it was asked for, so a habit done more than
 *   needed can't hide one that's behind. Rate = capped done ÷ asked, over all Build habits.
 * - Null when nothing has been asked for yet (e.g. the first day of the week, nothing done).
 */
object SoFarRate {

    fun of(
        habits: List<HabitWithHistory>,
        period: GoalPeriod,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
    ): Double? {
        val range = calendarPeriod(today, period, firstDayOfWeek)
        var asked = 0.0
        var done = 0.0
        for (item in habits) {
            if (item.habit.type != HabitType.BUILD) continue
            val start = item.historyStart() ?: continue
            val sorted = item.goals.sortedBy { it.effectiveFrom }
            var habitAsked = 0.0
            var habitDone = 0
            var date = maxOf(range.start, start)
            while (date <= today && date <= range.endInclusive) {
                val isDone = date in item.completions
                if (date < today || isDone) {
                    habitAsked += dailyShare(goalOn(sorted, date), date)
                    if (isDone) habitDone++
                }
                date = date.plusDays(1)
            }
            asked += habitAsked
            done += minOf(habitDone.toDouble(), habitAsked)
        }
        return if (asked <= 0.0) null else done / asked
    }

    /** How much of its goal one day asks for. */
    fun dailyShare(goal: Goal, date: LocalDate): Double = when (goal.period) {
        GoalPeriod.DAY -> 1.0
        GoalPeriod.WEEK -> goal.times / 7.0
        GoalPeriod.MONTH -> goal.times.toDouble() / date.lengthOfMonth()
    }

    private fun goalOn(sorted: List<Goal>, date: LocalDate): Goal =
        sorted.lastOrNull { it.effectiveFrom <= date } ?: sorted.first()
}

/** One heatmap square: that day's "X of Y done" and how dark it is (0 = nothing done). */
data class HeatmapDay(val date: LocalDate, val done: Int, val total: Int, val level: Int, val isToday: Boolean)

/** One column of the heatmap. [days] has 7 entries from the week's first day; null = a future day. */
data class HeatmapWeek(val start: LocalDate, val days: List<HeatmapDay?>)

data class Heatmap(val weeks: List<HeatmapWeek>)

/**
 * The Stats heatmap (SPEC.md): one square per day for the last [WEEKS] weeks, the current week
 * last; the stronger the color, the more Build habits were done that day.
 *
 * Each day uses the same "X of Y done" as Today ([DaySummary]): every-day habits always count,
 * weekly and monthly ones only on days they're done. Habits count from the start of their
 * history. The level is the share done, in [LEVELS] steps: 0 = none done, 4 = all (or nearly all).
 */
object HeatmapCalculator {

    const val WEEKS = 13
    const val LEVELS = 4

    fun of(habits: List<HabitWithHistory>, today: LocalDate, firstDayOfWeek: DayOfWeek, weeks: Int = WEEKS): Heatmap {
        val build = habits
            .filter { it.habit.type == HabitType.BUILD }
            .mapNotNull { item -> item.historyStart()?.let { start -> Triple(item, start, item.goals.sortedBy { it.effectiveFrom }) } }
        val currentStart = today.startOfWeek(firstDayOfWeek)
        val columns = (weeks - 1 downTo 0).map { back ->
            val start = currentStart.minusWeeks(back.toLong())
            HeatmapWeek(
                start = start,
                days = (0L until 7L).map { offset ->
                    val date = start.plusDays(offset)
                    if (date > today) {
                        null
                    } else {
                        val states = build
                            .filter { (_, historyStart, _) -> historyStart <= date }
                            .map { (item, _, goals) ->
                                val goal = goals.lastOrNull { it.effectiveFrom <= date } ?: goals.first()
                                DayHabitState(isEveryDay = goal.isEveryDay, isDone = date in item.completions)
                            }
                        val summary = DaySummary.of(states)
                        HeatmapDay(date, summary.done, summary.total, level(summary.done, summary.total), date == today)
                    }
                },
            )
        }
        return Heatmap(columns)
    }

    /** 0 when nothing is done; otherwise 1..[LEVELS] by the share done (1 of 7 = 1, 7 of 7 = 4). */
    fun level(done: Int, total: Int): Int {
        if (done <= 0 || total <= 0) return 0
        return ceil(LEVELS * done.toDouble() / total).toInt().coerceIn(1, LEVELS)
    }
}

/** One Build habit's place in the Stats ranking. */
data class RankEntry(val item: HabitWithHistory, val rate: Double?, val streak: Streak)

/**
 * The Stats ranking (SPEC.md rule 7): strongest first by the last-30-days completion %, as shown
 * (whole percent). Ties go to the longer current streak (weeks count as 7 days, months as 30, so
 * different goals compare fairly), then to the order on Today. Habits with nothing to judge yet
 * ("Not yet") come last.
 */
object Ranking {

    fun rank(habits: List<HabitWithHistory>, today: LocalDate, firstDayOfWeek: DayOfWeek): List<RankEntry> =
        habits
            .filter { it.habit.type == HabitType.BUILD && it.goals.isNotEmpty() }
            .map { item ->
                RankEntry(
                    item = item,
                    rate = CompletionRate.of(item.goals, item.completions, today, firstDayOfWeek).last30Days,
                    streak = StreakCalculator.streak(item.goals, item.completions, today, firstDayOfWeek),
                )
            }
            .sortedWith(
                compareBy<RankEntry> { it.rate == null }
                    .thenByDescending { it.rate?.let(CompletionRate::percent) ?: 0 }
                    .thenByDescending { streakInDays(it.streak) }
                    .thenBy { it.item.habit.sortOrder },
            )

    /** A streak's rough length in days, only for breaking ties. */
    fun streakInDays(streak: Streak): Int = streak.current * when (streak.unit) {
        GoalPeriod.DAY -> 1
        GoalPeriod.WEEK -> 7
        GoalPeriod.MONTH -> 30
    }
}

