package com.breakthebarriers.unbar.data.tunnel

import com.breakthebarriers.unbar.model.TunnelStats
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every Psiphon field is material: a tick where only Psiphon
 * moved must still emit, or Home/Settings keep a stale exit
 * IP/country. The pending duration counts only by bucket.
 */
class StatsChangedMateriallyTest {

    private val base = TunnelStats(
        psiphonEnabled = true,
        psiphonConnected = true,
        psiphonRunning = true,
        psiphonAttempts = 1,
        psiphonRegion = "DE",
        psiphonRegions = listOf("DE", "NL"),
        psiphonExitIp = "203.0.113.7",
        psiphonExitCountry = "DE"
    )

    @Test
    fun identicalIsNotMaterial() {
        assertFalse(statsChangedMaterially(base, base.copy()))
    }

    @Test
    fun everyPsiphonFieldIsMaterial() {
        assertTrue(statsChangedMaterially(base, base.copy(psiphonEnabled = false)))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonConnected = false)))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonRunning = false)))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonAttempts = 2)))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonLastErr = "controller_exit")))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonRegion = "NL")))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonRegions = listOf("NL"))))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonRegionsReported = true)))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonExitIp = "")))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonExitCountry = "NL")))
        assertTrue(statsChangedMaterially(base, base.copy(psiphonPendingAttempts = 1)))
    }

    @Test
    fun pendingMsCountsOnlyByBucket() {
        val pending = base.copy(psiphonConnected = false, psiphonPendingMs = 10_000L)
        assertFalse(
            statsChangedMaterially(pending, pending.copy(psiphonPendingMs = 11_500L))
        )
        assertTrue(
            statsChangedMaterially(pending, pending.copy(psiphonPendingMs = 30_000L))
        )
        val retrying = pending.copy(psiphonPendingMs = 60_000L)
        assertTrue(
            statsChangedMaterially(retrying, retrying.copy(psiphonPendingMs = 180_000L))
        )
    }
}
