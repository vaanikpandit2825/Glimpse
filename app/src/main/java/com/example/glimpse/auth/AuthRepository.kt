package com.example.glimpse.auth

import com.example.glimpse.firebase.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.example.glimpse.firebase.FCMTokenRepository
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.Diag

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
                                Diag.fail("signup.glimpseId", it)
                                onFailure(accountCreatedButSetupFailed(it))
                            }
                        )
                    }
                    .addOnFailureListener { exception ->
                        Diag.fail("signup.profile", exception)
                        onFailure(accountCreatedButSetupFailed(exception))
                    }
            }
            .addOnFailureListener { exception ->
                Diag.fail("signup.account", exception)
                onFailure(exception)
            }
    }

    /**
     * The Firebase account exists but the profile or ID step failed. Retrying signup would say the
     * email is already in use, so tell the person to log in: login repairs the profile.
     */
    private fun accountCreatedButSetupFailed(cause: Exception) = Exception(
        "Your account was created, but setting up your profile failed. Log in with the same email and password to finish setup.",
        cause
    )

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
            .addOnSuccessListener { result ->
                Diag.ok("login")
                // Repairs an account whose signup was interrupted. Never blocks or fails the login.
                result.user?.uid?.let { uid ->
                    firebaseRepository.ensureProfile(
                        uid = uid,
                        fallbackName = result.user?.displayName.orEmpty(),
                        onSuccess = { },
                        onFailure = { }
                    )
                }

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
                Diag.fail("login", exception)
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
                // Best effort: if any part of this cleanup is refused, the account is still deleted below.
                cleanupOwnedData(uid) { wipeAccount(user, uid, onSuccess, onFailure) }
            }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Removes groups and meet-ups the user created and their finished SOS history. An ACTIVE SOS
     * event is left alone because the rules do not allow deleting one. Groups the user only joined,
     * emergency-contact records and the reserved GLIMPSE ID are not removed here.
     */
    private fun cleanupOwnedData(uid: String, done: () -> Unit) {
        // First stop treating this account as an emergency contact anywhere (best effort).
        cancelEmergencyContacts { cleanupGroupsAndHistory(uid, done) }
    }

    /** Marks every live emergency-contact link this user is part of as cancelled. */
    private fun cancelEmergencyContacts(done: () -> Unit) {
        val repo = com.example.glimpse.firebase.EmergencyContactRepository()
        repo.load(
            onSuccess = { mine, incoming ->
                val live = (mine + incoming).filter { it.isPending || it.isAccepted }
                if (live.isEmpty()) {
                    done()
                } else {
                    var remaining = live.size
                    live.forEach { entry ->
                        repo.remove(entry, onSuccess = { if (--remaining == 0) done() }, onFailure = { if (--remaining == 0) done() })
                    }
                }
            },
            onFailure = { done() }
        )
    }

    private fun cleanupGroupsAndHistory(uid: String, done: () -> Unit) {
        val groupsTask = database.getReference("userGroups").child(uid).get()
        val meetupsTask = database.getReference("userMeetups").child(uid).get()
        val sosTask = database.getReference("sosEvents").child(uid).get()
        com.google.android.gms.tasks.Tasks.whenAllComplete(groupsTask, meetupsTask, sosTask).addOnCompleteListener {
            val updates = HashMap<String, Any?>()
            if (sosTask.isSuccessful) {
                sosTask.result.children.forEach { e ->
                    val id = e.key ?: return@forEach
                    if (e.child("status").getValue(String::class.java) != "active") {
                        updates["sosEvents/$uid/$id"] = null
                        updates["sosLocations/$uid/$id"] = null
                    }
                }
            }
            val groupIds = if (groupsTask.isSuccessful) groupsTask.result.children.mapNotNull { it.key } else emptyList()
            val meetupIds = if (meetupsTask.isSuccessful) meetupsTask.result.children.mapNotNull { it.key } else emptyList()
            val lookups = groupIds.map { database.getReference("groups").child(it).get() } +
                meetupIds.map { database.getReference("meetups").child(it).get() }
            com.google.android.gms.tasks.Tasks.whenAllComplete(lookups).addOnCompleteListener {
                lookups.forEachIndexed { i, task ->
                    if (!task.isSuccessful) return@forEachIndexed
                    val snap = task.result
                    if (snap.child("createdBy").getValue(String::class.java) != uid) return@forEachIndexed
                    val id = snap.key ?: return@forEachIndexed
                    if (i < groupIds.size) {
                        updates["groups/$id"] = null
                        snap.child("members").children.forEach { m -> m.key?.let { updates["userGroups/$it/$id"] = null } }
                    } else {
                        updates["meetups/$id"] = null
                        snap.child("participants").children.forEach { m -> m.key?.let { updates["userMeetups/$it/$id"] = null } }
                    }
                }
                if (updates.isEmpty()) done()
                else database.reference.updateChildren(updates).addOnCompleteListener { done() }
            }
        }
    }

    private fun wipeAccount(
        user: com.google.firebase.auth.FirebaseUser,
        uid: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        run {
            run {
                database.getReference("profiles").child(uid).child("glimpseId").get().addOnCompleteListener { idTask ->
                val glimpseId = if (idTask.isSuccessful) idTask.result.getValue(String::class.java) else null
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

                        val removeData = {
                            database.reference.updateChildren(updates)
                                .addOnSuccessListener {
                                    user.delete()
                                        .addOnSuccessListener { onSuccess() }
                                        .addOnFailureListener { onFailure(it) }
                                }
                                .addOnFailureListener { onFailure(it) }
                        }
                        if (glimpseId.isNullOrBlank()) {
                            removeData()
                        } else {
                            // Free the reserved ID so it cannot be squatted forever. Separate and best effort:
                            // if the rules do not allow it yet, deleting the account must still work.
                            database.getReference("glimpseIds").child(glimpseId).removeValue()
                                .addOnCompleteListener { removeData() }
                        }
                    }
                    .addOnFailureListener { onFailure(it) }
                }
            }
        }
    }

}
