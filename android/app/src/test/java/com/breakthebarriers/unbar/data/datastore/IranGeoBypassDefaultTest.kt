package com.breakthebarriers.unbar.data.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IranGeoBypassDefaultTest {
    @Test
    fun freshInstallDefaultsOn() {
        assertTrue(resolveIranGeoBypass(stored = null, hasExistingSettings = false))
    }

    @Test
    fun existingInstallWithoutStoredChoiceKeepsImplicitOff() {
        assertFalse(resolveIranGeoBypass(stored = null, hasExistingSettings = true))
    }

    @Test
    fun explicitStoredChoiceAlwaysWins() {
        assertTrue(resolveIranGeoBypass(stored = true, hasExistingSettings = true))
        assertFalse(resolveIranGeoBypass(stored = false, hasExistingSettings = false))
    }

    @Test
    fun automaticSharePasswordRevisionAloneIsNotExistingSettings() {
        assertFalse(
            hasExistingSettings(setOf(longPreferencesKey("share_password_rev")))
        )
        assertTrue(
            hasExistingSettings(
                setOf(
                    longPreferencesKey("share_password_rev"),
                    booleanPreferencesKey("tcp_mode")
                )
            )
        )
    }
}
