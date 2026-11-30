package com.example.glimpse.firebase
import android.util.Log
import com.example.glimpse.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
class FCMTokenRepository {
    private val auth = FirebaseAuth.getInstance()
    private val database = GlimpseDatabase.instance
    fun registerCurrentDevice(
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            onFailure(Exception("No logged-in Firebase user"))
            return
        }
        if (BuildConfig.USE_FIREBASE_EMULATOR) {
            Log.d("GLIMPSE_FCM", "Emulator mode: FCM token registration skipped")
            onSuccess()
            return
        }
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (auth.currentUser?.uid != uid) {
                    onFailure(Exception("Authentication session changed"))
                    return@addOnSuccessListener
                }
                if (token.isBlank()) {
                    onFailure(Exception("Invalid FCM token"))
                    return@addOnSuccessListener
                }
                database.getReference("fcmTokens")
                    .child(uid)
                    .child(token)
                    .setValue(true)
                    .addOnSuccessListener {
                        if (auth.currentUser?.uid != uid) {
                            onFailure(Exception("Authentication session changed"))
                        } else {
                            Log.d("GLIMPSE_FCM", "Token saved successfully")
                            onSuccess()
                        }
                    }
                    .addOnFailureListener { exception ->
                        Log.e("GLIMPSE_FCM", "Token registration failed", exception)
                        onFailure(exception)
                    }
            }
            .addOnFailureListener { exception ->
                Log.e("GLIMPSE_FCM", "FCM token retrieval failed", exception)
                onFailure(exception)
            }
    }
    fun removeCurrentDeviceToken(
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            onFailure(Exception("You must log in to remove your notification token"))
            return
        }
        if (BuildConfig.USE_FIREBASE_EMULATOR) {
            Log.d("GLIMPSE_FCM", "Emulator mode: FCM token removal skipped")
            onSuccess()
            return
        }
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (auth.currentUser?.uid != uid) {
                    onFailure(Exception("Authentication session changed"))
                    return@addOnSuccessListener
                }
                if (token.isBlank()) {
                    onFailure(Exception("Invalid FCM token"))
                    return@addOnSuccessListener
                }
                database.getReference("fcmTokens")
                    .child(uid)
                    .child(token)
                    .removeValue()
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener {
                        onFailure(it)
                    }
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
}