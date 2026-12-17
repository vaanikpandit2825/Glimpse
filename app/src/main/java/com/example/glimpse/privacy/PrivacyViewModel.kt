package com.example.glimpse.privacy

import com.example.glimpse.firebase.ServerClock
import androidx.lifecycle.ViewModel
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.PrivacyRepository
import com.example.glimpse.model.ConnectionRequest
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PrivacyUiState(
    val invisible: Boolean = false,
    val shareUntil: Long? = null,
    val connections: List<ConnectionRequest> = emptyList(),
    val blocked: Set<String> = emptySet(),
    val busy: Boolean = false,
    val message: String? = null
)

class PrivacyViewModel : ViewModel() {

    private val repository = PrivacyRepository()
    private val firebaseRepository = FirebaseRepository()
    private val _state = MutableStateFlow(PrivacyUiState())
    val state: StateFlow<PrivacyUiState> = _state.asStateFlow()

    private val stoppers = mutableListOf<() -> Unit>()

    init {
        stoppers += repository.listenPrivacy { invisible, until ->
            _state.update { it.copy(invisible = invisible, shareUntil = until) }
        }
        stoppers += repository.listenBlocked { blocked ->
            _state.update { it.copy(blocked = blocked) }
        }
        FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
            firebaseRepository.getConnections(
                uid = uid,
                onResult = { list -> _state.update { it.copy(connections = list) } },
                onFailure = { _state.update { s -> s.copy(message = "Could not load your connections") } }
            )
        }
    }

    fun setInvisible(on: Boolean) = run(repo = { done -> repository.setInvisible(on, done) })

    /** [hours] null = share until I stop. */
    fun setAutoStopHours(hours: Int?) = run(repo = { done ->
        repository.setAutoStop(hours?.let { ServerClock.now() + it * 3_600_000L }, done)
    })

    fun setBlocked(uid: String, blocked: Boolean) =
        run(repo = { done -> repository.setBlocked(uid, blocked, done) })

    fun report(uid: String, reason: String) {
        repository.report(uid, reason) { error ->
            _state.update {
                it.copy(message = if (error == null) "Report sent. Thank you" else "Could not send the report. Try again")
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun run(repo: (done: (Exception?) -> Unit) -> Unit) {
        _state.update { it.copy(busy = true) }
        repo { error ->
            _state.update {
                it.copy(busy = false, message = if (error == null) null else "Could not save. Check your connection and try again")
            }
        }
    }

    override fun onCleared() {
        stoppers.forEach { it() }
        stoppers.clear()
    }
}
