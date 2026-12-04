package com.example.fitspot

import com.example.fitspot.data.CachingStoreRepository
import com.example.fitspot.data.StoreRepository
import com.example.fitspot.models.StockStatus
import com.example.fitspot.models.Store
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CachingStoreRepositoryTest {
    private class CountingRepo : StoreRepository {
        var calls = 0
        override suspend fun nearbyStores(latitude: Double, longitude: Double): List<Store> {
            calls++
            return listOf(Store("c$calls", "Call $calls", latitude, longitude, 10f, StockStatus.IN_STOCK))
        }
    }

    private var clock = 0L
    private fun cache(delegate: StoreRepository, ttl: Long = 1_000L, max: Int = 8) =
        CachingStoreRepository(delegate, ttlMs = ttl, maxEntries = max, now = { clock })

    @Test
    fun repeatedSearchFromSameSpot_isServedFromCache() = runTest {
        val delegate = CountingRepo()
        val repo = cache(delegate)

        val first = repo.nearbyStores(39.9990, -83.0120)
        val second = repo.nearbyStores(39.9990, -83.0120)

        assertEquals(1, delegate.calls)
        assertSame(first, second)
    }

    @Test
    fun cachedEntry_expiresAfterTtl() = runTest {
        val delegate = CountingRepo()
        val repo = cache(delegate, ttl = 1_000L)

        repo.nearbyStores(39.999, -83.012)
        clock = 999L
        repo.nearbyStores(39.999, -83.012)
        assertEquals("still fresh", 1, delegate.calls)

        clock = 1_000L
        repo.nearbyStores(39.999, -83.012)
        assertEquals("expired, so refetched", 2, delegate.calls)
    }

    @Test
    fun smallGpsJitter_stillHitsTheCache_butRealMovementDoesNot() = runTest {
        val delegate = CountingRepo()
        val repo = cache(delegate)

        repo.nearbyStores(39.99900, -83.01200)
        repo.nearbyStores(39.99920, -83.01180) // about 25 m away: same cache cell
        assertEquals(1, delegate.calls)

        repo.nearbyStores(40.05000, -82.95000) // several km away
        assertEquals(2, delegate.calls)
    }

    @Test
    fun leastRecentlyUsedPosition_isEvictedWhenCacheIsFull() = runTest {
        val delegate = CountingRepo()
        val repo = cache(delegate, max = 2)

        repo.nearbyStores(10.000, 10.000) // A
        repo.nearbyStores(20.000, 20.000) // B
        repo.nearbyStores(30.000, 30.000) // C evicts A
        assertEquals(3, delegate.calls)

        repo.nearbyStores(30.000, 30.000) // C still cached
        repo.nearbyStores(20.000, 20.000) // B still cached
        assertEquals(3, delegate.calls)

        repo.nearbyStores(10.000, 10.000) // A was evicted
        assertEquals(4, delegate.calls)
    }
}
