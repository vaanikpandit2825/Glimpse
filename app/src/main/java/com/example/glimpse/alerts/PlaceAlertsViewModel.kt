package com.example.glimpse.alerts

import androidx.lifecycle.ViewModel
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaceAlertItem(val id: String, val placeName: String, val event: String, val timestamp: Long)

data class PlaceAlertsState(
    val items: List<PlaceAlertItem> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val canLoadMore: Boolean = false
)

class PlaceAlertsViewModel : ViewModel() {
    private val pageSize = 30
    private var limit = pageSize
    private val _state = MutableStateFlow(PlaceAlertsState())
    val state: StateFlow<PlaceAlertsState> = _state.asStateFlow()

    init { load() }

    fun loadMore() {
        limit += pageSize
        load()
    }

    private fun load() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            _state.update { it.copy(loading = false) }
            return
        }
        GlimpseDatabase.instance.getReference("placeAlerts").child(uid)
            .orderByChild("timestamp").limitToLast(limit).get()
            .addOnSuccessListener { snap ->
                val items = snap.children.mapNotNull { c ->
                    val id = c.key ?: return@mapNotNull null
                    PlaceAlertItem(
                        id,
                        c.child("placeName").getValue(String::class.java).orEmpty(),
                        c.child("event").getValue(String::class.java).orEmpty(),
                        c.child("timestamp").getValue(Long::class.java) ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                _state.update { PlaceAlertsState(items, false, false, items.size >= limit) }
            }
            .addOnFailureListener { _state.update { it.copy(loading = false, failed = true) } }
    }
}
