package com.example.glimpse.domain

data class TripStats(
    val distanceMeters: Double,
    val durationMs: Long,
    val topSpeedMps: Double
) {
    /** Distance over elapsed time, including stops. */
    val averageSpeedMps: Double
        get() = if (durationMs > 0) distanceMeters / (durationMs / 1000.0) else 0.0

    val averageSpeedKmh get() = averageSpeedMps * 3.6
    val topSpeedKmh get() = topSpeedMps * 3.6
}

/**
 * Builds trip statistics from raw GPS fixes while rejecting bad data:
 * poor accuracy, out-of-order timestamps, impossible jumps and stationary jitter.
 */
class TripAccumulator(
    private val maxAccuracyMeters: Float = 50f,
    private val maxPlausibleSpeedMps: Double = 70.0,
    private val minMoveMeters: Double = 8.0,
    private val minSegmentMs: Long = 3_000L
) {
    private var first: GpsPoint? = null
    private var last: GpsPoint? = null
    private var distance = 0.0
    private var top = 0.0

    /** Returns true when the point was used. */
    fun add(point: GpsPoint): Boolean {
        if (!point.isValid) return false
        val accuracy = point.accuracyMeters ?: return false
        if (accuracy <= 0f || accuracy > maxAccuracyMeters) return false

        val previous = last
        if (previous == null) {
            first = point
            last = point
            return true
        }
        if (point.timeMs <= previous.timeMs) return false

        val d = GeoMath.distanceMeters(previous, point)
        val dtSeconds = (point.timeMs - previous.timeMs) / 1000.0
        val impliedSpeed = d / dtSeconds

        if (impliedSpeed > maxPlausibleSpeedMps) return false          // GPS jump
        if (d < maxOf(minMoveMeters, accuracy.toDouble() * 0.5)) {       // jitter while standing still
            return false
        }

        distance += d
        if (point.timeMs - previous.timeMs >= minSegmentMs && impliedSpeed > top) top = impliedSpeed
        last = point
        return true
    }

    fun stats(): TripStats {
        val f = first
        val l = last
        val duration = if (f != null && l != null) l.timeMs - f.timeMs else 0L
        return TripStats(distance, duration, top)
    }
}
