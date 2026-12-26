package com.example.glimpse.activity

import androidx.lifecycle.ViewModel
import com.example.glimpse.domain.ActivityFeed
import com.example.glimpse.domain.ActivityItem
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.journey.JourneyRepository
import com.example.glimpse.meetups.MeetupRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ActivityState(
    val items: List<ActivityItem> = emptyList(),
    val loading: Boolean = true,
    /** True when at least one of the four histories could not be loaded. */
    val incomplete: Boolean = false
)

/** One feed from place alerts, speed alerts, journeys and meet-ups. Your own activity only. */
class ActivityViewModel : ViewModel() {
    private val _state = MutableStateFlow(ActivityState())
    val state: StateFlow<ActivityState> = _state.asStateFlow()
    private val results = arrayOfNulls<List<ActivityItem>>(4)
    private var failed = false
    private var pending = 4

    init { load() }

    fun reload() {
        results.fill(null); failed = false; pending = 4
        _state.update { it.copy(loading = true) }
        load()
    }

    @Synchronized
    private fun done(index: Int, items: List<ActivityItem>?) {
        if (items == null) failed = true else results[index] = items
        if (--pending == 0) {
            _state.value = ActivityState(
                ActivityFeed.merge(results.filterNotNull()), loading = false, incomplete = failed
            )
        }
    }

    private fun load() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) { _state.value = ActivityState(loading = false); return }
        val db = GlimpseDatabase.instance

        db.getReference("placeAlerts").child(uid).orderByChild("timestamp").limitToLast(20).get()
            .addOnSuccessListener { snap ->
                done(0, snap.children.map { c ->
                    ActivityFeed.place(
                        c.child("placeName").getValue(String::class.java).orEmpty(),
                        c.child("event").getValue(String::class.java).orEmpty(),
                        c.child("timestamp").getValue(Long::class.java) ?: 0L
                    )
                })
            }.addOnFailureListener { done(0, null) }

        db.getReference("speedAlerts").child(uid).orderByChild("timestamp").limitToLast(20).get()
            .addOnSuccessListener { snap ->
                done(1, snap.children.map { c ->
                    ActivityFeed.speed(
                        c.child("speedKmh").getValue(Double::class.java) ?: 0.0,
                        (c.child("limitKmh").getValue(Long::class.java) ?: 0L).toInt(),
                        c.child("timestamp").getValue(Long::class.java) ?: 0L
                    )
                })
            }.addOnFailureListener { done(1, null) }

        JourneyRepository().recent(20,
            { list -> done(2, list.map { ActivityFeed.journey(it.destinationName, it.status, it.startedAt) }) },
            { done(2, null) })

        MeetupRepository().load(
            { list -> done(3, list.map { ActivityFeed.meetup(it.title, it.status, it.startsAt) }) },
            { done(3, null) })
    }
}
