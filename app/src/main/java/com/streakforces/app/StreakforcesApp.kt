package com.streakforces.app

import android.app.Application
import com.streakforces.app.di.AppContainer

class StreakforcesApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Start reading the settings now, so the theme is known before the first screen is drawn.
        container.settings
        container.startWidgetRefresher()
    }
}
