package com.streakforces.app.debug

import com.streakforces.app.data.db.AppDatabase
import com.streakforces.app.data.db.CompletionEntity
import com.streakforces.app.data.db.HabitEntity
import com.streakforces.app.data.db.HabitGoalEntity
import com.streakforces.app.data.db.SlipEntity
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.time.calendarPeriod
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

/** One example habit with its history (debug builds only). */
data class SampleHabit(
    val type: HabitType,
    val name: String,
    val emoji: String,
    val colorKey: String,
    val createdOn: LocalDate,
    val goals: List<Goal> = emptyList(),
    val completions: Set<LocalDate> = emptySet(),
    /** Quit habits: when the first clean streak started, on the phone's clock. */
    val cleanSince: LocalDateTime? = null,
    val slips: List<Pair<LocalDateTime, String?>> = emptyList(),
)

/**
 * "Fill with sample data" for trying the screens with a few months of history. It only ever
 * adds habits; the owner's own habits are never changed. Lives in the debug source set, so it
 * never ships in a release build. Nothing is checked off for today, so today stays the owner's.
 */
object SampleData {

    fun build(today: LocalDate, firstDayOfWeek: DayOfWeek, random: Random = Random(SEED)): List<SampleHabit> {
        val yesterday = today.minusDays(1)

        // Every day for 120 days, mostly done, with the last 12 days in a row (so a 12-day streak).
        val meditateStart = today.minusDays(120)
        val meditate = days(meditateStart, today.minusDays(14)).filter { random.nextDouble() < 0.8 }.toSet() +
            days(today.minusDays(12), yesterday)

        // 3 days a week for 100 days: most weeks 3 or 4 runs, some only 2.
        val runStart = today.minusDays(100)
        val runs = weeks(runStart, yesterday, firstDayOfWeek).flatMap { week ->
            week.shuffled(random).take(listOf(2, 3, 3, 4).random(random))
        }.toSet()

        // Every day for 60 days, nearly always done.
        val waterStart = today.minusDays(60)
        val water = days(waterStart, yesterday).filter { random.nextDouble() < 0.93 }.toSet()

        // 4 days a month since 5 months ago.
        val familyStart = today.minusMonths(5).withDayOfMonth(1)
        val family = generateSequence(familyStart) { it.plusMonths(1) }
            .takeWhile { it <= yesterday }
            .flatMap { month ->
                days(month, minOf(month.withDayOfMonth(month.lengthOfMonth()), yesterday))
                    .shuffled(random)
                    .take(listOf(3, 4, 5, 6).random(random))
            }.toSet()

        // 2 a week for a while, then switched to every day (a goal change, kept as history).
        val studyStart = today.minusDays(90)
        val studySwitch = calendarPeriod(today.minusDays(21), GoalPeriod.WEEK, firstDayOfWeek).start
        val study = weeks(studyStart, studySwitch.minusDays(1), firstDayOfWeek)
            .flatMap { it.shuffled(random).take(2) }.toSet() +
            days(studySwitch, yesterday).filter { random.nextDouble() < 0.75 }

        return listOf(
            SampleHabit(HabitType.BUILD, "Meditate", "🧘", "teal", meditateStart, listOf(Goal.everyDay(meditateStart)), meditate),
            SampleHabit(HabitType.BUILD, "Run", "🏃", "blue", runStart, listOf(Goal(runStart, GoalPeriod.WEEK, 3)), runs),
            SampleHabit(HabitType.BUILD, "Drink water", "💧", "indigo", waterStart, listOf(Goal.everyDay(waterStart)), water),
            SampleHabit(HabitType.BUILD, "Call family", "🏠", "green", familyStart, listOf(Goal(familyStart, GoalPeriod.MONTH, 4)), family),
            SampleHabit(
                HabitType.BUILD, "Study", "🎓", "purple", studyStart,
                listOf(Goal(studyStart, GoalPeriod.WEEK, 2), Goal.everyDay(studySwitch)), study,
            ),
            SampleHabit(
                type = HabitType.QUIT, name = "Soda", emoji = "🥤", colorKey = "red",
                createdOn = today.minusDays(75),
                cleanSince = today.minusDays(75).atTime(9, 0),
                slips = listOf(
                    today.minusDays(60).atTime(15, 30) to "Hot day",
                    today.minusDays(41).atTime(20, 10) to "Party",
                    today.minusDays(18).atTime(13, 45) to null,
                ),
            ),
            SampleHabit(
                type = HabitType.QUIT, name = "Late-night scrolling", emoji = "📱", colorKey = "slate",
                createdOn = today.minusDays(30),
                cleanSince = today.minusDays(30).atTime(23, 0),
                slips = listOf(
                    today.minusDays(12).atTime(0, 20) to "Couldn't sleep",
                    today.minusDays(12).atTime(23, 40) to null,
                ),
            ),
        )
    }

    /** Adds [habits] after the existing ones. Returns how many were added. */
    suspend fun write(database: AppDatabase, habits: List<SampleHabit>, zone: ZoneId): Int {
        val habitDao = database.habitDao()
        val completionDao = database.completionDao()
        val slipDao = database.slipDao()
        var sortOrder = habitDao.maxSortOrder()
        for (sample in habits) {
            val id = habitDao.insertHabit(
                HabitEntity(
                    type = sample.type,
                    name = sample.name,
                    emoji = sample.emoji,
                    colorKey = sample.colorKey,
                    sortOrder = ++sortOrder,
                    createdAt = sample.createdOn.atTime(LocalTime.of(8, 0)).atZone(zone).toInstant(),
                    archivedAt = null,
                    cleanSince = sample.cleanSince?.atZone(zone)?.toInstant(),
                    cleanSinceZone = sample.cleanSince?.let { zone.id },
                ),
            )
            habitDao.insertGoals(sample.goals.map { HabitGoalEntity(habitId = id, effectiveFrom = it.effectiveFrom, period = it.period, times = it.times) })
            sample.completions.forEach { completionDao.insert(CompletionEntity(id, it)) }
            sample.slips.forEach { (at, note) ->
                slipDao.insert(SlipEntity(habitId = id, occurredAt = at.atZone(zone).toInstant(), zoneId = zone.id, note = note))
            }
        }
        return habits.size
    }

    /** Builds the sample habits for today and adds them. */
    suspend fun fill(database: AppDatabase, now: Instant, zone: ZoneId, firstDayOfWeek: DayOfWeek): Int =
        write(database, build(now.atZone(zone).toLocalDate(), firstDayOfWeek), zone)

    private const val SEED = 20261128L

    private fun days(from: LocalDate, to: LocalDate): List<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()

    /** The days from [from] to [to], grouped by week. */
    private fun weeks(from: LocalDate, to: LocalDate, firstDayOfWeek: DayOfWeek): List<List<LocalDate>> =
        days(from, to).groupBy { calendarPeriod(it, GoalPeriod.WEEK, firstDayOfWeek).start }.values.toList()
}
