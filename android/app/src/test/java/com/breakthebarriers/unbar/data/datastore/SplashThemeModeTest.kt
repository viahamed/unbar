package com.breakthebarriers.unbar.data.datastore

import android.app.UiModeManager
import androidx.appcompat.app.AppCompatDelegate
import com.breakthebarriers.unbar.model.AppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The splash is drawn by Android before app code runs, so the
 * stored Light/Dark/System choice must be registered with the
 * system (Android 12+: UiModeManager per-app night mode, persisted
 * by Android; below: AppCompatDelegate) with exactly this mapping.
 * Forced Dark on a light phone and forced Light on a dark phone
 * are the cases that used to flash the phone theme first.
 */
class SplashThemeModeTest {
    @Test
    fun applicationNightModeMapping() {
        assertEquals(
            UiModeManager.MODE_NIGHT_AUTO,
            SettingsRepository.applicationNightModeFor(AppThemeMode.SYSTEM)
        )
        assertEquals(
            UiModeManager.MODE_NIGHT_NO,
            SettingsRepository.applicationNightModeFor(AppThemeMode.LIGHT)
        )
        assertEquals(
            UiModeManager.MODE_NIGHT_YES,
            SettingsRepository.applicationNightModeFor(AppThemeMode.DARK)
        )
    }

    @Test
    fun appCompatNightModeMapping() {
        assertEquals(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            SettingsRepository.appCompatNightModeFor(AppThemeMode.SYSTEM)
        )
        assertEquals(
            AppCompatDelegate.MODE_NIGHT_NO,
            SettingsRepository.appCompatNightModeFor(AppThemeMode.LIGHT)
        )
        assertEquals(
            AppCompatDelegate.MODE_NIGHT_YES,
            SettingsRepository.appCompatNightModeFor(AppThemeMode.DARK)
        )
    }
}
