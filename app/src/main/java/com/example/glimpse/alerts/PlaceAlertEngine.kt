package com.example.glimpse.alerts

import android.content.Context
import android.location.Location
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.domain.GeofenceEvent
import com.example.glimpse.domain.GeofenceTracker
import com.example.glimpse.domain.GpsPoint
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.SharingGate
import com.example.glimpse.model.SavedPlace
import com.example.glimpse.network.AlertBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Turns location fixes into "arrived at / left" events for the user's saved places.
 * Opt-in (off by default). Nothing is recorded or sent while Invisible Mode or the auto-stop
 * timer says the user is not sharing.
 */
object PlaceAlertEngine {
    private const val REFRESH_MS = 5 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trackers = mutableMapOf<String, Pair<SavedPlace, GeofenceTracker>>()
    private var boundUid: String? = null
    private var lastLoad = 0L
    private var loading = false

    @Synchronized
    fun onLocation(context: Context, location: Location) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (!SharingPreferences.isPlaceAlertsEnabled(context)) return
        refreshIfNeeded(uid)
        if (trackers.isEmpty()) return

        val point = GpsPoint(
            location.latitude,
            location.longitude,
            if (location.time > 0) location.time else System.currentTimeMillis(),
            if (location.hasAccuracy()) location.accuracy else null
        )
        for ((_, pair) in trackers) {
            val event = pair.second.onFix(point) ?: continue
            dispatch(uid, pair.first, event)
        }
    }

    private fun refreshIfNeeded(uid: String) {
        val now = System.currentTimeMillis()
        if (uid != boundUid) {
            trackers.clear()
            boundUid = uid
            lastLoad = 0L
        }
        if (loading || now - lastLoad < REFRESH_MS) return
        loading = true
        FirebaseRepository().getSavedPlaces(
            uid = uid,
            onResult = { places -> applyPlaces(places) },
            onFailure = { synchronized(this) { loading = false; lastLoad = System.currentTimeMillis() } }
        )
    }

    @Synchronized
    private fun applyPlaces(places: List<SavedPlace>) {
        val keep = places.filter { it.id.isNotBlank() && it.name.isNotBlank() }.associateBy { it.id }
        trackers.keys.retainAll(keep.keys)
        for ((id, place) in keep) {
            val existing = trackers[id]
            val unchanged = existing != null &&
                existing.first.latitude == place.latitude &&
                existing.first.longtitude == place.longtitude &&
                existing.first.radius == place.radius
            if (!unchanged) {
                trackers[id] = place to GeofenceTracker(
                    place.latitude,
                    place.longtitude,
                    place.radius.coerceIn(50.0, 5000.0)
                )
            }
        }
        lastLoad = System.currentTimeMillis()
        loading = false
    }

    private fun dispatch(uid: String, place: SavedPlace, event: GeofenceEvent) {
        SharingGate.ensureStarted()
        if (!SharingGate.canShare()) return

        val name = if (event == GeofenceEvent.ENTERED) "arrived" else "left"
        val ref = GlimpseDatabase.instance.getReference("placeAlerts").child(uid).push()
        ref.setValue(
            mapOf(
                "placeId" to place.id,
                "placeName" to place.name.take(60),
                "event" to name,
                "timestamp" to ServerValue.TIMESTAMP
            )
        )
        scope.launch { AlertBackend.notifyPlaceAlert(place.id, place.name, name) }
    }
}
