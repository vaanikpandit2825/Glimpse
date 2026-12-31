package com.example.glimpse.Location

import android.content.Context
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.SharingGate
import com.google.firebase.auth.FirebaseAuth

/**
 * One normal-mode fused-location request for Home and the opt-in foreground service.
 * All methods are called on the main thread (Compose, Android service, tracker callback).
 * SOS has its own tracker and does not use this session or its publication throttle.
 */
object NormalLocationSession {
    private data class Consumer(val owner: Any, val uid: String, val deliver: (Location) -> Unit)
    private var home: Consumer? = null
    private var service: Consumer? = null
    private var tracker: AdaptiveLocationTracker? = null

    fun attachHome(context: Context, owner: Any, onFix: (Location) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        home = Consumer(owner, uid, onFix)
        AppVisibility.homeActive = true
        startIfNeeded(context.applicationContext)
    }

    fun detachHome(owner: Any) {
        if (home?.owner !== owner) return
        home = null
        AppVisibility.homeActive = false
        stopIfIdle()
    }

    fun attachService(context: Context, owner: Any, onFix: (Location) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        service = Consumer(owner, uid, onFix)
        startIfNeeded(context.applicationContext)
    }

    fun detachService(owner: Any) {
        if (service?.owner !== owner) return
        service = null
        stopIfIdle()
    }

    private fun startIfNeeded(context: Context) {
        if (tracker != null) return
        val newTracker = AdaptiveLocationTracker(LocationRepository(context), AdaptiveLocationEngine())
        tracker = newTracker
        newTracker.startNormalTracking(
            powerProvider = { readPower(context) },
            responsiveProvider = {
                com.example.glimpse.trips.TripSession.isActive() ||
                    com.example.glimpse.journey.JourneyEngine.isActive() ||
                    SharingPreferences.isPlaceAlertsEnabled(context) ||
                    SharingPreferences.isSpeedAlertsEnabled(context) ||
                    com.example.glimpse.timeline.TimelineStore.isEnabled(context)
            },
            onLocationReceived = { fix ->
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    // Only one consumer feeds private features, even while both are attached.
                    val active = home?.takeIf { it.uid == uid } ?: service?.takeIf { it.uid == uid }
                    active?.deliver?.invoke(fix)
                }
            }
        )
    }

    private fun stopIfIdle() {
        if (home != null || service != null) return
        tracker?.stop()
        tracker = null
        // Do not discard an already in-flight write. A later subscription shares its throttle.
    }

    private fun readPower(context: Context): TrackingPowerState = try {
        val battery = context.getSystemService(BatteryManager::class.java)
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 } ?: 100
        val charging = battery?.isCharging == true
        val saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        TrackingPowerState(level, charging, saver)
    } catch (_: Exception) {
        TrackingPowerState(30, powerSaving = true)
    }
}

/** Write only after a meaningful movement or heartbeat; keep the existing privacy gate on every write. */
object NormalLocationPublisher {
    private val cadence = LocationUploadCadence()
    private val repository by lazy { FirebaseRepository() }
    private var uid: String? = null
    private var lastSent: Location? = null
    private var pending = false
    private var generation = 0L

    fun publish(context: Context, accountUid: String, fix: Location) {
        if (FirebaseAuth.getInstance().currentUser?.uid != accountUid) return
        if (uid != accountUid) reset(accountUid)
        SharingGate.ensureStarted()
        if (!SharingGate.canShare()) {
            // Retain the original clear-on-privacy behavior, and allow a fresh fix on re-enable.
            SharingGate.clearPositionOnce(accountUid)
            reset(accountUid)
            return
        }
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite() ||
            fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0 ||
            !fix.hasAccuracy() || !fix.accuracy.isFinite() || fix.accuracy !in 0f..50f
        ) return
        if (!online(context) || pending) return
        val now = SystemClock.elapsedRealtime()
        val sampleTime = fix.elapsedRealtimeNanos / 1_000_000L
        if (sampleTime <= 0L || now - sampleTime !in 0L..30_000L) return
        val distance = lastSent?.distanceTo(fix)
        if (!cadence.shouldAttempt(now, distance, fix.accuracy)) return

        val candidate = Location(fix)
        val token = generation
        pending = true
        cadence.markAttempt(now)
        repository.updateLocation(
            uid = accountUid,
            latitude = candidate.latitude,
            longitude = candidate.longitude,
            onSuccess = {
                if (token == generation) {
                    pending = false
                    if (FirebaseAuth.getInstance().currentUser?.uid == accountUid && SharingGate.canShare()) {
                        lastSent = candidate
                        cadence.markSuccess(sampleTime)
                    } else {
                        reset(accountUid)
                    }
                }
            },
            onFailure = {
                if (token == generation) pending = false
            }
        )
    }

    private fun reset(nextUid: String) {
        generation++
        uid = nextUid
        lastSent = null
        pending = false
        cadence.reset()
    }

    private fun online(context: Context): Boolean = try {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val capabilities = network?.let { manager.getNetworkCapabilities(it) }
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (_: Exception) {
        // If a device does not expose network state, the Firebase SDK remains authoritative.
        true
    }
}
