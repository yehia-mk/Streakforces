package com.streakforces.app.data.backup

import com.streakforces.app.data.db.BackupDao
import com.streakforces.app.data.db.CompletionEntity
import com.streakforces.app.data.db.DatabaseSnapshot
import com.streakforces.app.data.db.HabitEntity
import com.streakforces.app.data.db.SlipEntity
import com.streakforces.app.data.repository.toDomain
import com.streakforces.app.data.repository.toEntity
import com.streakforces.app.data.settings.SettingsRepository
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.time.TimeSource
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** All habits with their whole history, read or replaced at once. */
interface BackupStore {
    /** Every habit (archived ones too) with its history, in display order. */
    suspend fun readAll(): List<HabitWithHistory>

    /** Replaces all habits and history in one transaction (all or nothing). */
    suspend fun replaceAll(habits: List<HabitWithHistory>)
}

class RoomBackupStore(private val dao: BackupDao) : BackupStore {
    override suspend fun readAll(): List<HabitWithHistory> {
        val snapshot = dao.snapshot()
        val goals = snapshot.goals.groupBy({ it.habitId }, { it.toDomain() })
        val dates = snapshot.completions.groupBy({ it.habitId }, { it.date })
        val slips = snapshot.slips.groupBy({ it.habitId }, { it.toDomain() })
        return snapshot.habits.map { habit ->
            HabitWithHistory(
                habit = habit.toDomain(),
                goals = goals[habit.id].orEmpty(),
                completions = dates[habit.id].orEmpty().toSet(),
                slips = slips[habit.id].orEmpty(),
            )
        }
    }

    override suspend fun replaceAll(habits: List<HabitWithHistory>) {
        dao.replaceAll(
            DatabaseSnapshot(
                habits = habits.map { item ->
                    val h = item.habit
                    HabitEntity(
                        id = h.id, type = h.type, name = h.name, emoji = h.emoji, colorKey = h.colorKey,
                        sortOrder = h.sortOrder, createdAt = h.createdAt, archivedAt = h.archivedAt,
                        cleanSince = h.cleanSince, cleanSinceZone = h.cleanSinceZone,
                    )
                },
                goals = habits.flatMap { item -> item.goals.map { it.toEntity(item.habit.id) } },
                completions = habits.flatMap { item -> item.completions.sorted().map { CompletionEntity(item.habit.id, it) } },
                slips = habits.flatMap { item ->
                    item.slips.map { SlipEntity(it.id, item.habit.id, it.occurredAt, it.zone.id, it.note) }
                },
            ),
        )
    }
}

/** Reads and writes the text of a file the owner picked with the system's file picker. */
interface BackupFiles {
    /** Throws [java.io.IOException] if the file can't be written. */
    suspend fun write(uri: String, text: String)

    /** Throws [java.io.IOException] if the file can't be read (or is far too big to be a backup). */
    suspend fun read(uri: String): String
}

/** Export and import: the backup file's contents, and replacing all data with one. */
class BackupManager(
    private val store: BackupStore,
    private val settings: SettingsRepository,
    private val timeSource: TimeSource,
    private val appVersion: String,
) {
    /** The whole app's data and settings as backup-file text. */
    suspend fun exportText(): String = BackupCodec.encode(
        BackupData(
            // Milliseconds, like every other moment the app stores.
            exportedAt = timeSource.now().truncatedTo(ChronoUnit.MILLIS),
            appVersion = appVersion,
            settings = settings.settings.first(),
            habits = store.readAll(),
        ),
    )

    /** Checks a backup file's text. Nothing is changed. */
    fun read(text: String): BackupReadResult = BackupCodec.decode(text)

    /** Replaces all habits, history and settings with the backup's. */
    suspend fun import(data: BackupData) {
        store.replaceAll(data.habits)
        settings.replaceAll(data.settings)
    }

    companion object {
        /** The name suggested when saving, e.g. `streakforces-backup-2026-11-29.json`. */
        fun fileName(today: LocalDate): String = "streakforces-backup-$today.json"

        const val MIME_TYPE = "application/json"
    }
}
