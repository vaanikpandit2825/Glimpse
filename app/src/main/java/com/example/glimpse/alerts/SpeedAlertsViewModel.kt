package com.example.glimpse.alerts

import androidx.lifecycle.ViewModel
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SpeedAlertItem(val id: String, val speedKmh: Double, val limitKmh: Int, val timestamp: Long)

data class SpeedAlertsState(
    val items: List<SpeedAlertItem> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val canLoadMore: Boolean = false
)

class SpeedAlertsViewModel : ViewModel() {
    private val pageSize = 30
    private var limit = pageSize
    private val _state = MutableStateFlow(SpeedAlertsState())
    val state: StateFlow<SpeedAlertsState> = _state.asStateFlow()

    init { load() }

    fun loadMore() { limit += pageSize; load() }

    private fun load() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) { _state.update { it.copy(loading = false) }; return }
        GlimpseDatabase.instance.getReference("speedAlerts").child(uid)
            .orderByChild("timestamp").limitToLast(limit).get()
            .addOnSuccessListener { snap ->
                val items = snap.children.mapNotNull { c ->
                    val id = c.key ?: return@mapNotNull null
                    SpeedAlertItem(
                        id,
                        c.child("speedKmh").getValue(Double::class.java) ?: 0.0,
                        (c.child("limitKmh").getValue(Long::class.java) ?: 0L).toInt(),
                        c.child("timestamp").getValue(Long::class.java) ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
                _state.update { SpeedAlertsState(items, false, false, items.size >= limit) }
            }
            .addOnFailureListener { _state.update { it.copy(loading = false, failed = true) } }
    }
}
