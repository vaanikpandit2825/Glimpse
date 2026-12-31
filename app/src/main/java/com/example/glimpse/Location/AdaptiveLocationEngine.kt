package com.example.glimpse.Location

import android.location.Location
import com.google.android.gms.location.Priority

data class LocationStrategy(val intervalMillis: Long, val priority: Int)

class AdaptiveLocationEngine {
    fun getMovementState(speedMetersPerSecond: Float): MovementState =
        NormalTrackingPolicy.movement(speedMetersPerSecond)

    fun getMovementState(location: Location): MovementState =
        getMovementState(if (location.hasSpeed()) location.speed else Float.NaN)

    fun getStrategy(
        speedMetersPerSecond: Float,
        batteryLevel: Int,
        emergencyMode: Boolean = false
    ): LocationStrategy = if (emergencyMode) emergencyStrategy()
        else normalStrategy(getMovementState(speedMetersPerSecond), TrackingPowerState(batteryLevel))

    fun normalStrategy(
        movement: MovementState,
        power: TrackingPowerState,
        responsive: Boolean = false
    ): LocationStrategy {
        val plan = NormalTrackingPolicy.plan(movement, power, responsive)
        return LocationStrategy(
            plan.intervalMillis,
            if (plan.highAccuracy) Priority.PRIORITY_HIGH_ACCURACY
            else Priority.PRIORITY_BALANCED_POWER_ACCURACY
        )
    }

    private fun emergencyStrategy() = LocationStrategy(5_000L, Priority.PRIORITY_HIGH_ACCURACY)
}
