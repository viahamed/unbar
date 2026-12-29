package com.breakthebarriers.unbar.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fresh-install Share connection default (Hamed, 2026-12-29):
 * OFF, so nothing is shared until the user turns it on. This is
 * a read-time default in SettingsRepository too
 * (share_enabled ?: false); a stored choice always wins and is
 * never rewritten. The password requirement stays ON.
 */
class ShareConnectionDefaultsTest {

    @Test
    fun freshInstallShareConnectionOff() {
        val settings = AppSettings()
        assertFalse(settings.shareEnabled)
        assertTrue(settings.shareRequireAuth)
    }
}
