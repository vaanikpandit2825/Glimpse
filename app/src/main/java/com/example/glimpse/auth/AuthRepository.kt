package com.example.glimpse.auth

import com.example.glimpse.firebase.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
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

                val user = result.user
                if (user == null) {
                    onFailure(Exception("Firebase created the account but returned no user ID"))
                    return@addOnSuccessListener
                }
                val uid = user.uid

                if (EmailOtpBackend.isEnabledForProject()) {
                    val profileUpdate = UserProfileChangeRequest.Builder()
                        .setDisplayName(name.trim().take(80))
                        .build()
                    user.updateProfile(profileUpdate)
                        .addOnSuccessListener {
                            if (auth.currentUser?.uid == uid) {
                                onSuccess()
                            } else {
                                onFailure(Exception("Your account was created. Sign in to continue verification."))
                            }
                        }
                        .addOnFailureListener { exception ->
                            if (auth.currentUser?.uid == uid) auth.signOut()
                            Diag.fail("signup.authProfile", exception)
                            onFailure(accountCreatedButSetupFailed(exception))
                        }
                    return@addOnSuccessListener
                }

                user.sendEmailVerification()
                    .addOnFailureListener {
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
                if (EmailOtpBackend.isEnabledForProject()) {
                    onSuccess()
                    return@addOnSuccessListener
                }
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


    fun completeVerifiedAccountSetup(
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        if (!EmailOtpBackend.isEnabledForProject()) {
            onFailure(Exception("Email OTP is not enabled for this project."))
            return
        }
        val user = auth.currentUser
        if (user == null || user.email.isNullOrBlank()) {
            onFailure(Exception("Please sign in again."))
            return
        }
        val uid = user.uid
        val email = user.email
        fun sameAccount(): Boolean =
            auth.currentUser?.uid == uid && auth.currentUser?.email == email

        fun finish() {
            if (sameAccount()) onSuccess()
            else onFailure(Exception("Your account has changed. Sign in again."))
        }

        user.reload()
            .addOnSuccessListener reloadSuccess@{
                if (!sameAccount() || auth.currentUser?.isEmailVerified != true) {
                    onFailure(Exception("Verify your email before continuing."))
                    return@reloadSuccess
                }
                user.getIdToken(true)
                    .addOnSuccessListener tokenSuccess@{ token ->
                        if (!sameAccount() || token.claims["email_verified"] != true) {
                            onFailure(Exception("Unable to confirm email verification. Try again."))
                            return@tokenSuccess
                        }

                        firebaseRepository.ensureProfile(
                            uid = uid,
                            fallbackName = user.displayName.orEmpty(),
                            onSuccess = {
                                if (!sameAccount()) {
                                    onFailure(Exception("Your account has changed. Sign in again."))
                                } else {
                                    fcmTokenRepository.registerCurrentDevice(
                                        onSuccess = { finish() },
                                        onFailure = { exception ->
                                            Diag.fail("auth.verified.fcm", exception)
                                            finish()
                                        }
                                    )
                                }
                            },
                            onFailure = { exception ->
                                Diag.fail("auth.verified.profile", exception)
                                onFailure(
                                    Exception(
                                        "Your email is verified, but setting up your profile failed. Try again.",
                                        exception
                                    )
                                )
                            }
                        )
                    }
                    .addOnFailureListener { onFailure(it) }
            }
            .addOnFailureListener { onFailure(it) }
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
        if (EmailOtpBackend.isEnabledForProject()) {
            onFailure(Exception("Use the email verification code instead."))
            return
        }
        val user = auth.currentUser
        if (user == null) {
            onFailure(Exception("You are not logged in"))
            return
        }
        user.sendEmailVerification()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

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
                cleanupOwnedData(uid) { wipeAccount(user, uid, onSuccess, onFailure) }
            }
            .addOnFailureListener { onFailure(it) }
    }

    private fun cleanupOwnedData(uid: String, done: () -> Unit) {
        cancelEmergencyContacts { cleanupGroupsAndHistory(uid, done) }
    }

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
