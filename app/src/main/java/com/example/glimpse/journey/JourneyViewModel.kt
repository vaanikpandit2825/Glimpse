package com.example.glimpse.journey

import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.firebase.LocationConnectivity
import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.PrivacyRepository
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class JourneyUiState(
    val places: List<SavedPlace> = emptyList(),
    val contacts: List<ConnectionRequest> = emptyList(),
    val history: List<JourneyRecord> = emptyList(),
    val selectedPlaceId: String? = null,
    val minutes: Int = 30,
    val selectedContacts: Set<String> = emptySet(),
    val invisible: Boolean = false,
    val starting: Boolean = false,
    val message: String? = null
)

class JourneyViewModel : ViewModel() {
    private val repository = JourneyRepository()
    private val firebase = FirebaseRepository()
    private val _state = MutableStateFlow(JourneyUiState())
    val state: StateFlow<JourneyUiState> = _state.asStateFlow()
    val active: StateFlow<ActiveJourney?> = JourneyEngine.active
    val syncMessage = JourneyEngine.syncMessage

    private var stopPrivacy: (() -> Unit)? = null

    init {
        stopPrivacy = PrivacyRepository().listenPrivacy { invisible, _ ->
            _state.update { it.copy(invisible = invisible) }
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            firebase.getSavedPlaces(uid, { p -> _state.update { it.copy(places = p) } }, {})
            firebase.getConnections(uid, { c -> _state.update { it.copy(contacts = c) } }, {})
        }
        refreshHistory()
    }

    fun refreshHistory() = repository.recent(
        20,
        { list -> _state.update { it.copy(history = list) } },
        { _state.update { s -> s.copy(message = "Could not load your journeys") } }
    )

    fun selectPlace(id: String) = _state.update { it.copy(selectedPlaceId = id) }
    fun setMinutes(m: Int) = _state.update { it.copy(minutes = m) }
    fun toggleContact(uid: String) = _state.update {
        val next = if (uid in it.selectedContacts) it.selectedContacts - uid else it.selectedContacts + uid
        it.copy(selectedContacts = if (next.size > 10) it.selectedContacts else next)
    }

    fun start(context: Context) {
        JourneyEngine.restore(context)
        val s = _state.value
        val owner = FirebaseAuth.getInstance().currentUser?.uid ?: return msg("Please sign in")
        val place = s.places.firstOrNull { it.id == s.selectedPlaceId }
        when {
            s.starting || JourneyEngine.isActive() -> return
            !LocationConnectivity.connected -> return msg("Connect to the internet before starting a journey")
            place == null -> return msg("Choose a destination first")
            s.selectedContacts.isEmpty() -> return msg("Choose at least one person to notify")
            !LocationSharingService.hasPermission(context) -> return msg("Allow location access first")
        }
        place ?: return
        _state.update { it.copy(starting = true) }
        val now = ServerClock.synchronizedNow()
        if (now == null) {
            _state.update { it.copy(starting = false, message = "Waiting for server time. Try again shortly.") }
            return
        }
        val expectedBy = now + s.minutes * 60_000L
        repository.start(
            NewJourney(place.name, place.latitude, place.longtitude, place.radius.coerceIn(100.0, 2000.0), expectedBy, s.selectedContacts)
        ) { id, error ->
            if (error != null || id == null) {
                _state.update { it.copy(starting = false, message = "Journey start was not confirmed. Check your history before trying again.") }
            } else {
                JourneyEngine.begin(
                    context,
                    ActiveJourney(id, place.name, place.latitude, place.longtitude, place.radius.coerceIn(100.0, 2000.0), expectedBy),
                    owner
                )
                _state.update { it.copy(starting = false, selectedContacts = emptySet()) }
                refreshHistory()
            }
        }
    }

    fun arrivedManually(context: Context) { JourneyEngine.finish(context, "arrived"); refreshHistory() }
    fun cancel(context: Context) { JourneyEngine.finish(context, "cancelled"); refreshHistory() }

    private fun msg(text: String) = _state.update { it.copy(message = text) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    override fun onCleared() { stopPrivacy?.invoke() }
}
