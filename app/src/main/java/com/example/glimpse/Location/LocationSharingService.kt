package com.example.glimpse.Location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.glimpse.MainActivity
import com.example.glimpse.firebase.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth

/** True while the Home screen is already uploading, so the service does not upload twice. */
object AppVisibility {
    @Volatile var homeActive = false
}

/** Local, per-device choice to keep sharing after the app is closed. Off by default. */
object SharingPreferences {
    private const val FILE = "glimpse_prefs"
    private const val KEY = "background_sharing"

    fun isBackgroundSharingEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)
    } catch (e: Exception) {
        false
    }

    fun isPlaceAlertsEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("place_alerts", false)
    } catch (e: Exception) {
        false
    }

    fun setPlaceAlertsEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("place_alerts", enabled).apply()
        } catch (_: Exception) {
        }
    }

    fun isQuietHoursEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("quiet_enabled", false)
    } catch (e: Exception) {
        false
    }

    fun quietStartMinute(context: Context): Int = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("quiet_start", 22 * 60).coerceIn(0, 1439)
    } catch (e: Exception) {
        22 * 60
    }

    fun quietEndMinute(context: Context): Int = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("quiet_end", 7 * 60).coerceIn(0, 1439)
    } catch (e: Exception) {
        7 * 60
    }

    fun setQuietHours(context: Context, enabled: Boolean, startMinute: Int, endMinute: Int) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putBoolean("quiet_enabled", enabled)
                .putInt("quiet_start", startMinute.coerceIn(0, 1439))
                .putInt("quiet_end", endMinute.coerceIn(0, 1439))
                .apply()
        } catch (_: Exception) {
        }
    }

    fun isSpeedAlertsEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("speed_alerts", false)
    } catch (e: Exception) {
        false
    }

    fun setSpeedAlertsEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("speed_alerts", enabled).apply()
        } catch (_: Exception) {
        }
    }

    fun speedLimitKmh(context: Context): Int = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("speed_limit_kmh", 80).coerceIn(20, 250)
    } catch (e: Exception) {
        80
    }

    fun setSpeedLimitKmh(context: Context, kmh: Int) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt("speed_limit_kmh", kmh.coerceIn(20, 250)).apply()
        } catch (_: Exception) {
        }
    }

    fun isSpeedNotifyContacts(context: Context): Boolean = try {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("speed_notify_contacts", false)
    } catch (e: Exception) {
        false
    }

    fun setSpeedNotifyContacts(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("speed_notify_contacts", enabled).apply()
        } catch (_: Exception) {
        }
    }

    fun setBackgroundSharingEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        } catch (_: Exception) {
        }
    }
}

/**
 * Foreground service that keeps location sharing alive after the app is closed.
 * Started only from the foreground (while-in-use location access is enough, so no
 * background-location permission is required). Every upload still passes SharingGate.
 */
class LocationSharingService : Service() {

    companion object {
        private const val CHANNEL_ID = "location_sharing"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_STOP = "com.example.glimpse.action.STOP_SHARING"

        fun hasPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        /** Call only while the app is visible. */
        fun start(context: Context) {
            if (!hasPermission(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, LocationSharingService::class.java))
            } catch (_: Exception) {
                // Not allowed to start right now (app not in foreground); the preference stays set
                // and the service is started again next time the app opens.
            }
        }

        /** Runs the service only while something needs it: background sharing, a trip, or place alerts. */
        fun syncRunning(context: Context) {
            val needed = SharingPreferences.isBackgroundSharingEnabled(context) ||
                SharingPreferences.isPlaceAlertsEnabled(context) ||
                SharingPreferences.isSpeedAlertsEnabled(context) ||
                com.example.glimpse.timeline.TimelineStore.isEnabled(context) ||
                com.example.glimpse.journey.JourneyEngine.isActive() ||
                com.example.glimpse.trips.TripSession.isActive()
            if (needed) start(context) else stop(context)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LocationSharingService::class.java))
        }
    }

    private var tracker: AdaptiveLocationTracker? = null
    private val repository = FirebaseRepository()
    private var authListener: FirebaseAuth.AuthStateListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            SharingPreferences.setBackgroundSharingEnabled(this, false)
            if (!com.example.glimpse.trips.TripSession.isActive() &&
                !com.example.glimpse.journey.JourneyEngine.isActive() &&
                !SharingPreferences.isPlaceAlertsEnabled(this) &&
                !SharingPreferences.isSpeedAlertsEnabled(this) &&
                !com.example.glimpse.timeline.TimelineStore.isEnabled(this)
            ) stopSelf()
            return START_NOT_STICKY
        }

        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null || !hasPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (tracker == null) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                if (auth.currentUser == null) stopSelf()
            }
            authListener = listener
            FirebaseAuth.getInstance().addAuthStateListener(listener)

            tracker = AdaptiveLocationTracker(LocationRepository(this), AdaptiveLocationEngine()).also {
                it.start(
                    batteryLevelProvider = { batteryLevel() },
                    onLocationReceived = { location ->
                        com.example.glimpse.trips.TripSession.onLocation(this, location)
                        com.example.glimpse.alerts.PlaceAlertEngine.onLocation(this, location)
                        com.example.glimpse.journey.JourneyEngine.onLocation(this, location)
                        com.example.glimpse.alerts.SpeedAlertEngine.onLocation(this, location)
                        com.example.glimpse.timeline.TimelineStore.onLocation(this, location)
                        val current = FirebaseAuth.getInstance().currentUser?.uid
                        if (current != null && !AppVisibility.homeActive &&
                            SharingPreferences.isBackgroundSharingEnabled(this)
                        ) {
                            repository.updateLocation(current, location.latitude, location.longitude)
                        }
                    }
                )
            }
        }
        // Never restarted by the system in the background (Android 12+ forbids it).
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        tracker?.stop()
        tracker = null
        authListener?.let { FirebaseAuth.getInstance().removeAuthStateListener(it) }
        authListener = null
        super.onDestroy()
    }

    private fun batteryLevel(): Int = try {
        getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .let { if (it in 0..100) it else 100 }
    } catch (e: Exception) {
        100
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Location sharing", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while GLIMPSE shares your location in the background"
                setShowBadge(false)
            }
        )
    }

    private fun buildNotification() = run {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, LocationSharingService::class.java).setAction(ACTION_STOP),
            flags
        )
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(
                when {
                    SharingPreferences.isBackgroundSharingEnabled(this) -> "Sharing your location"
                    com.example.glimpse.journey.JourneyEngine.isActive() -> "Safe Journey in progress"
                    com.example.glimpse.trips.TripSession.isActive() -> "Recording your trip"
                    SharingPreferences.isPlaceAlertsEnabled(this) -> "Watching your saved places"
                    SharingPreferences.isSpeedAlertsEnabled(this) -> "Speed alerts are on"
                    else -> "Recording your timeline"
                }
            )
            .setContentText(
                when {
                    SharingPreferences.isBackgroundSharingEnabled(this) -> "Your approved connections can see where you are."
                    com.example.glimpse.journey.JourneyEngine.isActive() -> "Your chosen contacts are told when you arrive."
                    com.example.glimpse.trips.TripSession.isActive() -> "Trip stats stay private. Your location is not being shared."
                    com.example.glimpse.timeline.TimelineStore.isEnabled(this) -> "Stays on this phone. Not uploaded or shared."
                    else -> "Used only for the alerts you turned on."
                }
            )
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, "Stop sharing", stop)
            .build()
    }
}
