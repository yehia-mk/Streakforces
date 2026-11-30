package com.streakforces.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.navigation.StreakforcesNavHost
import com.streakforces.app.ui.theme.StreakforcesTheme
import com.streakforces.app.ui.theme.syncSystemNightMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as StreakforcesApp).container
        setContent {
            val settings by container.settings.collectAsStateWithLifecycle()
            // The settings are read when the app starts; until then (a few milliseconds) draw
            // nothing, so the screen never flashes in the wrong theme.
            val theme = settings?.theme ?: return@setContent
            val darkTheme = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // So the splash matches the app's theme on the next start (Android 12+).
            LaunchedEffect(theme) { syncSystemNightMode(applicationContext, theme) }
            // Status and navigation bar icons follow the app's theme, not only the phone's.
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                onDispose {}
            }
            StreakforcesTheme(darkTheme = darkTheme) {
                StreakforcesNavHost(container = container)
            }
        }
    }

    private companion object {
        // The same scrims enableEdgeToEdge() uses by default (only drawn with 3-button navigation).
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
