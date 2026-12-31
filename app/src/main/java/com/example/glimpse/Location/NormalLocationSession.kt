package com.example.glimpse.Location

import android.content.Context
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import com.example.glimpse.domain.FixTiming
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.LocationConnectivity
import com.example.glimpse.firebase.ServerClock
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
    private var stopConnectionObserver: (() -> Unit)? = null
    private var stopDeviceObserver: (() -> Unit)? = null

    fun attachHome(context: Context, owner: Any, onFix: (Location) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        home = Consumer(owner, uid, onFix)
        AppVisibility.homeActive = true
        ensureObservers(context.applicationContext)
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
        ensureObservers(context.applicationContext)
        startIfNeeded(context.applicationContext)
    }

    fun detachService(owner: Any) {
        if (service?.owner !== owner) return
        service = null
        stopIfIdle()
    }

    private fun ensureObservers(context: Context) {
        if (stopDeviceObserver == null) {
            stopDeviceObserver = LocationAvailability.observe(context) { enabled ->
                if (enabled) startIfNeeded(context) else stopTracker()
            }
        }
        if (stopConnectionObserver == null) {
            var previous: Boolean? = null
            stopConnectionObserver = LocationConnectivity.observe { connected ->
                // Obtain a new fix instead of replaying the last offline sample.
                if (connected && previous == false) {
                    NormalLocationPublisher.onReconnected()
                    stopTracker()
                    startIfNeeded(context)
                }
                previous = connected
            }
        }
    }

    private fun startIfNeeded(context: Context) {
        if (tracker != null || (home == null && service == null) ||
            !LocationAvailability.enabled(context) || !LocationSharingService.hasPermission(context)
        ) return
        val newTracker = AdaptiveLocationTracker(LocationRepository(context), AdaptiveLocationEngine())
        tracker = newTracker
        try { newTracker.startNormalTracking(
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
                if (uid != null && LocationAvailability.enabled(context) &&
                    LocationSharingService.hasPermission(context)) {
                    // Only one consumer feeds private features, even while both are attached.
                    val active = home?.takeIf { it.uid == uid } ?: service?.takeIf { it.uid == uid }
                    active?.deliver?.invoke(fix)
                }
            }
        ) } catch (_: SecurityException) {
            stopTracker()
        }
    }

    private fun stopIfIdle() {
        if (home != null || service != null) return
        stopTracker()
        stopConnectionObserver?.invoke()
        stopConnectionObserver = null
        stopDeviceObserver?.invoke()
        stopDeviceObserver = null
        // Do not discard an already in-flight write. A later subscription shares its throttle.
    }

    private fun stopTracker() {
        tracker?.stop()
        tracker = null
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
    private var lastAttemptSample: Long? = null
    private var freshUploadNeeded = true

    fun onReconnected() { freshUploadNeeded = true }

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
        if (!LocationAvailability.enabled(context) || !LocationSharingService.hasPermission(context) ||
            !LocationAvailability.usableFix(fix) || !LocationConnectivity.connected ||
            !online(context) || pending
        ) return
        val now = SystemClock.elapsedRealtime()
        val sampleTime = fix.elapsedRealtimeNanos / 1_000_000L
        if (!FixTiming.newerThanLastAttempt(sampleTime, lastAttemptSample)) return
        val serverNow = ServerClock.synchronizedNow() ?: return
        val capturedAt = FixTiming.captureTime(serverNow, now, sampleTime) ?: return
        val distance = lastSent?.distanceTo(fix)
        if (!freshUploadNeeded && !cadence.shouldAttempt(now, distance, fix.accuracy)) return

        val candidate = Location(fix)
        val token = generation
        pending = true
        lastAttemptSample = sampleTime
        freshUploadNeeded = false
        cadence.markAttempt(now)
        repository.updateNormalLocation(
            uid = accountUid,
            latitude = candidate.latitude,
            longitude = candidate.longitude,
            capturedAtMillis = capturedAt,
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
        lastAttemptSample = null
        freshUploadNeeded = true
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
