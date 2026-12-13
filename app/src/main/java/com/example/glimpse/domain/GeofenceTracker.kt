package com.example.glimpse.domain

enum class GeofenceEvent { ENTERED, LEFT }

/**
 * Entry/exit detection for one place. Uses hysteresis and requires [confirmations] consecutive
 * agreeing fixes, so GPS wobble at the boundary cannot produce repeated alerts.
 */
class GeofenceTracker(
    private val centerLat: Double,
    private val centerLon: Double,
    private val radiusMeters: Double,
    private val confirmations: Int = 2,
    private val maxAccuracyMeters: Float = 100f
) {
    private enum class State { UNKNOWN, INSIDE, OUTSIDE }

    private var state = State.UNKNOWN
    private var candidate: State? = null
    private var streak = 0

    /** Returns an event only when a confirmed transition happens. The first fix sets state silently. */
    fun onFix(point: GpsPoint): GeofenceEvent? {
        if (!point.isValid) return null
        val accuracy = point.accuracyMeters ?: return null
        if (accuracy <= 0f || accuracy > maxAccuracyMeters) return null

        val distance = GeoMath.distanceMeters(centerLat, centerLon, point.latitude, point.longitude)
        val margin = maxOf(20.0, accuracy.toDouble())

        val observed = when {
            distance <= radiusMeters -> State.INSIDE
            distance > radiusMeters + margin -> State.OUTSIDE
            else -> return null            // boundary zone: no decision
        }

        if (state == State.UNKNOWN) {
            state = observed
            return null
        }
        if (observed == state) {
            candidate = null
            streak = 0
            return null
        }
        if (candidate != observed) {
            candidate = observed
            streak = 1
        } else {
            streak++
        }
        if (streak < confirmations) return null

        state = observed
        candidate = null
        streak = 0
        return if (observed == State.INSIDE) GeofenceEvent.ENTERED else GeofenceEvent.LEFT
    }
}
