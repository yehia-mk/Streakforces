package com.streakforces.app.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.streakforces.app.domain.model.ThemeMode

/**
 * Tells Android 12+ which theme the app uses. Android remembers it, so the start-up splash and
 * the window behind the app match the app's Theme choice from the next start on. The app itself
 * is still themed in Compose (see MainActivity). Android 10–11 have no such setting, so there
 * the splash keeps following the phone.
 */
fun syncSystemNightMode(context: Context, theme: ThemeMode) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val manager = context.getSystemService(UiModeManager::class.java) ?: return
    manager.setApplicationNightMode(systemNightModeFor(theme))
}

/** The app's Theme choice as Android's night mode: System default = follow the phone. */
fun systemNightModeFor(theme: ThemeMode): Int = when (theme) {
    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
}
