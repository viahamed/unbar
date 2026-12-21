package com.breakthebarriers.unbar.service

/**
 * Pure ownership arithmetic for pipeline teardown, split out of
 * [UnbarVpnService] so the clean-start regression is unit-testable
 * without Android: on a clean start the previous pipeline owner
 * and the TUN owner are both 0, and the old completion test
 * `tunOwner != owner` compared 0 != 0, so every connect aborted
 * with "Previous tunnel is still stopping".
 *
 * Generations are monotonic. A resource owned by a generation
 * older than the bound is stale and must be stopped; a resource
 * owned at or after the bound belongs to a fresher session and
 * must never be touched by this teardown.
 */
internal object PipelineTeardown {

    /** Exclusive stale bound for one teardown. */
    fun bound(owner: Long, engageGeneration: Long?, explicitBound: Long?): Long =
        explicitBound ?: maxOf(owner + 1, engageGeneration ?: 0L)

    /** True when [resourceOwner] is a stale generation to stop. */
    fun isStale(resourceOwner: Long, bound: Long): Boolean =
        resourceOwner in 1 until bound

    /** True when no stale resource remains: unowned, or fresh. */
    fun isCleared(resourceOwner: Long, bound: Long): Boolean =
        resourceOwner == 0L || resourceOwner >= bound

    /** Teardown is complete only once every stale resource stopped. */
    fun isComplete(
        hevStopped: Boolean,
        goStopped: Boolean,
        tunOwner: Long,
        bound: Long
    ): Boolean = hevStopped && goStopped && isCleared(tunOwner, bound)
}
