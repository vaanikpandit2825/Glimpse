package com.example.glimpse.domain

/** Confirms arrival only after [confirmations] consecutive accurate fixes inside the radius. */
class ArrivalDetector(
    private val destLat: Double,
    private val destLon: Double,
    private val radiusMeters: Double,
    private val confirmations: Int = 2,
    private val maxAccuracyMeters: Float = 100f
) {
    private var streak = 0

    fun onFix(point: GpsPoint): Boolean {
        if (!point.isValid) return false
        val accuracy = point.accuracyMeters ?: return false
        if (accuracy <= 0f || accuracy > maxAccuracyMeters) return false
        val distance = GeoMath.distanceMeters(destLat, destLon, point.latitude, point.longitude)
        if (distance <= radiusMeters) {
            streak++
            return streak >= confirmations
        }
        streak = 0
        return false
    }
}
