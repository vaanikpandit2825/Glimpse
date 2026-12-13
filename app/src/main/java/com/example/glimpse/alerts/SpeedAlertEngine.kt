package com.example.glimpse.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.domain.SpeedAlertEvaluator
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.SharingGate
import com.example.glimpse.network.AlertBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Raises a speed alert when the user stays above their chosen limit. Off by default. Detection is
 * unit tested (SpeedAlertEvaluator): inaccurate or implausible readings never trigger it.
 * Telling connections is a separate opt-in and respects Invisible Mode and blocks.
 */
object SpeedAlertEngine {
    private const val CHANNEL = "glimpse_speed_alerts"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var evaluator: SpeedAlertEvaluator? = null
    private var evaluatorLimit = -1

    @Synchronized
    fun onLocation(context: Context, location: Location) {
        if (!SharingPreferences.isSpeedAlertsEnabled(context)) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (!location.hasSpeed()) return

        val limit = SharingPreferences.speedLimitKmh(context)
        if (evaluator == null || evaluatorLimit != limit) {
            evaluator = SpeedAlertEvaluator(thresholdMps = limit / 3.6)
            evaluatorLimit = limit
        }
        val time = if (location.time > 0) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else null
        if (evaluator?.onFix(time, location.speed.toDouble(), accuracy) != true) return

        val speedKmh = location.speed * 3.6
        record(uid, speedKmh, limit)
        notifySelf(context, speedKmh, limit)
        if (SharingPreferences.isSpeedNotifyContacts(context)) {
            SharingGate.ensureStarted()
            if (SharingGate.canShare()) {
                scope.launch { AlertBackend.notifySpeed(speedKmh, limit) }
            }
        }
    }

    private fun record(uid: String, speedKmh: Double, limit: Int) {
        GlimpseDatabase.instance.getReference("speedAlerts").child(uid).push().setValue(
            mapOf(
                "speedKmh" to Math.round(speedKmh).toDouble().coerceIn(0.0, 300.0),
                "limitKmh" to limit,
                "timestamp" to ServerValue.TIMESTAMP
            )
        )
    }

    private fun notifySelf(context: Context, speedKmh: Double, limit: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Speed alerts", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Speed alert")
            .setContentText("You are travelling at ${Math.round(speedKmh)} km/h (limit ${limit} km/h)")
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(4102, notification)
        } catch (_: SecurityException) {
        }
    }
}
