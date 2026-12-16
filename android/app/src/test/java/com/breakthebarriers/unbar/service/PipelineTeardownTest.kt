package com.breakthebarriers.unbar.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineTeardownTest {

    @Test
    fun cleanStartOwnerZeroIsComplete() {
        // Regression (1.0.6-beta2): previous pipeline owner and TUN
        // owner are both 0 on a clean start; teardown must complete
        // instead of aborting every VPN/SOCKS connect as "previous
        // tunnel is still stopping".
        val bound = PipelineTeardown.bound(
            owner = 0L,
            engageGeneration = 1L,
            explicitBound = null
        )
        assertEquals(1L, bound)
        assertFalse(PipelineTeardown.isStale(0L, bound))
        assertTrue(
            PipelineTeardown.isComplete(
                hevStopped = true,
                goStopped = true,
                tunOwner = 0L,
                bound = bound
            )
        )
    }

    @Test
    fun orphanOwnersOlderThanBoundAreStale() {
        // Service restart / wedged earlier generation: resource
        // owners differ from the pipeline owner (0) but are older
        // than the new attempt, so they must be stopped first.
        val bound = PipelineTeardown.bound(
            owner = 0L,
            engageGeneration = 9L,
            explicitBound = null
        )
        assertTrue(PipelineTeardown.isStale(4L, bound))
        assertTrue(PipelineTeardown.isStale(8L, bound))
        assertFalse(
            PipelineTeardown.isComplete(
                hevStopped = true,
                goStopped = true,
                tunOwner = 4L,
                bound = bound
            )
        )
    }

    @Test
    fun freshOwnersAtOrAfterBoundAreNeverStale() {
        // A late disconnect teardown (bound = disconnect
        // generation) must not stop a reconnect that already
        // claimed resources with a newer generation.
        val bound = PipelineTeardown.bound(
            owner = 3L,
            engageGeneration = null,
            explicitBound = 5L
        )
        assertEquals(5L, bound)
        assertTrue(PipelineTeardown.isStale(3L, bound))
        assertFalse(PipelineTeardown.isStale(5L, bound))
        assertFalse(PipelineTeardown.isStale(6L, bound))
        assertTrue(PipelineTeardown.isCleared(6L, bound))
    }

    @Test
    fun claimedGenerationTeardownCoversItselfAndOlderOrphans() {
        val bound = PipelineTeardown.bound(
            owner = 7L,
            engageGeneration = 7L,
            explicitBound = null
        )
        assertEquals(8L, bound)
        assertTrue(PipelineTeardown.isStale(7L, bound))
        assertTrue(PipelineTeardown.isStale(2L, bound))
        assertFalse(PipelineTeardown.isStale(8L, bound))
    }

    @Test
    fun wedgedStopsKeepTeardownIncomplete() {
        val bound = 8L
        assertFalse(
            PipelineTeardown.isComplete(
                hevStopped = false,
                goStopped = true,
                tunOwner = 0L,
                bound = bound
            )
        )
        assertFalse(
            PipelineTeardown.isComplete(
                hevStopped = true,
                goStopped = false,
                tunOwner = 0L,
                bound = bound
            )
        )
    }
}
