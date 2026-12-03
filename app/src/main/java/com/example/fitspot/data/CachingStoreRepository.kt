package com.example.fitspot.data

import com.example.fitspot.models.Store
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToLong

/**
 * Wraps a [StoreRepository] with a small in-memory cache so repeating a search from
 * (almost) the same spot doesn't redo the work.
 *
 *  - Positions are rounded to 3 decimals (about 110 m), so tiny GPS jitter still hits the cache.
 *  - Entries expire after [ttlMs], so stock information doesn't go stale.
 *  - At most [maxEntries] positions are kept; the least recently used is dropped first.
 */
class CachingStoreRepository(
    private val delegate: StoreRepository,
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val now: () -> Long = System::currentTimeMillis
) : StoreRepository {

    private data class Key(val lat: Long, val lng: Long)
    private class Entry(val stores: List<Store>, val storedAtMs: Long)

    private val mutex = Mutex()
    private val cache = object : LinkedHashMap<Key, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?): Boolean =
            size > maxEntries
    }

    override suspend fun nearbyStores(latitude: Double, longitude: Double): List<Store> {
        val key = Key((latitude * 1000).roundToLong(), (longitude * 1000).roundToLong())

        mutex.withLock {
            cache[key]?.let { entry ->
                if (now() - entry.storedAtMs < ttlMs) return entry.stores
            }
        }

        val fresh = delegate.nearbyStores(latitude, longitude)
        mutex.withLock { cache[key] = Entry(fresh, now()) }
        return fresh
    }

    companion object {
        const val DEFAULT_TTL_MS = 5 * 60 * 1000L
        const val DEFAULT_MAX_ENTRIES = 8
    }
}
