package com.breakthebarriers.unbar.tunnel

/**
 * Folds the bridge's "splice_f EAGAIN" warnings (one per
 * second per stalled upload) into a count and the longest stall, so the
 * log keeps one summary line per 20s tick instead of dozens of lines.
 */
object HevStallCounter {
    private val stalledRe = Regex("stalled_ms=(\\d+)")
    private var count = 0
    private var maxStalledMs = 0L

    @Synchronized
    fun record(message: String) {
        count++
        val ms = stalledRe.find(message)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        if (ms > maxStalledMs) maxStalledMs = ms
    }

 /** Clears leftovers from a previous run so the first
 * summary after a restart counts only this run's stalls. */
    @Synchronized
    fun reset() {
        count = 0
        maxStalledMs = 0L
    }

 /** Returns "N (max Xms)" and resets, or null when nothing was seen. */
    @Synchronized
    fun drain(): String? {
        if (count == 0) return null
        val out = "$count (max ${maxStalledMs}ms)"
        count = 0
        maxStalledMs = 0L
        return out
    }
}
