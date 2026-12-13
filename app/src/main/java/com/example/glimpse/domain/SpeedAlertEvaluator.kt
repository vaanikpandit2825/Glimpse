package com.example.glimpse.domain

/**
 * Fires once when speed stays above a threshold for [sustainedMs] using accurate fixes only,
 * then stays quiet for [cooldownMs]. A single noisy reading can never trigger it.
 */
class SpeedAlertEvaluator(
    private val thresholdMps: Double,
    private val sustainedMs: Long = 10_000L,
    private val cooldownMs: Long = 5 * 60_000L,
    private val maxAccuracyMeters: Float = 30f,
    private val maxPlausibleSpeedMps: Double = 90.0
) {
    private var overSinceMs: Long? = null
    private var lastAlertMs: Long? = null

    fun onFix(timeMs: Long, speedMps: Double, accuracyMeters: Float?): Boolean {
        if (!speedMps.isFinite() || speedMps < 0 || speedMps > maxPlausibleSpeedMps) return false
        if (accuracyMeters == null || accuracyMeters > maxAccuracyMeters) return false

        if (speedMps <= thresholdMps) {
            overSinceMs = null
            return false
        }
        val since = overSinceMs ?: timeMs.also { overSinceMs = it }
        if (timeMs - since < sustainedMs) return false

        val last = lastAlertMs
        if (last != null && timeMs - last < cooldownMs) return false

        lastAlertMs = timeMs
        overSinceMs = null
        return true
    }
}
