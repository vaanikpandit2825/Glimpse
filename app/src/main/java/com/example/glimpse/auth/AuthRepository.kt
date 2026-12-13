package com.example.glimpse.auth

import com.example.glimpse.firebase.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.example.glimpse.firebase.FCMTokenRepository
import com.example.glimpse.firebase.GlimpseDatabase

class AuthRepository {

    private val auth = FirebaseAuth.getInstance()

    private val database = 
GlimpseDatabase.instance

    private val firebaseRepository=FirebaseRepository()

    private val profilesRef=database.getReference("profiles")
    private val fcmTokenRepository= FCMTokenRepository()

    fun signUp(
        name: String,
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {

        auth.createUserWithEmailAndPassword(
            email.trim(),
            password
        )
            .addOnSuccessListener { result ->

                val uid = result.user?.uid

                if (uid == null) {
                    onFailure(Exception("Firebase created the account but returned no user ID"))
                    return@addOnSuccessListener
                }

                result.user?.sendEmailVerification()
                    ?.addOnFailureListener {
                        android.util.Log.w("GLIMPSE_AUTH", "Verification email could not be sent")
                    }

                val profile = mapOf(
                    "name" to name.trim(),
                    "profilePhotoUrl" to ""
                )

                profilesRef
                    .child(uid)
                    .setValue(profile)
                    .addOnSuccessListener {

                        firebaseRepository.ensureGlimpseId(
                            uid = uid,
                            onSuccess = {
                                fcmTokenRepository.registerCurrentDevice(
                                    onSuccess = {
                                        android.util.Log.d(
                                            "GLIMPSE_FCM",
                                            "Token registration completed after signup"
                                        )
                                        onSuccess()
                                    },
                                    onFailure = { exception ->
                                        android.util.Log.e(
                                            "GLIMPSE_FCM",
                                            "Token registration failed after signup",
                                            exception
                                        )
                                        onSuccess()
                                    }
                                )
                            },
                            onFailure = {
                                onFailure(it)
                            }
                        )
                    }
                    .addOnFailureListener { exception ->
                        onFailure(exception)
                    }
            }
            .addOnFailureListener { exception ->
                onFailure(exception)
            }
    }


    fun login(
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        auth.signInWithEmailAndPassword(
            email.trim(),
            password
        )
            .addOnSuccessListener {

                fcmTokenRepository.registerCurrentDevice(
                    onSuccess = {
                        onSuccess()
                    },
                    onFailure = { exception ->
                        android.util.Log.e(
                            "GLIMPSE_FCM",
                            "Token registration failed during login",
                            exception
                        )
                        onSuccess()
                    }
                )
            }
            .addOnFailureListener { exception ->
                onFailure(exception)
            }
    }


    fun sendPasswordReset(
        email: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        auth.sendPasswordResetEmail(email.trim())
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    fun isEmailVerified(): Boolean = auth.currentUser?.isEmailVerified == true

    /** Reloads the user from Firebase so a freshly clicked verification link is noticed. */
    fun refreshEmailVerified(onResult: (Boolean) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            onResult(false)
            return
        }
        user.reload().addOnCompleteListener {
            onResult(auth.currentUser?.isEmailVerified == true)
        }
    }

    fun resendVerificationEmail(
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            onFailure(Exception("You are not logged in"))
            return
        }
        user.sendEmailVerification()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /** Removes this device's push token first so a logged-out phone stops receiving alerts. */
    fun signOut(onDone: () -> Unit) {
        fcmTokenRepository.removeCurrentDeviceToken(
            onSuccess = {
                auth.signOut()
                onDone()
            },
            onFailure = {
                auth.signOut()
                onDone()
            }
        )
    }

    /**
     * Permanently deletes the account. Requires the current password (re-authentication).
     * Removes the data this user owns, then the Firebase Auth user.
     * Known limitation: group, SOS-history and emergency-contact records that other users also
     * hold are not removed from the client; they need a server-side cleanup job.
     */
    fun deleteAccount(
        password: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val user = auth.currentUser
        val email = user?.email
        if (user == null || email.isNullOrBlank()) {
            onFailure(Exception("You are not logged in"))
            return
        }
        val uid = user.uid
        val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(email, password)

        user.reauthenticate(credential)
            .addOnSuccessListener {
                database.getReference("connections").child(uid).get()
                    .addOnSuccessListener { snapshot ->
                        val updates = HashMap<String, Any?>()
                        snapshot.children.forEach { child ->
                            val other = child.key ?: return@forEach
                            updates["connections/$uid/$other"] = null
                            updates["connections/$other/$uid"] = null
                        }
                        listOf("users", "profiles", "fcmTokens", "SavedPlaces", "locations", "privacy", "trips", "placeAlerts", "journeys", "speedAlerts", "userMeetups")
                            .forEach { updates["$it/$uid"] = null }

                        database.reference.updateChildren(updates)
                            .addOnSuccessListener {
                                user.delete()
                                    .addOnSuccessListener { onSuccess() }
                                    .addOnFailureListener { onFailure(it) }
                            }
                            .addOnFailureListener { onFailure(it) }
                    }
                    .addOnFailureListener { onFailure(it) }
            }
            .addOnFailureListener { onFailure(it) }
    }

}
