package com.streakforces.app.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.streakforces.app.BuildConfig
import com.streakforces.app.data.backup.BackupFiles
import com.streakforces.app.data.backup.BackupManager
import com.streakforces.app.data.backup.ContentResolverBackupFiles
import com.streakforces.app.data.backup.RoomBackupStore
import com.streakforces.app.data.db.AppDatabase
import com.streakforces.app.data.repository.HabitRepository
import com.streakforces.app.data.repository.RoomHabitRepository
import com.streakforces.app.data.settings.DataStoreSettingsRepository
import com.streakforces.app.data.settings.SettingsRepository
import com.streakforces.app.data.time.systemTimeChanges
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.time.SystemTimeSource
import com.streakforces.app.domain.time.TimeSource
import com.streakforces.app.domain.time.regionalFirstDayOfWeek
import com.streakforces.app.domain.time.todayFlow
import com.streakforces.app.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/** Creates and holds the app's shared objects (manual dependency injection). */
class AppContainer(
    context: Context,
    val timeSource: TimeSource = SystemTimeSource,
) {
    private val appContext = context.applicationContext

    /** Lives as long as the app; used to keep the settings loaded. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val habitRepository: HabitRepository by lazy {
        RoomHabitRepository(database.habitDao(), database.completionDao(), database.slipDao(), timeSource)
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(
                produceFile = { appContext.preferencesDataStoreFile(DataStoreSettingsRepository.FILE_NAME) },
            ),
        )
    }

    /**
     * The settings, read once when the app starts and kept up to date. Null only for the moment
     * before the first read finishes, so the first screen is drawn with the right theme.
     */
    val settings: StateFlow<AppSettings?> by lazy {
        settingsRepository.settings.stateIn(appScope, SharingStarted.Eagerly, null)
    }

    /** Today's date, updated live at midnight and on clock/time-zone changes. */
    val today: Flow<LocalDate> by lazy { todayFlow(timeSource, systemTimeChanges(appContext)) }

    /**
     * The current time, re-read whenever [today] changes (midnight, clock/time-zone changes) and
     * when a screen starts watching. Clean counters show whole days, so nothing needs it more often.
     */
    val now: Flow<ZonedDateTime> by lazy { today.map { timeSource.now().atZone(timeSource.zone()) } }

    /**
     * The week's first day: the owner's choice in Settings, or the phone region's day until one
     * is picked (SPEC.md rule 9). Every screen reads it from here, so a change regroups them all.
     */
    val firstDayOfWeek: Flow<DayOfWeek> by lazy {
        settings.filterNotNull()
            .map { it.effectiveFirstDayOfWeek(regionalFirstDayOfWeek()) }
            .distinctUntilChanged()
    }

    val backupManager: BackupManager by lazy {
        BackupManager(RoomBackupStore(database.backupDao()), settingsRepository, timeSource, BuildConfig.VERSION_NAME)
    }

    val backupFiles: BackupFiles by lazy { ContentResolverBackupFiles(appContext) }

    /** Keeps the home-screen widgets in step with the app's data and settings (M9). */
    fun startWidgetRefresher() = WidgetRefresher(appContext, database, settings, today).start(appScope)

    /** The app's version name, e.g. "0.9.0" (Settings → About). */
    val appVersion: String = BuildConfig.VERSION_NAME
}
