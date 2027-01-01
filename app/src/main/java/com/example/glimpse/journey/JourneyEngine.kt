package com.example.glimpse.journey

import android.content.Context
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.auth.EmailOtpBackend
import com.example.glimpse.domain.ArrivalDetector
import com.example.glimpse.domain.FixTiming
import com.example.glimpse.domain.GpsPoint
import com.example.glimpse.firebase.LocationConnectivity
import com.example.glimpse.firebase.ServerClock
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveJourney(
    val id: String,
    val destinationName: String,
    val destLat: Double,
    val destLng: Double,
    val radius: Double,
    val expectedBy: Long,
    val overdueReported: Boolean = false,
    val pendingStatus: String? = null
)

/** One account-scoped journey. Persist intent BEFORE trying a remote status transition.
 * Entry points and Firebase/location callbacks run on the main thread.
 */
object JourneyEngine {
    private val auth get() = FirebaseAuth.getInstance()
    private val repository by lazy { JourneyRepository() }
    private val handler = Handler(Looper.getMainLooper())
    private val _active = MutableStateFlow<ActiveJourney?>(null)
    val active: StateFlow<ActiveJourney?> = _active.asStateFlow()
    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()
    private var app: Context? = null
    private var owner: String? = null
    private var detector: ArrivalDetector? = null
    private var lastFix = 0L
    private var generation = 0L
    private var inFlight = false
    private var failures = 0
    private var stopConnection: (() -> Unit)? = null
    private var observingAuth = false
    private var foreground = false
    private val retry = Runnable { flush() }

    private fun verifiedUid(): String? {
        val user = auth.currentUser ?: return null
        if (EmailOtpBackend.isEnabledForProject() && !user.isEmailVerified) return null
        return user.uid.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
    }

    fun isActive() = JourneyRecoveryPolicy.sameOwner(owner, verifiedUid()) && _active.value != null

    fun onResume(context: Context) {
        foreground = true
        restore(context)
        if (isActive()) LocationSharingService.syncRunning(context)
    }

    fun onPause() { foreground = false }

    fun restore(context: Context) {
        app = context.applicationContext
        if (!observingAuth) {
            observingAuth = true
            auth.addIdTokenListener(FirebaseAuth.IdTokenListener {
                val changed = owner != verifiedUid()
                bindAccount()
                if (changed && foreground && isActive()) app?.let { LocationSharingService.syncRunning(it) }
            })
        }
        bindAccount()
    }

    private fun bindAccount() {
        val uid = verifiedUid()
        if (uid == owner) return
        generation++
        handler.removeCallbacks(retry)
        stopConnection?.invoke()
        stopConnection = null
        owner = uid
        inFlight = false
        failures = 0
        detector = null
        lastFix = 0L
        _active.value = null
        _syncMessage.value = null
        val context = app ?: return
        if (uid == null) return
        val j = try {
            val p = prefs(context, uid)
            val id = p.getString("id", null) ?: return
            val pending = p.getString("pending", null)
            ActiveJourney(id, p.getString("name", "").orEmpty(),
                Double.fromBits(p.getLong("lat", 0L)),
                Double.fromBits(p.getLong("lng", 0L)),
                Double.fromBits(p.getLong("radius", 0L)),
                p.getLong("expectedBy", 0L), p.getBoolean("overdue", false), pending)
        } catch (_: Exception) {
            _syncMessage.value = "Could not read the saved journey on this device."
            return
        }
        if (!j.id.matches(Regex("[A-Za-z0-9_-]{1,128}")) ||
            !j.destLat.isFinite() || j.destLat !in -90.0..90.0 ||
            !j.destLng.isFinite() || j.destLng !in -180.0..180.0 ||
            j.radius !in 50.0..2000.0 || j.expectedBy <= 0 ||
            (j.pendingStatus != null && j.pendingStatus != "overdue" && !JourneyRecoveryPolicy.terminal(j.pendingStatus))) {
            _syncMessage.value = "Saved journey data is invalid. Check your journey history."
            return
        }
        if (j.pendingStatus == null && (ServerClock.synchronizedNow()?.let { it - j.expectedBy > 86_400_000L } == true)) {
            prefs(context, uid).edit().clear().commit()
            return
        }
        activate(j)
    }

    fun begin(context: Context, journey: ActiveJourney, expectedOwner: String): Boolean {
        restore(context)
        val uid = verifiedUid() ?: return false
        if (uid != expectedOwner || owner != uid || _active.value != null) return false
        if (!persist(uid, journey)) {
            _syncMessage.value = "Journey started on server, but this device could not save it. Check history before starting again."
            // Keep monitoring the confirmed active journey in memory; warn about persistence.
            activate(journey)
            LocationSharingService.syncRunning(context)
            return false
        }
        _syncMessage.value = null
        activate(journey)
        LocationSharingService.syncRunning(context)
        return true
    }

