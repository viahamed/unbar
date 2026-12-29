package com.breakthebarriers.unbar.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fresh-install Psiphon defaults (Hamed, 2026-12-29): the switch
 * is OFF, but Show on Home is ON, so the Psiphon row is visible
 * in the Home connection card and one tap away. These are
 * read-time defaults in SettingsRepository too
 * (psiphon_enabled ?: false, psiphon_show_on_home ?: true);
 * a stored choice always wins and is never rewritten.
 */
class PsiphonDefaultsTest {

    @Test
    fun freshInstallPsiphonOffButShownOnHome() {
        val settings = AppSettings()
        assertFalse(settings.psiphonEnabled)
        assertTrue(settings.psiphonShowOnHome)
    }
}
