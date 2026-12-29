package com.breakthebarriers.unbar.data.tunnel

import com.breakthebarriers.unbar.data.datastore.RememberedResolver
import com.breakthebarriers.unbar.data.datastore.ResolverHealthStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The in-memory pool cache expires: 24h after load/merge, or
 * when its oldest entry hits the 7-day staleness line.
 */
class PoolCacheExpiryTest {

    private val dayMs = 24L * 60L * 60L * 1000L
    private val nowMs = 100L * dayMs

    private fun entry(checkedAtMs: Long) =
        RememberedResolver(addr = "203.0.113.1", rttMs = 10, checkedAtMs = checkedAtMs)

    @Test
    fun emptyPoolHasNoCache() {
        assertEquals(0L, poolCacheExpiryMs(emptyList(), nowMs))
    }

    @Test
    fun freshPoolExpiresAfterOneDay() {
        assertEquals(
            nowMs + dayMs,
            poolCacheExpiryMs(listOf(entry(nowMs), entry(nowMs - dayMs)), nowMs)
        )
    }

    @Test
    fun oldEntryCutsExpiryShort() {
        val checkedAtMs = nowMs - 6L * dayMs
        assertEquals(
            checkedAtMs + ResolverHealthStore.STALE_AFTER_MS,
            poolCacheExpiryMs(listOf(entry(nowMs), entry(checkedAtMs)), nowMs)
        )
    }

    @Test
    fun poolTrimmedToCapBestFirst() {
        val many = (1..1902).map {
            RememberedResolver(addr = "203.0.113.$it", rttMs = it, checkedAtMs = nowMs)
        }
        val trimmed = ResolverHealthStore.trimPool(many.reversed())
        assertEquals(ResolverHealthStore.MAX_POOL_ENTRIES, trimmed.size)
        assertEquals(1, trimmed.first().rttMs)
        assertEquals(ResolverHealthStore.MAX_POOL_ENTRIES, trimmed.last().rttMs)
    }

    @Test
    fun uncheckedEntryExpiresAtOnce() {
        assertEquals(nowMs, poolCacheExpiryMs(listOf(entry(0L)), nowMs))
    }
}