    private fun activate(j: ActiveJourney) {
        _active.value = j
        detector = ArrivalDetector(j.destLat, j.destLng, j.radius)
        lastFix = 0L
        if (stopConnection == null) {
            stopConnection = LocationConnectivity.observe { connected ->
                handler.removeCallbacks(retry)
                if (connected) {
                    failures = 0
                    flush()
                }
            }
        }
        flush()
    }

    fun onLocation(context: Context, location: Location) {
        if (!isActive()) return
        val journey = _active.value ?: return
        if (JourneyRecoveryPolicy.terminal(journey.pendingStatus)) return
        val elapsed = location.elapsedRealtimeNanos / 1_000_000L
        if (elapsed <= lastFix || FixTiming.ageMillis(SystemClock.elapsedRealtime(), elapsed) == null) return
        lastFix = elapsed
        val point = GpsPoint(location.latitude, location.longitude, elapsed,
            if (location.hasAccuracy()) location.accuracy.takeIf { it.isFinite() && it > 0f } else null)
        if (detector?.onFix(point) == true) {
            finish(context, "arrived")
        } else if (!journey.overdueReported && journey.pendingStatus == null &&
            ServerClock.synchronizedNow()?.let { it > journey.expectedBy } == true) {
            request("overdue")
        }
    }

    fun finish(context: Context, status: String) {
        if (JourneyRecoveryPolicy.terminal(status)) request(status)
    }

    private fun request(status: String) {
        if (!isActive()) return
        val uid = owner ?: return
        val j = _active.value ?: return
        val pending = JourneyRecoveryPolicy.merge(j.pendingStatus, status)
        if (pending == j.pendingStatus) return
        val updated = j.copy(pendingStatus = pending)
        if (!persist(uid, updated)) {
            _syncMessage.value = "Could not save the status on this device. Please try again."
            return
        }
        _active.value = updated
        _syncMessage.value = null
        flush()
    }

    private fun flush() {
        val uid = owner ?: return
        val j = _active.value ?: return
        val status = j.pendingStatus ?: return
        if (!isActive() || !LocationConnectivity.connected || inFlight) return
        handler.removeCallbacks(retry)
        val epoch = generation
        inFlight = true
        repository.syncStatus(uid, j.id, status) { result ->
            if (epoch != generation || !JourneyRecoveryPolicy.sameOwner(uid, verifiedUid())) return@syncStatus
            inFlight = false
            val current = _active.value ?: return@syncStatus
            if (current.id != j.id) return@syncStatus
            when (result) {
                JourneyRepository.SyncResult.RETRY -> {
                    _syncMessage.value = "Journey sync not confirmed. Retrying when connected."
                    if (LocationConnectivity.connected)
                        handler.postDelayed(retry, JourneyRecoveryPolicy.retryDelayMs(++failures))
                }
                JourneyRepository.SyncResult.APPLIED, JourneyRepository.SyncResult.SUPERSEDED -> {
                    failures = 0
                    if (JourneyRecoveryPolicy.terminal(status) || result == JourneyRepository.SyncResult.SUPERSEDED) {
                        // Do not lose the pending record unless clearing it was durable.
                        if (!clear(uid)) {
                            _syncMessage.value = "Status checked on server, but device cleanup failed. Retrying."
                            handler.postDelayed(retry, JourneyRecoveryPolicy.retryDelayMs(++failures))
                            return@syncStatus
                        }
                        _active.value = null
                        detector = null
                        stopConnection?.invoke()
                        stopConnection = null
                        _syncMessage.value = if (result == JourneyRepository.SyncResult.SUPERSEDED)
                            "Journey already ended on the server. Check its history." else
                            "Journey status synced. Contact delivery is not confirmed."
                        app?.let { LocationSharingService.syncRunning(it) }
                    } else {
                        // A user can choose arrival/cancellation while an overdue write is in flight.
                        val updated = current.copy(overdueReported = true,
                            pendingStatus = current.pendingStatus.takeUnless { it == status })
                        if (!persist(uid, updated)) {
                            _syncMessage.value = "Status synced, but the device could not save confirmation. Retrying."
                            handler.postDelayed(retry, JourneyRecoveryPolicy.retryDelayMs(++failures))
                            return@syncStatus
                        }
                        _active.value = updated
                        _syncMessage.value = null
                        flush()
                    }
                }
            }
        }
    }

    private fun prefs(context: Context, uid: String) =
        context.getSharedPreferences("glimpse_journey_account_$uid", Context.MODE_PRIVATE)

    private fun persist(uid: String, j: ActiveJourney): Boolean = try {
        val context = app ?: error("No app context")
        prefs(context, uid).edit()
            .putString("id", j.id).putString("name", j.destinationName)
            .putLong("lat", j.destLat.toBits()).putLong("lng", j.destLng.toBits())
            .putLong("radius", j.radius.toBits()).putLong("expectedBy", j.expectedBy)
            .putBoolean("overdue", j.overdueReported).putString("pending", j.pendingStatus)
            .commit()
    } catch (_: Exception) { false }

    private fun clear(uid: String): Boolean = try {
        val context = app ?: error("No app context")
        prefs(context, uid).edit().clear().commit()
    } catch (_: Exception) { false }
}
