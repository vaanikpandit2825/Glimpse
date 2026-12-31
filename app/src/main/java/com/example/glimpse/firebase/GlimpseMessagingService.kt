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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.glimpse.auth.EmailOtpBackend
import com.example.glimpse.MainActivity
import com.example.glimpse.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.example.glimpse.BuildConfig
class GlimpseMessagingService : FirebaseMessagingService() {
    companion object {
        const val ACTION_OPEN_SOS = "com.example.glimpse.OPEN_SOS"
        private const val SOS_CHANNEL = "glimpse_sos_alerts"
        private const val URGENT_SOS_CHANNEL = "glimpse_urgent_sos_alerts"
        private const val GENERAL_CHANNEL = "glimpse_general_notifications"
        private const val SOS_NOTIFICATION_STATE = "glimpse_sos_notification_state"
        private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
        private val notificationLock = Any()
        private fun notificationStateKey(
            recipientUid: String,
            senderUid: String,
            eventId: String
        ): String = "$recipientUid:$senderUid:$eventId"
        fun suppressSosNotifications(
            context: Context,
            recipientUid: String,
            senderUid: String,
            eventId: String
        ) {
            if (
                !validKey.matches(recipientUid) ||
                !validKey.matches(senderUid) ||
                !validKey.matches(eventId)
            ) return
            synchronized(notificationLock) {
                if (FirebaseAuth.getInstance().currentUser?.uid != recipientUid) return
                context.getSharedPreferences(
                    SOS_NOTIFICATION_STATE,
                    Context.MODE_PRIVATE
                ).edit().putInt(
                    notificationStateKey(recipientUid, senderUid, eventId),
                    3
                ).commit()
                clearSosNotifications(context, senderUid, eventId)
            }
        }
        fun clearSosNotifications(
            context: Context,
            senderUid: String,
            eventId: String
        ) {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel("sos:$senderUid:$eventId", 1)
            manager.cancel("sos:$senderUid:$eventId", 2)
        }
    }
    private fun isEmulatorBuild(): Boolean {
        return BuildConfig.USE_FIREBASE_EMULATOR
    }
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (isEmulatorBuild()) {
            Log.d(
                "GLIMPSE_FCM",
                "Debug: token registration skipped"
            )
            return
        }
        val user = FirebaseAuth.getInstance().currentUser ?: return
        if (EmailOtpBackend.isEnabledForProject() && !user.isEmailVerified) return
        val uid = user.uid
        GlimpseDatabase.instance
            .getReference("fcmTokens")
            .child(uid)
            .child(token)
            .setValue(true)
            .addOnFailureListener { error ->
                Log.e(
                    "GLIMPSE_FCM",
                    "Token registration failed",
                    error
                )
            }
    }
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        if (isEmulatorBuild()) return
        if (EmailOtpBackend.isEnabledForProject() &&
            FirebaseAuth.getInstance().currentUser?.isEmailVerified != true
        ) return
        when (message.data["type"].orEmpty()) {
            "SOS_CALL" -> {
                SosIncomingCallNotification.show(
                    this,
                    message.data
                )
            }
            "SOS" -> {
                handleSosMessage(message)
            }
            "SOS_ACKNOWLEDGED",
            "SOS_CANCELLED",
            "SOS_RESOLVED" -> {
                val senderUid = message.data["senderUid"] ?: return
                val eventId = message.data["eventId"] ?: return
                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
                val intendedRecipient = message.data["recipientUid"] ?: return
                if (
                    !validKey.matches(uid) ||
                    !validKey.matches(intendedRecipient) ||
                    !validKey.matches(senderUid) ||
                    !validKey.matches(eventId) ||
                    uid != intendedRecipient ||
                    uid == senderUid
                ) return
                suppressSosNotifications(
                    this,
                    uid,
                    senderUid,
                    eventId
                )
            }
            else -> {
                showGeneralNotification(message)
            }
        }
    }
    private fun handleSosMessage(message: RemoteMessage) {
        val senderUid = message.data["senderUid"] ?: return
        val eventId = message.data["eventId"] ?: return
        val stage = message.data["stage"]?.toIntOrNull() ?: return
        if (
            !validKey.matches(senderUid) ||
            !validKey.matches(eventId) ||
            stage !in 1..2
        ) return
        val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val intendedRecipient = message.data["recipientUid"] ?: return
        if (
            !validKey.matches(currentUid) ||
            !validKey.matches(intendedRecipient) ||
            currentUid == senderUid ||
            currentUid != intendedRecipient
        ) return
        if (!canShowNotifications()) return
        createNotificationChannels()
        val urgent = stage == 2
        val channelId = if (urgent) {
            URGENT_SOS_CHANNEL
        } else {
            SOS_CHANNEL
        }
        val title = if (urgent) {
            "URGENT: SOS still unanswered"
        } else {
            "GLIMPSE Emergency SOS"
        }
        val body = if (urgent) {
            "An emergency is awaiting acknowledgment. Open GLIMPSE to respond."
        } else {
            "An emergency contact may need your help. Open GLIMPSE to view the SOS."
        }
        val intent = Intent(
            this,
            MainActivity::class.java
        ).apply {
            action = ACTION_OPEN_SOS
            data = Uri.Builder()
                .scheme("glimpse")
                .authority("sos")
                .appendPath(senderUid)
                .appendPath(eventId)
                .appendPath(stage.toString())
                .build()
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("senderUid", senderUid)
            putExtra("eventId", eventId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            stage,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(
            this,
            channelId
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(body)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSound(
                RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION
                )
            )
            .setVibrate(
                if (urgent) {
                    longArrayOf(0, 700, 300, 700, 300, 700)
                } else {
                    longArrayOf(0, 400, 200, 400)
                }
            )
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .addAction(
                0,
                "View SOS",
                pendingIntent
            )
            .build()
        synchronized(notificationLock) {
            if (FirebaseAuth.getInstance().currentUser?.uid != currentUid) return
            val preferences = getSharedPreferences(
                SOS_NOTIFICATION_STATE,
                Context.MODE_PRIVATE
            )
            val stateKey = notificationStateKey(
                currentUid,
                senderUid,
                eventId
            )
            val previousStage = preferences.getInt(stateKey, 0)
            if (previousStage >= stage) return
            val manager = NotificationManagerCompat.from(this)
            val tag = "sos:$senderUid:$eventId"
            try {
                manager.notify(tag, stage, notification)
                if (urgent) {
                    manager.cancel(tag, 1)
                }
                preferences.edit().putInt(stateKey, stage).commit()
            } catch (error: SecurityException) {
                Log.w(
                    "GLIMPSE_FCM",
                    "Notification permission unavailable"
                )
            }
        }
    }
    private fun showGeneralNotification(message: RemoteMessage) {
        val title = message.notification?.title
            ?: message.data["title"]
            ?: return
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return
        if (!canShowNotifications()) return
        createNotificationChannels()
        val c = java.util.Calendar.getInstance()
        val quiet = message.data["urgent"] != "1" &&
                com.example.glimpse.Location.SharingPreferences.isQuietHoursEnabled(this) &&
                com.example.glimpse.domain.QuietHours.isQuiet(
                    c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE),
                    com.example.glimpse.Location.SharingPreferences.quietStartMinute(this),
                    com.example.glimpse.Location.SharingPreferences.quietEndMinute(this)
                )
        val notificationId = (
                message.messageId
                    ?: System.currentTimeMillis().toString()
                ).hashCode()
        val intent = Intent(
            this,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(
            this,
            GENERAL_CHANNEL
        )
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(body)
            )
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setSilent(quiet)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(this)
                .notify(notificationId, notification)
        } catch (error: SecurityException) {
            Log.w(
                "GLIMPSE_FCM",
                "Notification permission unavailable"
            )
        }
    }
    private fun canShowNotifications(): Boolean {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat
            .from(this)
            .areNotificationsEnabled()
    }
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager
        val sound = RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_NOTIFICATION
        )
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sosChannel = NotificationChannel(
            SOS_CHANNEL,
            "SOS Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Initial emergency SOS notifications"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            setSound(sound, audioAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val urgentChannel = NotificationChannel(
            URGENT_SOS_CHANNEL,
            "Urgent SOS Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Follow-up alerts for unanswered emergencies"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 700, 300, 700, 300, 700)
            setSound(sound, audioAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val generalChannel = NotificationChannel(
            GENERAL_CHANNEL,
            "General Notifications",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannels(
            listOf(
                sosChannel,
                urgentChannel,
                generalChannel
            )
        )
    }
}
