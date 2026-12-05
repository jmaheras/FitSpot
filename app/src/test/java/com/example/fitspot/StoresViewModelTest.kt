package com.example.fitspot

import com.example.fitspot.data.GeoPoint
import com.example.fitspot.data.LocationSource
import com.example.fitspot.data.StoreRepository
import com.example.fitspot.models.StockStatus
import com.example.fitspot.models.Store
import com.example.fitspot.viewmodel.StoresError
import com.example.fitspot.viewmodel.StoresViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StoresViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun store(i: Int) = Store("s$i", "Store $i", 0.0, 0.0, i * 100f, StockStatus.IN_STOCK)

    private class FakeRepo(private val stores: List<Store>, private val fail: Boolean = false) : StoreRepository {
        var calls = 0
        override suspend fun nearbyStores(latitude: Double, longitude: Double): List<Store> {
            calls++
            if (fail) error("backend down")
            return stores
        }
    }

    private val here = LocationSource { GeoPoint(39.99, -83.01) }

    @Test
    fun findNearby_loadsStoresAndRemembersUserPosition() = runTest(dispatcher) {
        val repo = FakeRepo(List(3) { store(it) })
        val vm = StoresViewModel(repo)

        vm.findNearby(here)
        advanceUntilIdle()

        val s = vm.uiState.value
        assertEquals(3, s.stores.size)
        assertEquals(39.99, s.userLat!!, 1e-9)
        assertFalse(s.isLoading)
        assertNull(s.error)
    }

    @Test
    fun findNearby_whenGpsHasNoPosition_reportsLocationUnavailable_withoutQueryingStores() = runTest(dispatcher) {
        val repo = FakeRepo(List(3) { store(it) })
        val vm = StoresViewModel(repo)

        vm.findNearby { null }
        advanceUntilIdle()

        assertEquals(StoresError.LOCATION_UNAVAILABLE, vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(0, repo.calls)
    }

    @Test
    fun findNearby_whenGpsNeverAnswers_givesUpAfterTimeout() = runTest(dispatcher) {
        val vm = StoresViewModel(FakeRepo(emptyList()), locationTimeoutMs = 12_000L)

        vm.findNearby { delay(1_000_000); GeoPoint(0.0, 0.0) } // a GPS that never responds
        runCurrent()
        assertTrue("still waiting just after start", vm.uiState.value.isLoading)

        advanceTimeBy(11_000L)
        runCurrent()
        assertTrue("still waiting before the timeout", vm.uiState.value.isLoading)

        advanceTimeBy(1_500L)
        runCurrent()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(StoresError.LOCATION_UNAVAILABLE, vm.uiState.value.error)
    }

    @Test
    fun findNearby_whenLocationLookupThrows_reportsLocationUnavailable() = runTest(dispatcher) {
        val vm = StoresViewModel(FakeRepo(emptyList()))

        vm.findNearby { throw SecurityException("permission revoked") }
        advanceUntilIdle()

        assertEquals(StoresError.LOCATION_UNAVAILABLE, vm.uiState.value.error)
    }

    @Test
    fun findNearby_whenStoreLookupFails_reportsLoadFailed() = runTest(dispatcher) {
        val vm = StoresViewModel(FakeRepo(emptyList(), fail = true))

        vm.findNearby(here)
        advanceUntilIdle()

        assertEquals(StoresError.LOAD_FAILED, vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun findNearby_isIgnoredWhileASearchIsAlreadyRunning() = runTest(dispatcher) {
        val repo = FakeRepo(List(2) { store(it) })
        val vm = StoresViewModel(repo)
        var secondSourceUsed = false

        vm.findNearby { delay(500); GeoPoint(1.0, 1.0) }
        runCurrent()
        vm.findNearby { secondSourceUsed = true; GeoPoint(2.0, 2.0) }
        advanceUntilIdle()

        assertFalse(secondSourceUsed)
        assertEquals(1, repo.calls)
    }

    @Test
    fun storeList_isPaginated_showingOnePageAtATime() = runTest(dispatcher) {
        val vm = StoresViewModel(FakeRepo(List(25) { store(it) }))
        vm.findNearby(here)
        advanceUntilIdle()

        assertEquals(StoresViewModel.PAGE_SIZE, vm.uiState.value.visibleStores.size)
        assertTrue(vm.uiState.value.canShowMore)

        vm.showMore()
        assertEquals(2 * StoresViewModel.PAGE_SIZE, vm.uiState.value.visibleStores.size)

        vm.showMore()
        assertEquals(25, vm.uiState.value.visibleStores.size)
        assertFalse(vm.uiState.value.canShowMore)
    }

    @Test
    fun select_marksAStoreAndNullClearsIt() = runTest(dispatcher) {
        val stores = List(3) { store(it) }
        val vm = StoresViewModel(FakeRepo(stores))
        vm.findNearby(here)
        advanceUntilIdle()

        vm.select(stores[1])
        assertEquals("s1", vm.uiState.value.selected?.id)

        vm.select(null)
        assertNull(vm.uiState.value.selected)
    }
}
