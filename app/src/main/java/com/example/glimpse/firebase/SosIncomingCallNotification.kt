package com.example.glimpse.firebase

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.glimpse.BuildConfig
import com.example.glimpse.R
import com.example.glimpse.SosCallActivity
import com.google.firebase.auth.FirebaseAuth

object SosIncomingCallNotification {
    private const val CHANNEL_ID = "glimpse_emergency_calls"
    private const val NOTIFICATION_ID = 501
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")

    fun show(context: Context, data: Map<String, String>) {
        if (!BuildConfig.IS_STAGING) return
        val senderUid = data["senderUid"] ?: return
        val recipientUid = data["recipientUid"] ?: return
        val eventId = data["eventId"] ?: return
        val callId = data["callId"] ?: return
        val expiresAt = data["expiresAt"]?.toLongOrNull() ?: return
        val round = data["round"]?.toIntOrNull() ?: return
        if (
            !validKey.matches(senderUid) ||
            !validKey.matches(recipientUid) ||
            !validKey.matches(eventId) ||
            !validKey.matches(callId) ||
            senderUid == recipientUid ||
            round !in 1..5
        ) return
        if (FirebaseAuth.getInstance().currentUser?.uid != recipientUid) return
        val remaining = expiresAt - System.currentTimeMillis()
        if (remaining !in 1L..30000L) return
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        createChannel(context)
        val intent = Intent(context, SosCallActivity::class.java).apply {
            action = "com.example.glimpse.INCOMING_SOS_CALL"
            this.data = Uri.Builder()
                .scheme("glimpse")
                .authority("emergency-call")
                .appendPath(callId)
                .build()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("senderUid", senderUid)
            putExtra("recipientUid", recipientUid)
            putExtra("eventId", eventId)
            putExtra("callId", callId)
            putExtra("expiresAt", expiresAt)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            callId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("GLIMPSE Emergency Call")
            .setContentText("An emergency contact needs your help.")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSound(
                RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_RINGTONE
                )
            )
            .setVibrate(longArrayOf(0, 800, 400, 800))
            .setContentIntent(pendingIntent)
            .setTimeoutAfter(remaining)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                "Open emergency call",
                pendingIntent
            )
            .build()
        try {
            manager.notify(
                "sos-call:$callId",
                NOTIFICATION_ID,
                notification
            )
        } catch (_: SecurityException) {
            return
        }
    }

    fun cancel(context: Context, callId: String) {
        NotificationManagerCompat.from(context).cancel(
            "sos-call:$callId",
            NOTIFICATION_ID
        )
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Emergency Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming GLIMPSE emergency voice calls"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 400, 800)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setSound(
                RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_RINGTONE
                ),
                attributes
            )
        }
        manager.createNotificationChannel(channel)
    }
}