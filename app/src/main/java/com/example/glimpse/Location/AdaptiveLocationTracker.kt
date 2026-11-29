
package com.example.glimpse.Location

import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.LocationCallback

class AdaptiveLocationTracker(
    private val locationRepository: LocationRepository,
    private val locationEngine: AdaptiveLocationEngine
) {

    companion object {
        private const val TAG = "AdaptiveLocationTracker"
        private const val EMERGENCY_INTERVAL = 5_000L
    }

    private val handler = Handler(Looper.getMainLooper())

    private val locationUpdateFilter =
        LocationUpdateFilter()

    private val locationQualityFilter =
        LocationQualityFilter()

    private var currentCallback: LocationCallback? = null

    private var currentInterval: Long? = null

    private var currentPriority: Int? = null

    private var isTracking = false

    private var emergencyMode = false

    private var generation = 0

    private var requestGeneration = 0

    private var lastEmergencyUpload = 0L

    private var lastEmergencyLocationTime = 0L

    fun start(
        batteryLevelProvider: () -> Int,
        onLocationReceived: (Location) -> Unit
    ) {

        startTracking(
            emergency = false,
            batteryLevelProvider = batteryLevelProvider,
            onLocationReceived = onLocationReceived
        )
    }

    fun startEmergencyTracking(
        onLocationReceived: (Location) -> Unit
    ) {

        startTracking(
            emergency = true,
            batteryLevelProvider = { 100 },
            onLocationReceived = onLocationReceived
        )
    }

    private fun startTracking(
        emergency: Boolean,
        batteryLevelProvider: () -> Int,
        onLocationReceived: (Location) -> Unit
    ) {

        stop()

        isTracking = true

        emergencyMode = emergency

        val trackingGeneration = generation

        val initialStrategy = locationEngine.getStrategy(
            speedMetersPerSecond = 0f,
            batteryLevel = batteryLevelProvider(),
            emergencyMode = emergencyMode
        )

        Log.d(
            TAG,
            if (emergencyMode)
                "Emergency tracking started"
            else
                "Normal tracking started"
        )

        applyStrategy(
            intervalMillis = initialStrategy.intervalMillis,
            priority = initialStrategy.priority,
            batteryLevelProvider = batteryLevelProvider,
            onLocationReceived = onLocationReceived,
            trackingGeneration = trackingGeneration
        )
    }

    private fun applyStrategy(
        intervalMillis: Long,
        priority: Int,
        batteryLevelProvider: () -> Int,
        onLocationReceived: (Location) -> Unit,
        trackingGeneration: Int
    ) {

        if (
            !isTracking ||
            trackingGeneration != generation
        ) {
            return
        }

        if (
            currentCallback != null &&
            intervalMillis == currentInterval &&
            priority == currentPriority
        ) {
            return
        }

        requestGeneration++

        val activeRequestGeneration =
            requestGeneration

        currentCallback?.let {

            locationRepository.stopLocationUpdates(it)
        }

        currentCallback = null

        currentInterval = intervalMillis

        currentPriority = priority

        currentCallback =
            locationRepository.startLocationUpdates(
                intervalMillis = intervalMillis,
                priority = priority
            ) { location ->

                handler.post {

                    if (
                        !isTracking ||
                        trackingGeneration != generation ||
                        activeRequestGeneration != requestGeneration
                    ) {
                        return@post
                    }

                    if (
                        !locationQualityFilter.isValid(location)
                    ) {
                        return@post
                    }

                    if (emergencyMode) {

                        processEmergencyLocation(
                            location = location,
                            onLocationReceived = onLocationReceived
                        )

                        return@post
                    }

                    val strategy =
                        locationEngine.getStrategy(
                            speedMetersPerSecond = location.speed,
                            batteryLevel = batteryLevelProvider(),
                            emergencyMode = false
                        )

                    if (
                        strategy.intervalMillis != currentInterval ||
                        strategy.priority != currentPriority
                    ) {

                        handler.post {

                            if (
                                trackingGeneration == generation &&
                                activeRequestGeneration == requestGeneration
                            ) {

                                applyStrategy(
                                    intervalMillis =
                                        strategy.intervalMillis,

                                    priority =
                                        strategy.priority,

                                    batteryLevelProvider =
                                        batteryLevelProvider,

                                    onLocationReceived =
                                        onLocationReceived,

                                    trackingGeneration =
                                        trackingGeneration
                                )
                            }
                        }
                    }

                    if (
                        locationUpdateFilter.shouldUpload(location)
                    ) {

                        onLocationReceived(location)
                    }
                }
            }
    }

    private fun processEmergencyLocation(
        location: Location,
        onLocationReceived: (Location) -> Unit
    ) {

        if (
            !location.latitude.isFinite() ||
            !location.longitude.isFinite() ||
            location.latitude !in -90.0..90.0 ||
            location.longitude !in -180.0..180.0
        ) {
            return
        }

        val now = SystemClock.elapsedRealtime()

        val locationAge =
            SystemClock.elapsedRealtimeNanos() -
                    location.elapsedRealtimeNanos

        if (
            location.elapsedRealtimeNanos <= 0L ||
            locationAge < 0L ||
            locationAge > 30_000_000_000L
        ) {
            return
        }

        if (
            location.elapsedRealtimeNanos <=
            lastEmergencyLocationTime
        ) {
            return
        }

        if (
            lastEmergencyUpload != 0L &&
            now - lastEmergencyUpload < EMERGENCY_INTERVAL
        ) {
            return
        }

        lastEmergencyUpload = now

        lastEmergencyLocationTime =
            location.elapsedRealtimeNanos

        onLocationReceived(location)
    }

    fun isEmergencyTracking(): Boolean {

        return isTracking && emergencyMode
    }

    fun stop() {

        generation++

        requestGeneration++

        isTracking = false

        emergencyMode = false

        currentCallback?.let {

            locationRepository.stopLocationUpdates(it)
        }

        currentCallback = null

        currentInterval = null

        currentPriority = null

        lastEmergencyUpload = 0L

        lastEmergencyLocationTime = 0L

        locationUpdateFilter.reset()

        handler.removeCallbacksAndMessages(null)

        Log.d(TAG, "Tracking stopped")
    }
}
