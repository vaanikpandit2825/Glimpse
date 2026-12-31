package com.example.glimpse.Location

enum class MovementState { STATIONARY, FAST, SLOW }

data class TrackingPowerState(
    val batteryLevel: Int,
    val charging: Boolean = false,
    val powerSaving: Boolean = false
)

data class NormalTrackingPlan(val intervalMillis: Long, val highAccuracy: Boolean)

object NormalTrackingPolicy {
    fun movement(speedMetersPerSecond: Float): MovementState = when {
        !speedMetersPerSecond.isFinite() || speedMetersPerSecond < 0f -> MovementState.SLOW
        speedMetersPerSecond < 1f -> MovementState.STATIONARY
        speedMetersPerSecond > 5f -> MovementState.FAST
        else -> MovementState.SLOW
    }

    fun plan(
        movement: MovementState,
        power: TrackingPowerState,
        responsive: Boolean = false
    ): NormalTrackingPlan {
        val critical = power.batteryLevel in 0..15 && !power.charging
        val limited = power.powerSaving || (power.batteryLevel in 0..30 && !power.charging)
        if (limited) return NormalTrackingPlan(
            when (movement) {
                MovementState.STATIONARY -> if (critical && !responsive) 90_000L else 60_000L
                MovementState.SLOW -> 30_000L
                MovementState.FAST -> 15_000L
            }, false
        )
        if (power.charging) return NormalTrackingPlan(
            when (movement) {
                MovementState.STATIONARY -> 20_000L
                MovementState.SLOW -> 10_000L
                MovementState.FAST -> 5_000L
            }, movement == MovementState.FAST
        )
        return NormalTrackingPlan(
            when (movement) {
                MovementState.STATIONARY -> if (responsive) 30_000L else 45_000L
                MovementState.SLOW -> 15_000L
                MovementState.FAST -> 5_000L
            }, movement == MovementState.FAST
        )
    }
}

/** Speeding up takes effect immediately; slowing down needs two consecutive samples. */
class MovementHysteresis {
    var state: MovementState = MovementState.SLOW
        private set
    private var pending: MovementState? = null

    private fun rank(state: MovementState) = when (state) {
        MovementState.STATIONARY -> 0
        MovementState.SLOW -> 1
        MovementState.FAST -> 2
    }

    fun observe(next: MovementState): MovementState {
        if (next == state) {
            pending = null
        } else if (rank(next) > rank(state) || pending == next) {
            state = next
            pending = null
        } else {
            pending = next
        }
        return state
    }

    fun reset() {
        state = MovementState.SLOW
        pending = null
    }
}

/** Publication timing is separate from device sampling; never skip local motion/alert consumers. */
class LocationUploadCadence(
    private val heartbeatMillis: Long = 60_000L,
    private val minimumAttemptMillis: Long = 5_000L
) {
    private var lastAttemptAt: Long? = null
    private var lastSuccessAt: Long? = null

    fun shouldAttempt(now: Long, distanceMeters: Float?, accuracyMeters: Float): Boolean {
        val previousAttempt = lastAttemptAt
        if (previousAttempt != null && now - previousAttempt < minimumAttemptMillis) return false
        val previousSuccess = lastSuccessAt ?: return true
        if (now - previousSuccess >= heartbeatMillis) return true
        val threshold = (accuracyMeters / 2f).coerceIn(5f, 25f)
        return distanceMeters != null && distanceMeters.isFinite() && distanceMeters > threshold
    }

    fun markAttempt(now: Long) { lastAttemptAt = now }
    fun markSuccess(sampleTime: Long) { lastSuccessAt = sampleTime }
    fun reset() {
        lastAttemptAt = null
        lastSuccessAt = null
    }
}
