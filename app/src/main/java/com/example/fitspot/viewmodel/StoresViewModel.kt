package com.example.fitspot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitspot.data.CachingStoreRepository
import com.example.fitspot.data.LocationSource
import com.example.fitspot.data.MockStoreRepository
import com.example.fitspot.data.StoreRepository
import com.example.fitspot.models.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Why a search failed. The UI maps these to translated messages. */
enum class StoresError { PERMISSION_DENIED, LOCATION_UNAVAILABLE, LOAD_FAILED }

data class StoresUiState(
    val isLoading: Boolean = false,
    val userLat: Double? = null,
    val userLng: Double? = null,
    val stores: List<Store> = emptyList(),
    val selectedId: String? = null,
    val visibleCount: Int = StoresViewModel.PAGE_SIZE,
    val error: StoresError? = null
) {
    val selected: Store? get() = stores.firstOrNull { it.id == selectedId }

    /** Only one page of rows is composed at a time; the rest are revealed with "Show more". */
    val visibleStores: List<Store> get() = stores.take(visibleCount)
    val canShowMore: Boolean get() = visibleCount < stores.size
}

class StoresViewModel(
    private val repository: StoreRepository = CachingStoreRepository(MockStoreRepository()),
    private val locationTimeoutMs: Long = LOCATION_TIMEOUT_MS
) : ViewModel() {
    private val _uiState = MutableStateFlow(StoresUiState())
    val uiState: StateFlow<StoresUiState> = _uiState.asStateFlow()

    /**
     * Gets the user's position from [source], then loads stores near it. Runs in the
     * ViewModel's scope, so a screen rotation doesn't cancel it or leave the spinner stuck.
     * If the position can't be found within [locationTimeoutMs] (GPS off or no signal),
     * ends with [StoresError.LOCATION_UNAVAILABLE] instead of waiting forever.
     */
    fun findNearby(source: LocationSource) {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val point = try {
                withTimeoutOrNull(locationTimeoutMs) { source.current() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (point == null) {
                setError(StoresError.LOCATION_UNAVAILABLE)
            } else {
                load(point.latitude, point.longitude)
            }
        }
    }

    fun loadStores(lat: Double, lng: Double) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            load(lat, lng)
        }
    }

    private suspend fun load(lat: Double, lng: Double) {
        try {
            val stores = repository.nearbyStores(lat, lng)
            _uiState.value = StoresUiState(userLat = lat, userLng = lng, stores = stores)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            setError(StoresError.LOAD_FAILED)
        }
    }

    fun setError(error: StoresError) =
        _uiState.update { it.copy(isLoading = false, error = error) }

    fun select(store: Store?) = _uiState.update { it.copy(selectedId = store?.id) }

    fun showMore() = _uiState.update {
        it.copy(visibleCount = (it.visibleCount + PAGE_SIZE).coerceAtMost(it.stores.size.coerceAtLeast(PAGE_SIZE)))
    }

    companion object {
        const val PAGE_SIZE = 10
        const val LOCATION_TIMEOUT_MS = 12_000L
    }
}
