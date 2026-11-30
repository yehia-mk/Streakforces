package com.streakforces.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.DayOfWeek

/** The owner's choices in Settings (theme, first day of the week). */
interface SettingsRepository {
    /** The current settings, live. */
    val settings: Flow<AppSettings>

    suspend fun setTheme(theme: ThemeMode)

    suspend fun setFirstDayOfWeek(day: DayOfWeek)

    /** Replaces every setting at once (used by Import). */
    suspend fun replaceAll(settings: AppSettings)
}

/** Settings stored with Jetpack DataStore (Preferences), as names so they survive app updates. */
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        // An unreadable settings file must never stop the app: use the defaults instead.
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { AppSettings.fromStored(it[THEME], it[FIRST_DAY_OF_WEEK]) }
        .distinctUntilChanged()

    override suspend fun setTheme(theme: ThemeMode) {
        dataStore.edit { it[THEME] = theme.name }
    }

    override suspend fun setFirstDayOfWeek(day: DayOfWeek) {
        require(day in AppSettings.FIRST_DAY_CHOICES) { "$day can't start the week" }
        dataStore.edit { it[FIRST_DAY_OF_WEEK] = day.name }
    }

    override suspend fun replaceAll(settings: AppSettings) {
        dataStore.edit {
            it[THEME] = settings.theme.name
            val day = settings.firstDayOfWeek
            if (day == null) it.remove(FIRST_DAY_OF_WEEK) else it[FIRST_DAY_OF_WEEK] = day.name
        }
    }

    companion object {
        /** The settings file's name (in the app's private storage). */
        const val FILE_NAME = "settings"

        private val THEME = stringPreferencesKey("theme")
        private val FIRST_DAY_OF_WEEK = stringPreferencesKey("first_day_of_week")
    }
}
