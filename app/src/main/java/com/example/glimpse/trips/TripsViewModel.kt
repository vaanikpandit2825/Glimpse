package com.example.glimpse.trips

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.domain.TripStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TripsUiState(
    val history: List<SavedTrip> = emptyList(),
    val loading: Boolean = true,
    val message: String? = null
)

class TripsViewModel : ViewModel() {
    private val repository = TripRepository()
    private val _state = MutableStateFlow(TripsUiState())
    val state: StateFlow<TripsUiState> = _state.asStateFlow()
    val active: StateFlow<TripStats?> = TripSession.stats

    init { refresh() }

    fun refresh() {
        repository.recent(
            onResult = { list -> _state.update { it.copy(history = list, loading = false) } },
            onFailure = { _state.update { it.copy(loading = false, message = "Could not load trips") } }
        )
    }

    fun start(context: Context) {
        if (!LocationSharingService.hasPermission(context)) {
            _state.update { it.copy(message = "Allow location access first") }
            return
        }
        TripSession.start(context)
        LocationSharingService.start(context)
    }

    fun stop(context: Context) {
        val trip = TripSession.finish(context) ?: return
        if (!SharingPreferences.isBackgroundSharingEnabled(context)) LocationSharingService.stop(context)
        if (trip.stats.distanceMeters < 50.0) {
            _state.update { it.copy(message = "Trip too short to save") }
            return
        }
        repository.save(trip) { error ->
            if (error != null) _state.update { it.copy(message = "Could not save the trip") } else refresh()
        }
    }

    fun delete(id: String) = repository.delete(id) { error ->
        if (error != null) _state.update { it.copy(message = "Could not delete the trip") } else refresh()
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
