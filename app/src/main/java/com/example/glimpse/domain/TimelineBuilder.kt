package com.example.glimpse.domain

data class NamedPlace(val name: String, val latitude: Double, val longitude: Double, val radiusMeters: Double)

data class Visit(
    val startMs: Long,
    val endMs: Long,
    val latitude: Double,
    val longitude: Double,
    /** Name of a saved place the visit was at, or null. */
    val placeName: String?
)

/**
 * Turns raw recorded points into stays. A stay is time spent within [stayRadiusMeters] of where it
 * began for at least [minStayMs]. Inaccurate or invalid points are ignored, so GPS wander in a
 * building does not create fake trips.
 */
object TimelineBuilder {
    fun build(
        points: List<GpsPoint>,
        places: List<NamedPlace>,
        stayRadiusMeters: Double = 100.0,
        minStayMs: Long = 10 * 60_000L,
        maxAccuracyMeters: Float = 100f
    ): List<Visit> {
        val usable = points
            .filter { it.isValid && (it.accuracyMeters ?: Float.MAX_VALUE) <= maxAccuracyMeters }
            .sortedBy { it.timeMs }
        val visits = mutableListOf<Visit>()
        var anchor: GpsPoint? = null
        var last: GpsPoint? = null

        fun close() {
            val a = anchor ?: return
            val l = last ?: return
            if (l.timeMs - a.timeMs >= minStayMs) {
                visits += Visit(a.timeMs, l.timeMs, a.latitude, a.longitude, matchPlace(a, places))
            }
        }
        for (p in usable) {
            val a = anchor
            if (a == null || GeoMath.distanceMeters(a, p) > stayRadiusMeters) {
                close()
                anchor = p
            }
            last = p
        }
        close()
        return visits
    }

    private fun matchPlace(p: GpsPoint, places: List<NamedPlace>): String? =
        places
            .map { it to GeoMath.distanceMeters(p.latitude, p.longitude, it.latitude, it.longitude) }
            .filter { (place, d) -> d <= place.radiusMeters.coerceAtLeast(50.0) }
            .minByOrNull { it.second }?.first?.name
}
