package com.example.glimpse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {

    private fun p(lat: Double, lon: Double, t: Long, acc: Float? = 5f) = GpsPoint(lat, lon, t, acc)

    // ~111.2 km per degree of latitude
    @Test fun haversineOneDegreeLatitude() {
        val d = GeoMath.distanceMeters(0.0, 10.0, 1.0, 10.0)
        assertEquals(111_195.0, d, 200.0)
    }

    @Test fun tripAccumulatesDistanceDurationAndSpeeds() {
        val t = TripAccumulator()
        // move north ~111 m every 10 s => ~11.1 m/s
        for (i in 0..5) assertTrue(t.add(p(12.0 + i * 0.001, 77.0, i * 10_000L)))
        val s = t.stats()
        assertEquals(555.0, s.distanceMeters, 15.0)
        assertEquals(50_000L, s.durationMs)
        assertEquals(11.1, s.averageSpeedMps, 0.5)
        assertEquals(11.1, s.topSpeedMps, 0.5)
    }

    @Test fun tripRejectsGpsJumpAndBadAccuracyAndOutOfOrder() {
        val t = TripAccumulator()
        assertTrue(t.add(p(12.0, 77.0, 0)))
        assertFalse("jump of ~110 km in 1 s", t.add(p(13.0, 77.0, 1_000)))
        assertFalse("accuracy 200 m", t.add(p(12.001, 77.0, 10_000, 200f)))
        assertFalse("unknown accuracy", t.add(p(12.001, 77.0, 10_000, null)))
        assertTrue(t.add(p(12.001, 77.0, 20_000)))
        assertFalse("older timestamp", t.add(p(12.002, 77.0, 15_000)))
        assertFalse("0,0 null island", t.add(p(0.0, 0.0, 30_000)))
        assertEquals(111.0, t.stats().distanceMeters, 5.0)
    }

    @Test fun tripIgnoresStationaryJitter() {
        val t = TripAccumulator()
        t.add(p(12.0, 77.0, 0))
        for (i in 1..30) t.add(p(12.0 + (i % 2) * 0.00004, 77.0, i * 5_000L)) // ~4 m wobble
        assertEquals(0.0, t.stats().distanceMeters, 0.001)
    }

    @Test fun speedAlertNeedsSustainedAccurateOverspeed() {
        val e = SpeedAlertEvaluator(thresholdMps = 25.0)
        assertFalse("single spike", e.onFix(0, 40.0, 5f))
        assertFalse("spike then normal", e.onFix(2_000, 10.0, 5f))
        assertFalse(e.onFix(10_000, 30.0, 5f))
        assertFalse("inaccurate fix ignored", e.onFix(15_000, 30.0, 80f))
        assertFalse(e.onFix(18_000, 30.0, 5f))
        assertTrue("sustained 10 s", e.onFix(20_000, 30.0, 5f))
        assertFalse("cooldown", e.onFix(40_000, 30.0, 5f))
        assertFalse("impossible reading", e.onFix(50_000, 500.0, 5f))
    }

    @Test fun speedAlertResetsWhenSpeedDrops() {
        val e = SpeedAlertEvaluator(thresholdMps = 25.0)
        e.onFix(0, 30.0, 5f)
        e.onFix(6_000, 20.0, 5f)       // dropped: timer resets
        assertFalse(e.onFix(12_000, 30.0, 5f))
        assertTrue(e.onFix(22_000, 30.0, 5f))
    }

    private val lat = 12.9716
    private val lon = 77.5946
    private fun nearby(meters: Double, t: Long, acc: Float = 10f) =
        p(lat + meters / 111_195.0, lon, t, acc)

    @Test fun geofenceEmitsEnterAndLeaveOnceAndDebounces() {
        val g = GeofenceTracker(lat, lon, radiusMeters = 100.0)
        assertNull("first fix sets state silently", g.onFix(nearby(500.0, 0)))
        assertNull("one inside fix not enough", g.onFix(nearby(10.0, 1)))
        assertEquals(GeofenceEvent.ENTERED, g.onFix(nearby(10.0, 2)))
        assertNull("no duplicate while inside", g.onFix(nearby(20.0, 3)))
        assertNull("boundary wobble ignored", g.onFix(nearby(115.0, 4)))
        assertNull(g.onFix(nearby(95.0, 5)))
        assertNull("one outside fix not enough", g.onFix(nearby(300.0, 6)))
        assertEquals(GeofenceEvent.LEFT, g.onFix(nearby(300.0, 7)))
        assertNull("no duplicate while outside", g.onFix(nearby(400.0, 8)))
    }

    @Test fun geofenceIgnoresInaccurateFixes() {
        val g = GeofenceTracker(lat, lon, 100.0)
        g.onFix(nearby(500.0, 0))
        assertNull(g.onFix(nearby(5.0, 1, acc = 500f)))
        assertNull(g.onFix(nearby(5.0, 2, acc = 500f)))
        assertNull(g.onFix(nearby(5.0, 3, acc = 500f)))
    }

    @Test fun tripStateSurvivesExportAndRestore() {
        val a = TripAccumulator()
        for (i in 0..3) a.add(p(12.0 + i * 0.001, 77.0, i * 10_000L))
        val state = a.exportState()!!
        val b = TripAccumulator()
        assertTrue(b.restoreState(state))
        assertEquals(a.stats().distanceMeters, b.stats().distanceMeters, 0.001)
        assertTrue(b.add(p(12.004, 77.0, 40_000L)))
        assertFalse("garbage state rejected", TripAccumulator().restoreState("nonsense"))
    }

    @Test fun arrivalNeedsTwoAccurateFixesInside() {
        val d = ArrivalDetector(lat, lon, 150.0)
        assertFalse(d.onFix(nearby(400.0, 0)))
        assertFalse("first inside fix", d.onFix(nearby(50.0, 1)))
        assertFalse("inaccurate fix ignored", d.onFix(nearby(10.0, 2, acc = 400f)))
        assertTrue("second inside fix", d.onFix(nearby(40.0, 3)))
    }

    @Test fun arrivalStreakResetsWhenLeaving() {
        val d = ArrivalDetector(lat, lon, 150.0)
        assertFalse(d.onFix(nearby(50.0, 0)))
        assertFalse(d.onFix(nearby(500.0, 1)))
        assertFalse(d.onFix(nearby(50.0, 2)))
        assertTrue(d.onFix(nearby(50.0, 3)))
    }

    @Test fun quietHoursWrapPastMidnight() {
        val start = 22 * 60
        val end = 7 * 60
        assertTrue(QuietHours.isQuiet(23 * 60, start, end))
        assertTrue(QuietHours.isQuiet(0, start, end))
        assertTrue(QuietHours.isQuiet(6 * 60 + 59, start, end))
        assertFalse(QuietHours.isQuiet(7 * 60, start, end))
        assertFalse(QuietHours.isQuiet(12 * 60, start, end))
        assertTrue(QuietHours.isQuiet(22 * 60, start, end))
        assertTrue(QuietHours.isQuiet(3 * 60, 0, 8 * 60))
        assertFalse(QuietHours.isQuiet(9 * 60, 0, 8 * 60))
        assertFalse("equal bounds means off", QuietHours.isQuiet(5 * 60, 5 * 60, 5 * 60))
    }

    @Test fun timelineBuildsStaysAndNamesSavedPlaces() {
        val home = NamedPlace("Home", 12.0, 77.0, 150.0)
        val pts = mutableListOf<GpsPoint>()
        for (i in 0..4) pts += p(12.0 + i * 0.00001, 77.0, i * 5 * 60_000L) // ~20 min at home
        for (i in 0..2) pts += p(12.02 + i * 0.01, 77.0, 30 * 60_000L + i * 60_000L) // moving
        for (i in 0..3) pts += p(12.2, 77.2, 60 * 60_000L + i * 5 * 60_000L) // 15 min elsewhere
        val v = TimelineBuilder.build(pts, listOf(home))
        assertEquals(2, v.size)
        assertEquals("Home", v[0].placeName)
        assertNull(v[1].placeName)
        assertEquals(20 * 60_000L, v[0].endMs - v[0].startMs)
    }

    @Test fun timelineIgnoresShortStopsAndBadFixes() {
        val pts = listOf(
            p(12.0, 77.0, 0L), p(12.0, 77.0, 5 * 60_000L), // only 5 min: not a stay
            p(12.5, 77.5, 6 * 60_000L, acc = 500f), // inaccurate: ignored
            p(0.0, 0.0, 7 * 60_000L) // invalid: ignored
        )
        assertTrue(TimelineBuilder.build(pts, emptyList()).isEmpty())
    }

    @Test fun serverClockAppliesOffsetBothWays() {
        // Phone clock 10 minutes slow: the server is ahead, so the offset is positive.
        assertEquals(1_600_000L, com.example.glimpse.firebase.ServerClock.applyOffset(1_000_000L, 600_000L))
        // Phone clock 2 minutes fast: negative offset brings it back.
        assertEquals(880_000L, com.example.glimpse.firebase.ServerClock.applyOffset(1_000_000L, -120_000L))
    }

    @Test fun freshnessBuckets() {
        assertEquals(Freshness.UNKNOWN, Freshness.of(null))
        assertEquals(Freshness.UNKNOWN, Freshness.of(-5))
        assertEquals(Freshness.LIVE, Freshness.of(90_000))
        assertEquals(Freshness.RECENT, Freshness.of(3 * 60_000L))
        assertEquals(Freshness.STALE, Freshness.of(10 * 60_000L))
        assertEquals(Freshness.STALE, Freshness.of(40 * 60_000L))
        assertEquals("Live", Freshness.label(30_000))
        assertEquals("Delayed", Freshness.label(3 * 60_000L))
        assertEquals("Last known", Freshness.label(10 * 60_000L))
        assertEquals("10 min ago", Freshness.elapsedLabel(10 * 60_000L))
        assertEquals("3 h ago", Freshness.elapsedLabel(3 * 3_600_000L))
        assertEquals("2 d ago", Freshness.elapsedLabel(2 * 86_400_000L))
        assertEquals("Location unavailable", Freshness.label(null))
    }

    @Test fun initialsFallbacks() {
        assertEquals("AS", com.example.glimpse.ui.designsystem.initialsOf("asha  sharma kumar"))
        assertEquals("V", com.example.glimpse.ui.designsystem.initialsOf("vaanik"))
        assertEquals("?", com.example.glimpse.ui.designsystem.initialsOf("   "))
    }

    @Test fun activityFeedMergesNewestFirstAndDropsUndated() {
        val feed = ActivityFeed.merge(
            listOf(
                listOf(ActivityFeed.place("Home", "arrived", 300), ActivityFeed.place("", "left", 100)),
                listOf(ActivityFeed.speed(91.4, 80, 200)),
                listOf(ActivityFeed.journey("College", "overdue", 400), ActivityFeed.meetup("Dinner", "active", 0))
            )
        )
        assertEquals(listOf(400L, 300L, 200L, 100L), feed.map { it.timeMs })
        assertEquals("Arrived at Home", feed[1].title)
        assertEquals("Did not arrive on time", feed[0].detail)
        assertEquals("Left a saved place", feed[3].title)
        assertEquals("Speed alert: 91 km/h", feed[2].title)
        assertEquals(2, ActivityFeed.merge(listOf(feed), limit = 2).size)
    }

    @Test fun authErrorsAreHumanReadable() {
        val e = com.example.glimpse.auth.AuthErrors
        assertEquals("No connection. Check your internet and try again.", e.login("ERROR_INVALID_CREDENTIAL", true))
        assertEquals(e.login("ERROR_INVALID_CREDENTIAL", false), e.login("ERROR_WRONG_PASSWORD", false))
        assertEquals(e.login("ERROR_INVALID_CREDENTIAL", false), e.login("ERROR_INVALID_LOGIN_CREDENTIALS", false))
        assertEquals("That email address doesn't look right.", e.login("ERROR_INVALID_EMAIL", false))
        assertEquals("Couldn't sign in. Try again in a moment.", e.login(null, false))
        assertEquals("Couldn't send the reset email. Try again in a moment.", e.reset("ERROR_USER_NOT_FOUND", false))
    }

    @Test fun signupErrorsAreHumanReadable() {
        val e = com.example.glimpse.auth.AuthErrors
        assertEquals("An account with this email already exists. Try signing in instead.", e.signup("ERROR_EMAIL_ALREADY_IN_USE", false))
        assertEquals("Choose a stronger password (at least 6 characters).", e.signup("ERROR_WEAK_PASSWORD", false))
        assertEquals("No connection. Check your internet and try again.", e.signup(null, true))
        assertEquals("Couldn't create your account. Try again in a moment.", e.signup("ERROR_SOMETHING", false))
    }

    @Test fun glimpseCodeCleaningAndValidation() {
        assertEquals("AB12CD34", GlimpseCode.clean("ab12-cd34 zz"))
        assertEquals("AB12CD34", GlimpseCode.normalize(" ab12cd34 "))
        assertEquals(null, GlimpseCode.normalize("AB12CD3"))
        assertEquals(null, GlimpseCode.normalize("AB12CD3!"))
        assertEquals(null, GlimpseCode.normalize("https://evil.example/AB12CD34"))
    }
}
