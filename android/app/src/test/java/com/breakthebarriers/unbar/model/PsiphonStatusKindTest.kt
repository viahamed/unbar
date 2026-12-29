package com.breakthebarriers.unbar.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Settings Psiphon status: connecting through the backoff (like
 * the Home spinner), retrying after a failed attempt, failed
 * after a long stretch.
 */
class PsiphonStatusKindTest {

    @Test
    fun firstAttemptIsConnecting() {
        assertEquals(
            PsiphonStatusKind.CONNECTING,
            psiphonStatusKind(true, false, true, "", 3_000L, 1)
        )
        // Toggle landed, supervisor not started yet.
        assertEquals(
            PsiphonStatusKind.CONNECTING,
            psiphonStatusKind(true, false, false, "", 0L, 0)
        )
    }

    @Test
    fun backoffAfterFailureIsRetryingNotStopped() {
        assertEquals(
            PsiphonStatusKind.RETRYING,
            psiphonStatusKind(true, false, false, "controller_exit", 8_000L, 1)
        )
        assertEquals(
            PsiphonStatusKind.RETRYING,
            psiphonStatusKind(true, false, true, "", 10_000L, 2)
        )
        assertEquals(
            PsiphonStatusKind.RETRYING,
            psiphonStatusKind(true, false, true, "", 30_000L, 1)
        )
    }

    @Test
    fun longStretchIsFailed() {
        assertEquals(
            PsiphonStatusKind.FAILED,
            psiphonStatusKind(true, false, true, "", 60_000L, 5)
        )
        assertEquals(
            PsiphonStatusKind.FAILED,
            psiphonStatusKind(true, false, false, "controller_exit", 180_000L, 3)
        )
    }

    @Test
    fun noReachableServersIsUnavailableNotEndlessConnecting() {
        // IT, 2026-12-28: every server restricted by Psiphon's
        // rules — say so at once, whatever the stretch length.
        assertEquals(
            PsiphonStatusKind.UNAVAILABLE,
            psiphonStatusKind(true, false, true, "no_candidates", 2_000L, 1)
        )
        assertEquals(
            PsiphonStatusKind.UNAVAILABLE,
            psiphonStatusKind(true, false, false, "no_candidates", 180_000L, 3)
        )
        assertEquals(
            PsiphonStatusKind.UNAVAILABLE,
            psiphonStatusKind(true, false, true, "unreachable", 95_000L, 1)
        )
        // Connected and stopped still win.
        assertEquals(
            PsiphonStatusKind.CONNECTED,
            psiphonStatusKind(true, true, true, "unreachable", 0L, 0)
        )
        assertEquals(
            PsiphonStatusKind.STOPPED,
            psiphonStatusKind(false, false, false, "no_candidates", 0L, 0)
        )
    }

    @Test
    fun connectedAndStopped() {
        assertEquals(
            PsiphonStatusKind.CONNECTED,
            psiphonStatusKind(true, true, true, "", 0L, 0)
        )
        assertEquals(
            PsiphonStatusKind.STOPPED,
            psiphonStatusKind(false, false, false, "", 0L, 0)
        )
    }
}
