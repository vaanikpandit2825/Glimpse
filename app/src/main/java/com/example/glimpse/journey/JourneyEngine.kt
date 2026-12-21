package com.example.glimpse.journey

import com.example.glimpse.firebase.ServerClock
import android.content.Context
import android.location.Location
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.domain.ArrivalDetector
import com.example.glimpse.domain.GpsPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveJourney(
    val id: String,
    val destinationName: String,
    val destLat: Double,
    val destLng: Double,
    val radius: Double,
    val expectedBy: Long,
    val overdueReported: Boolean = false
)

/**
 * Tracks the one journey in progress: detects arrival, reports "overdue" once the deadline passes,
 * and survives process death. Overdue and arrival are evaluated when location fixes arrive, so a
 * phone that is off or has no signal cannot report anything until it is back.
 */
object JourneyEngine {
    private const val FILE = "glimpse_journey"
    private val repository = JourneyRepository()
    private val _active = MutableStateFlow<ActiveJourney?>(null)
    val active: StateFlow<ActiveJourney?> = _active.asStateFlow()

    private var detector: ArrivalDetector? = null

    @Synchronized fun isActive() = _active.value != null

    @Synchronized fun begin(context: Context, journey: ActiveJourney) {
        _active.value = journey
        detector = ArrivalDetector(journey.destLat, journey.destLng, journey.radius)
        persist(context, journey)
        LocationSharingService.syncRunning(context)
    }

    @Synchronized fun restore(context: Context) {
        if (_active.value != null) return
        try {
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val id = p.getString("id", null) ?: return
            val j = ActiveJourney(
                id = id,
                destinationName = p.getString("name", "") ?: "",
                destLat = java.lang.Double.longBitsToDouble(p.getLong("lat", 0L)),
                destLng = java.lang.Double.longBitsToDouble(p.getLong("lng", 0L)),
                radius = java.lang.Double.longBitsToDouble(p.getLong("radius", 0L)),
                expectedBy = p.getLong("expectedBy", 0L),
                overdueReported = p.getBoolean("overdue", false)
            )
            // A journey older than a day past its deadline is abandoned, not resumed.
            if (ServerClock.now() - j.expectedBy > 24 * 3_600_000L) {
                clear(context)
                return
            }
            _active.value = j
            detector = ArrivalDetector(j.destLat, j.destLng, j.radius)
        } catch (_: Exception) {
            clear(context)
        }
    }

    fun onLocation(context: Context, location: Location) {
        val journey: ActiveJourney
        val arrived: Boolean
        synchronized(this) {
            journey = _active.value ?: return
            val point = GpsPoint(
                location.latitude,
                location.longitude,
                if (location.time > 0) location.time else System.currentTimeMillis(),
                if (location.hasAccuracy()) location.accuracy else null
            )
            arrived = detector?.onFix(point) == true
        }
        if (arrived) {
            finish(context, "arrived")
            return
        }
        if (!journey.overdueReported && ServerClock.now() > journey.expectedBy) {
            synchronized(this) {
                val current = _active.value ?: return
                if (current.overdueReported) return
                val updated = current.copy(overdueReported = true)
                _active.value = updated
                persist(context, updated)
            }
            repository.setStatus(journey.id, "overdue")
        }
    }

    /** status: arrived | cancelled */
    fun finish(context: Context, status: String) {
        val journey = synchronized(this) {
            val j = _active.value ?: return
            _active.value = null
            detector = null
            clear(context)
            j
        }
        // An overdue journey that arrives late is allowed by the server rules.
        repository.setStatus(journey.id, status)
        LocationSharingService.syncRunning(context)
    }

    private fun persist(context: Context, j: ActiveJourney) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putString("id", j.id)
                .putString("name", j.destinationName)
                .putLong("lat", java.lang.Double.doubleToLongBits(j.destLat))
                .putLong("lng", java.lang.Double.doubleToLongBits(j.destLng))
                .putLong("radius", java.lang.Double.doubleToLongBits(j.radius))
                .putLong("expectedBy", j.expectedBy)
                .putBoolean("overdue", j.overdueReported)
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun clear(context: Context) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_: Exception) {
        }
    }
}
