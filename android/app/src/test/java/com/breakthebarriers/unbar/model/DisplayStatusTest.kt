package com.breakthebarriers.unbar.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Psiphon pending (enabled, not connected) outranks
 * Protected/Proxy-ready: traffic is held fail-closed, so the
 * pill reads Connecting, then Blocked after 30s — never
 * Protected while nothing can flow.
 */
class DisplayStatusTest {

    private fun healthy(psiphonPendingMs: Long = 0L) = TunnelStats(
        serverEverAuth = true,
        serverSilentMs = 0L,
        psiphonEnabled = true,
        psiphonConnected = false,
        psiphonPendingMs = psiphonPendingMs
    )

    @Test
    fun psiphonPendingIsConnectingNotProtected() {
        val tracker = DisplayStatusTracker()
        assertEquals(
            DisplayStatus.CONNECTING,
            tracker.update(TunnelStatus.CONNECTED, healthy(5_000L), false, ConnectionMode.VPN)
        )
        assertEquals(
            DisplayStatus.CONNECTING,
            tracker.update(TunnelStatus.CONNECTED, healthy(5_000L), false, ConnectionMode.SOCKS)
        )
    }

    @Test
    fun psiphonPendingLongIsBlocked() {
        val tracker = DisplayStatusTracker()
        assertEquals(
            DisplayStatus.BLOCKED,
            tracker.update(TunnelStatus.CONNECTED, healthy(30_000L), false, ConnectionMode.VPN)
        )
        assertEquals(
            DisplayStatus.BLOCKED,
            tracker.update(TunnelStatus.CONNECTED, healthy(120_000L), false, ConnectionMode.SOCKS)
        )
    }

    @Test
    fun psiphonConnectedIsProtectedAgain() {
        val tracker = DisplayStatusTracker()
        val stats = healthy(60_000L).copy(psiphonConnected = true, psiphonPendingMs = 0L)
        assertEquals(
            DisplayStatus.PROTECTED,
            tracker.update(TunnelStatus.CONNECTED, stats, false, ConnectionMode.VPN)
        )
        assertEquals(
            DisplayStatus.PROXY_READY,
            tracker.update(TunnelStatus.CONNECTED, stats, false, ConnectionMode.SOCKS)
        )
    }

    @Test
    fun psiphonOffKeepsProtected() {
        val tracker = DisplayStatusTracker()
        val stats = TunnelStats(serverEverAuth = true, serverSilentMs = 0L)
        assertEquals(
            DisplayStatus.PROTECTED,
            tracker.update(TunnelStatus.CONNECTED, stats, false, ConnectionMode.VPN)
        )
    }

    @Test
    fun serverProblemsOutrankPsiphonPending() {
        val tracker = DisplayStatusTracker()
        // Never authenticated for 30s: Blocked (rule 5), not Connecting.
        val unauth = healthy(5_000L).copy(serverEverAuth = false, serverSilentMs = 30_000L)
        assertEquals(
            DisplayStatus.BLOCKED,
            tracker.update(TunnelStatus.CONNECTED, unauth, false, ConnectionMode.VPN)
        )
        // Authenticated but silent 15s: Not answering (rule 6).
        val silent = healthy(5_000L).copy(serverSilentMs = 15_000L)
        assertEquals(
            DisplayStatus.NOT_ANSWERING,
            tracker.update(TunnelStatus.CONNECTED, silent, false, ConnectionMode.VPN)
        )
    }

    @Test
    fun disconnectedOutranksPsiphonPending() {
        val tracker = DisplayStatusTracker()
        assertEquals(
            DisplayStatus.DISCONNECTED,
            tracker.update(TunnelStatus.DISCONNECTED, healthy(60_000L), false, ConnectionMode.VPN)
        )
    }

    @Test
    fun concurrentUpdatesStayConsistent() {
        val tracker = DisplayStatusTracker()
        val silent = TunnelStats(serverEverAuth = true, serverSilentMs = 20_000L)
        assertEquals(
            DisplayStatus.NOT_ANSWERING,
            tracker.update(TunnelStatus.CONNECTED, silent, false, ConnectionMode.VPN, isStatsTick = true)
        )
        val good = TunnelStats(serverEverAuth = true, serverSilentMs = 0L)
        val threads = (1..16).map {
            Thread {
                repeat(50) {
                    tracker.update(
                        TunnelStatus.CONNECTED, good, false, ConnectionMode.VPN,
                        isStatsTick = true
                    )
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        // Two consecutive good ticks happened many times over:
        // the tracker must have left NOT_ANSWERING exactly once
        // and settled on PROTECTED, never torn state.
        assertEquals(DisplayStatus.PROTECTED, tracker.current)
    }
}
