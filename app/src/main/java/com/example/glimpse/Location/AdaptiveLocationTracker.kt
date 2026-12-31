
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

    private val movement = MovementHysteresis()
    private var lastNormalFix: Location? = null
    private var lastNormalLocationTime = 0L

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

        startNormalTracking(
            powerProvider = { TrackingPowerState(batteryLevelProvider()) },
            responsiveProvider = { false },
            onLocationReceived = onLocationReceived
        )
    }

    fun startNormalTracking(
        powerProvider: () -> TrackingPowerState,
        responsiveProvider: () -> Boolean,
        onLocationReceived: (Location) -> Unit
    ) {
        startTracking(false, powerProvider, responsiveProvider, onLocationReceived)
    }

    fun startEmergencyTracking(
        onLocationReceived: (Location) -> Unit
    ) {

        startTracking(
            emergency = true,
            powerProvider = { TrackingPowerState(100) },
            responsiveProvider = { false },
            onLocationReceived = onLocationReceived
        )
    }

    private fun startTracking(
        emergency: Boolean,
        powerProvider: () -> TrackingPowerState,
        responsiveProvider: () -> Boolean,
        onLocationReceived: (Location) -> Unit
    ) {

        stop()

        isTracking = true

        emergencyMode = emergency

        val trackingGeneration = generation

        val initialStrategy = if (emergencyMode) {
            locationEngine.getStrategy(0f, 100, emergencyMode = true)
        } else {
            // First fix is requested at moving cadence, not the slower stationary cadence.
            locationEngine.normalStrategy(movement.state, powerProvider(), responsiveProvider())
        }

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
            powerProvider = powerProvider,
            responsiveProvider = responsiveProvider,
            onLocationReceived = onLocationReceived,
            trackingGeneration = trackingGeneration
        )
    }

    private fun applyStrategy(
        intervalMillis: Long,
        priority: Int,
        powerProvider: () -> TrackingPowerState,
        responsiveProvider: () -> Boolean,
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

                    if (!location.latitude.isFinite() || !location.longitude.isFinite() ||
                        location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0 ||
                        !location.accuracy.isFinite() || location.accuracy < 0f ||
                        location.elapsedRealtimeNanos <= lastNormalLocationTime
                    ) return@post

                    val previous = lastNormalFix
                    val speed = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
                        location.speed
                    } else if (previous != null) {
                        val seconds = (location.elapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1_000_000_000.0
                        val distance = previous.distanceTo(location)
                        // A displacement inside the uncertainty of the two fixes is inconclusive.
                        if (seconds >= 2.0 && distance > maxOf(previous.accuracy, location.accuracy, 5f))
                            (distance / seconds).toFloat() else Float.NaN
                    } else Float.NaN
                    val next = if (speed.isFinite()) locationEngine.getMovementState(speed) else MovementState.SLOW
                    val strategy = locationEngine.normalStrategy(
                        movement.observe(next), powerProvider(), responsiveProvider()
                    )
                    lastNormalLocationTime = location.elapsedRealtimeNanos
                    lastNormalFix = Location(location)

                    if (strategy.intervalMillis != currentInterval || strategy.priority != currentPriority) {
                        handler.post {
                            if (trackingGeneration == generation && activeRequestGeneration == requestGeneration) {
                                applyStrategy(
                                    strategy.intervalMillis, strategy.priority, powerProvider,
                                    responsiveProvider, onLocationReceived, trackingGeneration
                                )
                            }
                        }
                    }

                    // Every valid new fix feeds local trip, journey, timeline and alert logic.
                    // The normal publisher decides independently whether Firebase needs a write.
                    onLocationReceived(location)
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

        movement.reset()
        lastNormalFix = null
        lastNormalLocationTime = 0L

        handler.removeCallbacksAndMessages(null)

        Log.d(TAG, "Tracking stopped")
    }
}
