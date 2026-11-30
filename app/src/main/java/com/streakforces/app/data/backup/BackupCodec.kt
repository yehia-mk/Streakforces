package com.streakforces.app.data.backup

import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.Habit
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.Slip
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.domain.time.zoneIdOrUtc
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate

/** Everything a backup file holds. */
data class BackupData(
    val exportedAt: Instant,
    val appVersion: String,
    val settings: AppSettings,
    /** All habits, archived ones included, with their whole history. */
    val habits: List<HabitWithHistory>,
)

/** The result of reading a backup file. A failed read never changes any data. */
sealed interface BackupReadResult {
    data class Ok(val data: BackupData) : BackupReadResult

    /** Not a Streakforces backup, damaged, or with data the app can't use. */
    data object Broken : BackupReadResult

    /** Made by a newer app version, in a format this version doesn't know. */
    data object Newer : BackupReadResult
}

/**
 * Turns [BackupData] into the backup file's JSON text and back.
 *
 * The format is versioned ([FORMAT_VERSION]). Dates are written as `2026-11-29`, moments as UTC
 * (`2026-11-29T08:30:00Z`), so the file is easy to read. Reading checks the whole file first:
 * anything unexpected rejects the file as a whole, so a bad file can never half-replace data.
 */
object BackupCodec {
    /** Bump this (and keep reading the older versions) whenever the file's structure changes. */
    const val FORMAT_VERSION = 1
    const val APP_NAME = "Streakforces"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        // Fields added later within the same format version are skipped, not rejected.
        ignoreUnknownKeys = true
    }

    fun encode(data: BackupData): String = json.encodeToString(BackupFile.serializer(), data.toFile())

    fun decode(text: String): BackupReadResult {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return BackupReadResult.Broken

        val app = (root["app"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val version = (root["formatVersion"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (app != APP_NAME || version == null || version < 1) return BackupReadResult.Broken
        if (version > FORMAT_VERSION) return BackupReadResult.Newer

        return try {
            BackupReadResult.Ok(json.decodeFromJsonElement(BackupFile.serializer(), root).toData())
        } catch (_: SerializationException) {
            BackupReadResult.Broken
        } catch (_: IllegalArgumentException) {
            BackupReadResult.Broken
        } catch (_: DateTimeException) {
            BackupReadResult.Broken
        }
    }
}

// ---- The file's structure (format version 1) ----

@Serializable
private class BackupFile(
    val app: String,
    val formatVersion: Int,
    val appVersion: String = "",
    val exportedAt: String,
    val settings: SettingsJson = SettingsJson(),
    val habits: List<HabitJson>,
)

@Serializable
private class SettingsJson(
    val theme: String = ThemeMode.SYSTEM.name,
    /** null = follow the phone's region. */
    val firstDayOfWeek: String? = null,
)

@Serializable
private class HabitJson(
    val id: Long,
    val type: String,
    val name: String,
    val emoji: String? = null,
    val color: String,
    val sortOrder: Int,
    val createdAt: String,
    val archivedAt: String? = null,
    val cleanSince: String? = null,
    val cleanSinceZone: String? = null,
    val goals: List<GoalJson> = emptyList(),
    val completions: List<String> = emptyList(),
    val slips: List<SlipJson> = emptyList(),
)

@Serializable
private class GoalJson(val from: String, val period: String, val times: Int)

@Serializable
private class SlipJson(val id: Long, val at: String, val zone: String, val note: String? = null)

// ---- Writing ----

private fun BackupData.toFile() = BackupFile(
    app = BackupCodec.APP_NAME,
    formatVersion = BackupCodec.FORMAT_VERSION,
    appVersion = appVersion,
    exportedAt = exportedAt.toString(),
    settings = SettingsJson(theme = settings.theme.name, firstDayOfWeek = settings.firstDayOfWeek?.name),
    habits = habits.map { it.toJson() },
)

private fun HabitWithHistory.toJson() = HabitJson(
    id = habit.id,
    type = habit.type.name,
    name = habit.name,
    emoji = habit.emoji,
    color = habit.colorKey,
    sortOrder = habit.sortOrder,
    createdAt = habit.createdAt.toString(),
    archivedAt = habit.archivedAt?.toString(),
    cleanSince = habit.cleanSince?.toString(),
    cleanSinceZone = habit.cleanSinceZone,
    goals = goals.sortedBy { it.effectiveFrom }.map { GoalJson(it.effectiveFrom.toString(), it.period.name, it.times) },
    completions = completions.sorted().map { it.toString() },
    slips = slips.sortedBy { it.occurredAt }.map { SlipJson(it.id, it.occurredAt.toString(), it.zone.id, it.note) },
)

// ---- Reading and checking (any failed check throws, which rejects the whole file) ----

private fun BackupFile.toData(): BackupData {
    val habits = habits.map { it.toDomain() }
    require(habits.map { it.habit.id }.toSet().size == habits.size) { "duplicate habit IDs" }
    val slipIds = habits.flatMap { item -> item.slips.map { it.id } }
    require(slipIds.toSet().size == slipIds.size) { "duplicate slip IDs" }
    return BackupData(
        exportedAt = Instant.parse(exportedAt),
        appVersion = appVersion,
        settings = settings.toDomain(),
        habits = habits,
    )
}

private fun SettingsJson.toDomain(): AppSettings {
    val day = firstDayOfWeek?.let { name ->
        requireNotNull(AppSettings.FIRST_DAY_CHOICES.firstOrNull { it.name == name }) { "week can't start on $name" }
    }
    return AppSettings(theme = enumOf<ThemeMode>(theme), firstDayOfWeek = day)
}

private fun HabitJson.toDomain(): HabitWithHistory {
    require(id > 0) { "habit ID $id" }
    require(name.isNotBlank()) { "habit $id has no name" }
    require(color.isNotBlank()) { "habit $id has no color" }
    val type = enumOf<HabitType>(type)
    val habit = Habit(
        id = id,
        type = type,
        name = name,
        emoji = emoji?.takeIf { it.isNotBlank() },
        colorKey = color,
        sortOrder = sortOrder,
        createdAt = Instant.parse(createdAt),
        archivedAt = archivedAt?.let(Instant::parse),
        cleanSince = cleanSince?.let(Instant::parse),
        cleanSinceZone = cleanSinceZone,
    )
    val goals = goals.map { Goal(LocalDate.parse(it.from), enumOf<GoalPeriod>(it.period), it.times) }
        .sortedBy { it.effectiveFrom }
    val dates = completions.map(LocalDate::parse)
    val slips = slips.map {
        require(it.id > 0) { "slip ID ${it.id}" }
        require(it.zone.isNotBlank()) { "slip ${it.id} has no time zone" }
        // A zone this phone doesn't know (e.g. from a newer phone) falls back to UTC, like stored ones.
        Slip(id = it.id, occurredAt = Instant.parse(it.at), zone = zoneIdOrUtc(it.zone), note = it.note)
    }.sortedBy { it.occurredAt }
    require(dates.toSet().size == dates.size) { "habit $id has a day checked off twice" }

    when (type) {
        HabitType.BUILD -> {
            require(goals.isNotEmpty()) { "Build habit $id has no goal" }
            require(goals.map { it.effectiveFrom }.toSet().size == goals.size) { "habit $id has two goals on one day" }
            require(goals.all { it.times in Goal.timesRange(it.period) }) { "habit $id has a goal out of range" }
            require(habit.cleanSince == null && habit.cleanSinceZone == null && slips.isEmpty()) {
                "Build habit $id has Quit data"
            }
        }
        HabitType.QUIT -> {
            val start = requireNotNull(habit.cleanSince) { "Quit habit $id has no start" }
            require(!habit.cleanSinceZone.isNullOrBlank()) { "Quit habit $id has no time zone" }
            require(goals.isEmpty() && dates.isEmpty()) { "Quit habit $id has Build data" }
            require(slips.all { it.occurredAt >= start }) { "Quit habit $id has a slip before its start" }
        }
    }
    return HabitWithHistory(habit = habit, goals = goals, completions = dates.toSet(), slips = slips)
}

private inline fun <reified E : Enum<E>> enumOf(name: String): E =
    requireNotNull(enumValues<E>().firstOrNull { it.name == name }) { "unknown ${E::class.simpleName} $name" }
