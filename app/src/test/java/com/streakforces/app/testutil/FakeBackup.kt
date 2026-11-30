package com.streakforces.app.testutil

import com.streakforces.app.data.backup.BackupFiles
import com.streakforces.app.data.backup.BackupStore
import com.streakforces.app.data.settings.SettingsRepository
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.HabitWithHistory
import com.streakforces.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.time.DayOfWeek

/** In-memory settings. */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val current = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = current

    override suspend fun setTheme(theme: ThemeMode) = current.update { it.copy(theme = theme) }

    override suspend fun setFirstDayOfWeek(day: DayOfWeek) {
        require(day in AppSettings.FIRST_DAY_CHOICES)
        current.update { it.copy(firstDayOfWeek = day) }
    }

    override suspend fun replaceAll(settings: AppSettings) {
        current.value = settings
    }
}

/** Reads and replaces the habits held by a [FakeHabitRepository], so screens see the change live. */
class FakeBackupStore(private val repository: FakeHabitRepository) : BackupStore {
    var failNextReplace = false

    override suspend fun readAll(): List<HabitWithHistory> = repository.items.value.sortedBy { it.habit.sortOrder }

    override suspend fun replaceAll(habits: List<HabitWithHistory>) {
        if (failNextReplace) {
            failNextReplace = false
            throw IllegalStateException("database is full")
        }
        repository.items.value = habits
    }
}

/** Files kept in a map from URI to text. */
class FakeBackupFiles : BackupFiles {
    val files = mutableMapOf<String, String>()
    var failWrites = false
    var failReads = false

    override suspend fun write(uri: String, text: String) {
        if (failWrites) throw IOException("disk full")
        files[uri] = text
    }

    override suspend fun read(uri: String): String {
        if (failReads) throw SecurityException("no permission")
        return files[uri] ?: throw IOException("no such file")
    }
}
