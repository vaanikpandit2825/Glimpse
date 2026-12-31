package com.example.glimpse.Location

import org.junit.Assert.*
import org.junit.Test

class NormalTrackingPolicyTest {
    @Test fun normalIntervals() {
        val power = TrackingPowerState(65)
        assertEquals(45_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, power).intervalMillis)
        assertEquals(15_000L, NormalTrackingPolicy.plan(MovementState.SLOW, power).intervalMillis)
        assertEquals(NormalTrackingPlan(5_000L, true), NormalTrackingPolicy.plan(MovementState.FAST, power))
    }

    @Test fun lowBatteryAndCriticalIdle() {
        assertEquals(60_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, TrackingPowerState(30)).intervalMillis)
        assertEquals(90_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, TrackingPowerState(15)).intervalMillis)
        assertEquals(NormalTrackingPlan(15_000L, false), NormalTrackingPolicy.plan(MovementState.FAST, TrackingPowerState(10)))
    }

    @Test fun activeFeaturesNeverGetNewCriticalIdleDelay() {
        assertEquals(60_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, TrackingPowerState(10), responsive = true).intervalMillis)
        assertEquals(30_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, TrackingPowerState(65), responsive = true).intervalMillis)
    }

    @Test fun chargingAndPowerSaver() {
        assertEquals(20_000L, NormalTrackingPolicy.plan(MovementState.STATIONARY, TrackingPowerState(10, charging = true)).intervalMillis)
        assertEquals(10_000L, NormalTrackingPolicy.plan(MovementState.SLOW, TrackingPowerState(10, charging = true)).intervalMillis)
        assertEquals(NormalTrackingPlan(15_000L, false),
            NormalTrackingPolicy.plan(MovementState.FAST, TrackingPowerState(90, charging = true, powerSaving = true)))
    }

    @Test fun movementBoundsAndUnknown() {
        assertEquals(MovementState.STATIONARY, NormalTrackingPolicy.movement(0.99f))
        assertEquals(MovementState.SLOW, NormalTrackingPolicy.movement(1f))
        assertEquals(MovementState.SLOW, NormalTrackingPolicy.movement(5f))
        assertEquals(MovementState.FAST, NormalTrackingPolicy.movement(5.01f))
        assertEquals(MovementState.SLOW, NormalTrackingPolicy.movement(Float.NaN))
    }

    @Test fun hysteresisSpeedsUpImmediatelyAndSlowsAfterTwo() {
        val motion = MovementHysteresis()
        assertEquals(MovementState.FAST, motion.observe(MovementState.FAST))
        assertEquals(MovementState.FAST, motion.observe(MovementState.SLOW))
        assertEquals(MovementState.FAST, motion.observe(MovementState.FAST))
        assertEquals(MovementState.FAST, motion.observe(MovementState.STATIONARY))
        assertEquals(MovementState.STATIONARY, motion.observe(MovementState.STATIONARY))
        assertEquals(MovementState.SLOW, motion.observe(MovementState.SLOW))
        motion.reset()
        assertEquals(MovementState.SLOW, motion.state)
    }

    @Test fun firstWriteMovementThresholdAndHeartbeat() {
        val cadence = LocationUploadCadence()
        assertTrue(cadence.shouldAttempt(1000, null, 8f))
        cadence.markAttempt(1000)
        cadence.markSuccess(1000)
        assertFalse(cadence.shouldAttempt(5999, 40f, 8f))
        assertFalse(cadence.shouldAttempt(6000, 5f, 8f))
        assertTrue(cadence.shouldAttempt(6000, 6f, 8f))
        assertFalse(cadence.shouldAttempt(6000, 9f, 20f))
        assertFalse(cadence.shouldAttempt(60_999, 0f, 8f))
        assertTrue(cadence.shouldAttempt(61_000, 0f, 8f))
    }

    @Test fun failuresAreNotRecordedAsSuccess() {
        val cadence = LocationUploadCadence()
        cadence.markAttempt(1000)
        assertFalse(cadence.shouldAttempt(2000, null, 8f))
        assertTrue(cadence.shouldAttempt(6000, null, 8f))
        cadence.markSuccess(1000)
        cadence.reset()
        assertTrue(cadence.shouldAttempt(1001, null, 8f))
    }
}
