package com.example.glimpse.meetups

import com.example.glimpse.firebase.ServerClock
import androidx.lifecycle.ViewModel
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.SavedPlace
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MeetupsUiState(
    val meetups: List<Meetup> = emptyList(),
    val places: List<SavedPlace> = emptyList(),
    val contacts: List<ConnectionRequest> = emptyList(),
    val loading: Boolean = true,
    val title: String = "",
    val selectedPlaceId: String? = null,
    val startInMinutes: Int = 60,
    val selectedContacts: Set<String> = emptySet(),
    val saving: Boolean = false,
    val message: String? = null,
    val myUid: String = ""
)

class MeetupsViewModel : ViewModel() {
    private val repository = MeetupRepository()
    private val firebase = FirebaseRepository()
    private val _state = MutableStateFlow(MeetupsUiState(myUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""))
    val state: StateFlow<MeetupsUiState> = _state.asStateFlow()

    init {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            firebase.getSavedPlaces(uid, { p -> _state.update { it.copy(places = p) } }, {})
            firebase.getConnections(uid, { c -> _state.update { it.copy(contacts = c) } }, {})
        }
        refresh()
    }

    fun refresh() = repository.load(
        { list -> _state.update { it.copy(meetups = list, loading = false) } },
        { _state.update { it.copy(loading = false, message = "Could not load your meet-ups") } }
    )

    fun setTitle(t: String) = _state.update { it.copy(title = t.take(60)) }
    fun selectPlace(id: String) = _state.update { it.copy(selectedPlaceId = id) }
    fun setStart(m: Int) = _state.update { it.copy(startInMinutes = m) }
    fun toggleContact(uid: String) = _state.update {
        val next = if (uid in it.selectedContacts) it.selectedContacts - uid else it.selectedContacts + uid
        it.copy(selectedContacts = if (next.size > 10) it.selectedContacts else next)
    }

    fun create() {
        val s = _state.value
        val place = s.places.firstOrNull { it.id == s.selectedPlaceId }
        when {
            s.saving -> return
            s.title.isBlank() -> return msg("Give the meet-up a name")
            place == null -> return msg("Choose a meeting point")
            s.selectedContacts.isEmpty() -> return msg("Choose at least one person to invite")
        }
        place ?: return
        _state.update { it.copy(saving = true) }
        repository.create(
            s.title, place.latitude, place.longtitude,
            ServerClock.now() + s.startInMinutes * 60_000L, s.selectedContacts
        ) { id, error ->
            if (error != null || id == null) {
                _state.update { it.copy(saving = false, message = "Could not create the meet-up. Try again") }
            } else {
                _state.update { it.copy(saving = false, title = "", selectedContacts = emptySet(), message = "Meet-up created") }
                refresh()
            }
        }
    }

    fun respond(id: String, response: String) = repository.respond(id, response) { e ->
        if (e != null) msg("Could not save your answer") else refresh()
    }

    fun cancel(id: String) = repository.cancel(id) { e ->
        if (e != null) msg("Could not cancel the meet-up") else refresh()
    }

    fun leave(id: String) = repository.leave(id) { e ->
        if (e != null) msg("Could not remove it") else refresh()
    }

    fun nameOf(uid: String): String =
        _state.value.contacts.firstOrNull { it.senderUid == uid }?.name?.ifBlank { null } ?: "GLIMPSE user"

    private fun msg(text: String) = _state.update { it.copy(message = text) }
    fun consumeMessage() = _state.update { it.copy(message = null) }
}
