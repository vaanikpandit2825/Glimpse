package com.example.glimpse.trips

import com.example.glimpse.firebase.ServerClock
import android.content.Context
import android.location.Location
import com.example.glimpse.domain.GpsPoint
import com.example.glimpse.domain.TripAccumulator
import com.example.glimpse.domain.TripStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FinishedTrip(val startedAt: Long, val endedAt: Long, val stats: TripStats)

/**
 * The single in-progress trip. Fed by whichever component is currently receiving location
 * (Home screen or the foreground service). State is saved after every accepted fix so a trip
 * survives the app process being killed; it is private to the device until the trip is saved.
 */
object TripSession {
    private const val FILE = "glimpse_trip"
    private const val MAX_AGE_MS = 12 * 3_600_000L

    private val _stats = MutableStateFlow<TripStats?>(null)
    val stats: StateFlow<TripStats?> = _stats.asStateFlow()

    private var accumulator: TripAccumulator? = null
    private var startedAt = 0L

    @Synchronized fun isActive(): Boolean = accumulator != null

    @Synchronized fun start(context: Context) {
        if (accumulator != null) return
        accumulator = TripAccumulator()
        startedAt = ServerClock.now()
        _stats.value = accumulator?.stats()
        persist(context)
    }

    @Synchronized fun onLocation(context: Context, location: Location) {
        val acc = accumulator ?: return
        val time = if (location.time > 0) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        if (acc.add(GpsPoint(location.latitude, location.longitude, time, accuracy))) {
            _stats.value = acc.stats()
            persist(context)
        }
    }

    /** Ends the trip and returns it, or null when none was running. */
    @Synchronized fun finish(context: Context): FinishedTrip? {
        val acc = accumulator ?: return null
        val result = FinishedTrip(startedAt, ServerClock.now(), acc.stats())
        accumulator = null
        _stats.value = null
        clear(context)
        return result
    }

    @Synchronized fun restore(context: Context) {
        if (accumulator != null) return
        try {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val started = prefs.getLong("startedAt", 0L)
            val state = prefs.getString("state", null)
            if (started <= 0L || ServerClock.now() - started > MAX_AGE_MS) {
                clear(context)
                return
            }
            val acc = TripAccumulator()
            if (state != null && !acc.restoreState(state)) {
                clear(context)
                return
            }
            accumulator = acc
            startedAt = started
            _stats.value = acc.stats()
        } catch (_: Exception) {
            clear(context)
        }
    }

    private fun persist(context: Context) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putLong("startedAt", startedAt)
                .putString("state", accumulator?.exportState())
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
