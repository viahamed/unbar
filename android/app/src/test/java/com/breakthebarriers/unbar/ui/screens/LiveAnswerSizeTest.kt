package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.data.tunnel.CoreTunnelBridge
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveAnswerSizeTest {
    private fun path(
        proven: Int,
        verified: Boolean = true,
        suspended: Boolean = false
    ) = CoreTunnelBridge.SoarPathStat(
        verified = verified,
        suspended = suspended,
        answerLimit = proven
    )

    @Test
    fun showsLargestProvenVerifiedNonSuspendedPath() {
        assertEquals(
            848,
            liveAnswerLimit(
                listOf(
                    path(512),
                    path(848),
                    path(1232, suspended = true),
                    path(1232, verified = false)
                )
            )
        )
    }

    @Test
    fun staysOnInitialProvenSizeUntilLargerIsProven() {
        assertEquals(512, liveAnswerLimit(listOf(path(512), path(512))))
    }

    @Test
    fun disconnectedOrUnverifiedShowsNothing() {
        assertEquals(0, liveAnswerLimit(emptyList()))
        assertEquals(0, liveAnswerLimit(listOf(path(512, verified = false))))
        assertEquals(0, liveAnswerLimit(listOf(path(512, suspended = true))))
    }

    @Test
    fun refreshIntervalIsBatteryFriendly10Seconds() {
        // The note additionally only runs while connected and the
        // Settings destination is RESUMED (repeatOnLifecycle in
        // LiveAnswerSizeNote), so this cadence never applies in the
        // background, on another screen, or while disconnected.
        assertEquals(10_000L, LIVE_ANSWER_SIZE_REFRESH_MS)
    }
}
