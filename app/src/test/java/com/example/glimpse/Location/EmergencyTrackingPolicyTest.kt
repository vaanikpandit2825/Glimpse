package com.example.glimpse.Location

import com.google.android.gms.location.Priority
import org.junit.Assert.assertEquals
import org.junit.Test

class EmergencyTrackingPolicyTest {
    @Test
    fun emergencyAlwaysUsesFiveSecondHighAccuracyTracking() {
        val engine = AdaptiveLocationEngine()
        for (battery in listOf(0, 15, 30, 50, 100)) {
            for (speed in listOf(0f, 1f, 5f, 25f, Float.NaN)) {
                assertEquals(
                    LocationStrategy(5_000L, Priority.PRIORITY_HIGH_ACCURACY),
                    engine.getStrategy(speed, battery, emergencyMode = true)
                )
            }
        }
    }
}
