package com.example.glimpse.domain

import org.junit.Assert.*
import org.junit.Test

class LocationReliabilityTest {
    @Test fun freshnessBoundaries() {
        assertEquals(Freshness.LIVE, Freshness.of(120_000L))
        assertEquals(Freshness.RECENT, Freshness.of(120_001L))
        assertEquals(Freshness.RECENT, Freshness.of(300_000L))
        assertEquals(Freshness.STALE, Freshness.of(300_001L))
    }

    @Test fun unavailableTimestampIsNeverLive() {
        assertNull(Freshness.age(null, 10_000L))
        assertNull(Freshness.age(10_000L, 0L))
        assertNull(Freshness.age(10_000L, 11_000L))
        assertEquals(Freshness.UNKNOWN, Freshness.of(Freshness.age(10_000L, null)))
    }

    @Test fun lastSeenKeepsRealAgeEvenWhileLive() {
        assertEquals("Live · 32 s ago", Freshness.detail(32_000L))
        assertEquals("Delayed · 3 min ago", Freshness.detail(180_000L))
        assertEquals("Last known · 6 min ago", Freshness.detail(360_000L))
        assertEquals("Location unavailable", Freshness.detail(null))
    }

    @Test fun rejectExpiredFutureOrMissingGpsFix() {
        assertEquals(30_000L, FixTiming.ageMillis(100_000L, 70_000L))
        assertNull(FixTiming.captureTime(1_000_000L, 100_000L, 69_999L))
        assertNull(FixTiming.captureTime(1_000_000L, 100_000L, 100_001L))
        assertNull(FixTiming.captureTime(1_000_000L, 100_000L, 0L))
    }

    @Test fun delayedTransmissionNeverRejuvenatesAnOldFix() {
        val captured = FixTiming.captureTime(1_000_000L, 100_000L, 90_000L)
        assertEquals(990_000L, captured)
        assertEquals(Freshness.STALE, Freshness.of(Freshness.age(1_400_000L, captured)))
    }

    @Test fun duplicateAndOutOfOrderFixAreNotRepublished() {
        assertTrue(FixTiming.newerThanLastAttempt(100_000L, null))
        assertFalse(FixTiming.newerThanLastAttempt(100_000L, 100_000L))
        assertFalse(FixTiming.newerThanLastAttempt(99_000L, 100_000L))
        assertTrue(FixTiming.newerThanLastAttempt(100_001L, 100_000L))
    }
}
