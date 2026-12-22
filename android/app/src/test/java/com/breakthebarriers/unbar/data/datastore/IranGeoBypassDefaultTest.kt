package com.breakthebarriers.unbar.data.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IranGeoBypassDefaultTest {
    @Test
    fun noStoredChoiceReadsDefaultOn() {
        assertTrue(resolveIranGeoBypass(stored = null, legacyInstallDefaultOff = false))
    }

    @Test
    fun legacyInstallWithoutStoredChoiceKeepsImplicitOff() {
        assertFalse(resolveIranGeoBypass(stored = null, legacyInstallDefaultOff = true))
    }

    @Test
    fun explicitStoredChoiceAlwaysWins() {
        assertTrue(resolveIranGeoBypass(stored = true, legacyInstallDefaultOff = true))
        assertFalse(resolveIranGeoBypass(stored = false, legacyInstallDefaultOff = false))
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
