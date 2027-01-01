package com.example.glimpse.Location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.example.glimpse.domain.FixTiming
import com.example.glimpse.firebase.ServerClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.glimpse.MainActivity
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
class SosLocationService : Service() {
    companion object {
        private const val CHANNEL_ID = "glimpse_emergency_tracking"
        private const val NOTIFICATION_ID = 9101
        private const val EXTRA_SENDER_UID = "senderUid"
        private const val EXTRA_EVENT_ID = "eventId"
        private const val RETRY_INTERVAL = 5000L
        private const val LOCATION_MAX_AGE = 30000L
        private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
        fun start(
            context: Context,
            senderUid: String,
            eventId: String
        ): Boolean {
            if (
                !validKey.matches(senderUid) ||
                !validKey.matches(eventId) ||
                FirebaseAuth.getInstance().currentUser?.uid != senderUid ||
                !hasLocationPermission(context)
            ) {
                return false
            }
            val intent = Intent(context, SosLocationService::class.java).apply {
                putExtra(EXTRA_SENDER_UID, senderUid)
                putExtra(EXTRA_EVENT_ID, eventId)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (error: Exception) {
                false
            }
        }
        private fun hasLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }
    }
    private val auth by lazy {
        FirebaseAuth.getInstance()
    }
    private val database by lazy {
        GlimpseDatabase.instance
    }
    private val handler = Handler(Looper.getMainLooper())
    private var tracker: AdaptiveLocationTracker? = null
    private var senderUid: String? = null
    private var eventId: String? = null
    private var eventReference: DatabaseReference? = null
    private var eventListener: ValueEventListener? = null
    private var connectionReference: DatabaseReference? = null
    private var connectionListener: ValueEventListener? = null
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var eventActive = false
    private var connected = false
    private var trackingStarted = false
    private var stopping = false
    private var uploadInProgress = false
    private var sessionGeneration = 0L
    private var lastUploadedTimestamp = 0L
    private var lastUploadedFixElapsed = 0L
    private var acceptFixAfter = 0L
    private var latestLocation: Location? = null
    private var uploadFailed = false
    private var lastNotificationMessage = ""
    private val recoveryRunnable = object : Runnable {
        override fun run() {
            if (stopping || senderUid == null || eventId == null) {
                return
            }
            if (
                auth.currentUser?.uid != senderUid ||
                !hasLocationPermission(this@SosLocationService)
            ) {
                stopTrackingService()
                return
            }
            if (eventActive) {
                if (!trackingStarted) {
                    startEmergencyTracking()
                }
                uploadLatestLocation()
            }
            refreshNotification()
            if (!stopping) {
                handler.postDelayed(this, RETRY_INTERVAL)
            }
        }
    }
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }
    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        val requestedSender = intent?.getStringExtra(EXTRA_SENDER_UID)
        val requestedEvent = intent?.getStringExtra(EXTRA_EVENT_ID)
        if (
            requestedSender.isNullOrBlank() ||
            requestedEvent.isNullOrBlank() ||
            !validKey.matches(requestedSender) ||
            !validKey.matches(requestedEvent) ||
            auth.currentUser?.uid != requestedSender ||
            !hasLocationPermission(this)
        ) {
            stopTrackingService()
            return START_NOT_STICKY
        }
        if (
            !stopping &&
            senderUid == requestedSender &&
            eventId == requestedEvent &&
            eventReference != null
        ) {
            refreshNotification()
            return START_NOT_STICKY
        }
        clearSession()
        stopping = false
        senderUid = requestedSender
        eventId = requestedEvent
        val notification = buildNotification(
            "Preparing emergency location sharing"
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: Exception) {
            stopTrackingService()
            return START_NOT_STICKY
        }
        observeAuthentication()
        observeConnection()
        observeEmergencyEvent(requestedSender, requestedEvent)
        handler.removeCallbacks(recoveryRunnable)
        handler.postDelayed(recoveryRunnable, RETRY_INTERVAL)
        return START_NOT_STICKY
    }
    private fun observeAuthentication() {
        val listener = FirebaseAuth.AuthStateListener {
            if (it.currentUser?.uid != senderUid) {
                stopTrackingService()
            }
        }
        authListener = listener
        auth.addAuthStateListener(listener)
    }
    private fun observeConnection() {
        val reference = database.getReference(".info/connected")
        val generation = sessionGeneration
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (stopping || generation != sessionGeneration) {
                    return
                }
                val wasConnected = connected
                connected = snapshot.getValue(Boolean::class.java) == true
                if (connected != wasConnected) {
                    // Require a newly acquired fix after reconnect, never replay a cached
                    // pre-disconnection location as current.
                    latestLocation = null
                    acceptFixAfter = SystemClock.elapsedRealtime()
                }
                refreshNotification()
            }
            override fun onCancelled(error: DatabaseError) {
                if (stopping || generation != sessionGeneration) {
                    return
                }
                connected = false
                latestLocation = null
                refreshNotification()
            }
        }
        connectionReference = reference
        connectionListener = listener
        reference.addValueEventListener(listener)
    }
    private fun observeEmergencyEvent(
        ownerUid: String,
        activeEventId: String
    ) {
        val reference = database.getReference("sosEvents")
            .child(ownerUid)
            .child(activeEventId)
        val generation = sessionGeneration
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (stopping || generation != sessionGeneration) {
                    return
                }
                val storedId = snapshot.child("id")
                    .getValue(String::class.java)
                val storedOwner = snapshot.child("userUid")
                    .getValue(String::class.java)
                val status = snapshot.child("status")
                    .getValue(String::class.java)
                if (
                    !snapshot.exists() ||
                    storedId != activeEventId ||
                    storedOwner != ownerUid ||
                    status != "active" ||
                    auth.currentUser?.uid != ownerUid
                ) {
                    stopTrackingService()
                    return
                }
                eventActive = true
                if (!trackingStarted) {
                    startEmergencyTracking()
                }
                uploadLatestLocation()
                refreshNotification()
            }
            override fun onCancelled(error: DatabaseError) {
                if (generation == sessionGeneration) {
                    stopTrackingService()
                }
            }
        }
        eventReference = reference
        eventListener = listener
        reference.addValueEventListener(listener)
    }
    private fun startEmergencyTracking() {
        if (
            stopping ||
            trackingStarted ||
            !eventActive ||
            !hasLocationPermission(this)
        ) {
            return
        }
        val generation = sessionGeneration
        try {
            val emergencyTracker = AdaptiveLocationTracker(
                locationRepository = LocationRepository(applicationContext),
                locationEngine = AdaptiveLocationEngine()
            )
            tracker = emergencyTracker
            trackingStarted = true
            emergencyTracker.startEmergencyTracking { location ->
                if (
                    !stopping &&
                    eventActive &&
                    generation == sessionGeneration &&
                    auth.currentUser?.uid == senderUid
                ) {
                    if (!hasLocationPermission(this)) {
                        stopTrackingService()
                    } else if (isValidLocation(location)) {
                        val previousElapsed = latestLocation?.let(::fixElapsed) ?: 0L
                        if (fixElapsed(location) > previousElapsed && fixElapsed(location) >= acceptFixAfter) {
                            latestLocation = Location(location)
                            uploadLatestLocation()
                            refreshNotification()
                        }
                    }
                }
            }
            refreshNotification()
        } catch (error: Exception) {
            tracker?.stop()
            tracker = null
            trackingStarted = false
            refreshNotification()
        }
    }
    private fun fixElapsed(location: Location) = location.elapsedRealtimeNanos / 1_000_000L

    private fun isValidLocation(location: Location): Boolean =
        location.latitude.isFinite() && location.longitude.isFinite() &&
            location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0 &&
            FixTiming.ageMillis(SystemClock.elapsedRealtime(), fixElapsed(location)) != null

    private fun uploadLatestLocation() {
        val ownerUid = senderUid ?: return
        val activeEventId = eventId ?: return
        val location = latestLocation ?: return
        if (
            stopping ||
            !eventActive ||
            !connected ||
            uploadInProgress ||
            auth.currentUser?.uid != ownerUid
        ) {
            return
        }
        if (!hasLocationPermission(this)) {
            stopTrackingService()
            return
        }
        val capturedElapsed = fixElapsed(location)
        if (!isValidLocation(location) || capturedElapsed < acceptFixAfter ||
            capturedElapsed <= lastUploadedFixElapsed) return
        val serverNow = ServerClock.synchronizedNow() ?: return
        val timestamp = FixTiming.captureTime(serverNow, SystemClock.elapsedRealtime(), capturedElapsed) ?: return
        if (timestamp <= lastUploadedTimestamp) return
        val generation = sessionGeneration
        uploadInProgress = true
        val reference = database.getReference("sosLocations")
            .child(ownerUid)
            .child(activeEventId)
        val locationData = mapOf(
            "latitude" to location.latitude,
            "longitude" to location.longitude,
            "timestamp" to timestamp
        )
        reference.updateChildren(locationData)
            .addOnSuccessListener {
                if (
                    stopping ||
                    generation != sessionGeneration ||
                    senderUid != ownerUid ||
                    eventId != activeEventId
                ) {
                    return@addOnSuccessListener
                }
                uploadInProgress = false
                uploadFailed = false
                lastUploadedTimestamp = timestamp
                lastUploadedFixElapsed = capturedElapsed
                refreshNotification()
                uploadLatestLocation()
            }
            .addOnFailureListener {
                if (
                    stopping ||
                    generation != sessionGeneration
                ) {
                    return@addOnFailureListener
                }
                uploadInProgress = false
                uploadFailed = true
                refreshNotification()
            }
    }
    private fun refreshNotification() {
        if (stopping) {
            return
        }
        val now = SystemClock.elapsedRealtime()
        val message = when {
            !connected ->
                "Offline — emergency location not updating. Retrying when connected."
            !eventActive ->
                "Checking emergency status."
            !trackingStarted ->
                "Emergency tracking unavailable. Retrying."
            uploadInProgress ->
                "Uploading emergency location."
            uploadFailed ->
                "Location upload failed. Retrying when possible."
            lastUploadedFixElapsed >= acceptFixAfter && lastUploadedFixElapsed > 0L &&
                    now - lastUploadedFixElapsed <= LOCATION_MAX_AGE ->
                "Recent emergency location uploaded."
            lastUploadedTimestamp > 0L ->
                "Waiting for a new GPS location. Last update may be outdated."
            else ->
                "Emergency tracking active. Waiting for GPS."
        }
        if (message != lastNotificationMessage) {
            lastNotificationMessage = message
            updateNotification(message)
        }
    }
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Emergency location sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when emergency location tracking is active"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
    private fun buildNotification(message: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("GLIMPSE SOS Active")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    private fun updateNotification(message: String) {
        if (stopping) {
            return
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }
    private fun clearSession() {
        sessionGeneration++
        handler.removeCallbacks(recoveryRunnable)
        eventActive = false
        connected = false
        trackingStarted = false
        uploadInProgress = false
        uploadFailed = false
        lastUploadedTimestamp = 0L
        lastUploadedFixElapsed = 0L
        acceptFixAfter = 0L
        lastNotificationMessage = ""
        latestLocation = null
        tracker?.stop()
        tracker = null
        eventListener?.let {
            eventReference?.removeEventListener(it)
        }
        eventListener = null
        eventReference = null
        connectionListener?.let {
            connectionReference?.removeEventListener(it)
        }
        connectionListener = null
        connectionReference = null
        authListener?.let {
            auth.removeAuthStateListener(it)
        }
        authListener = null
        senderUid = null
        eventId = null
    }
    private fun stopTrackingService() {
        stopping = true
        clearSession()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
        stopSelf()
    }
    override fun onDestroy() {
        stopping = true
        clearSession()
        super.onDestroy()
    }
}
