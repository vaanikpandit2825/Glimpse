package com.example.glimpse.Location

import android.content.Context
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.auth.EmailOtpBackend
import com.google.firebase.auth.FirebaseAuth
class SosTrackingRecovery(private val context: Context) {
    private val auth = FirebaseAuth.getInstance()
    private val database = GlimpseDatabase.instance
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
    private var active = false
    private var generation = 0L
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var tokenListener: FirebaseAuth.IdTokenListener? = null
    fun start() {
        if (active) return
        active = true
        if (EmailOtpBackend.isEnabledForProject()) {
            val listener = FirebaseAuth.IdTokenListener {
                restoreActiveEmergency()
            }
            tokenListener = listener
            auth.addIdTokenListener(listener)
        } else {
            val listener = FirebaseAuth.AuthStateListener {
                restoreActiveEmergency()
            }
            authListener = listener
            auth.addAuthStateListener(listener)
        }
    }
    fun stop() {
        active = false
        generation++
        authListener?.let {
            auth.removeAuthStateListener(it)
        }
        authListener = null
        tokenListener?.let { auth.removeIdTokenListener(it) }
        tokenListener = null
    }
    fun restoreActiveEmergency() {
        val requestGeneration = ++generation
        if (!active) return
        val user = auth.currentUser ?: return
        val uid = user.uid
        if (EmailOtpBackend.isEnabledForProject() && !user.isEmailVerified) return
        if (!validKey.matches(uid)) return
        database.getReference("sosEvents")
            .child(uid)
            .orderByChild("status")
            .equalTo("active")
            .get()
            .addOnSuccessListener { snapshot ->
                if (
                    !active ||
                    requestGeneration != generation ||
                    auth.currentUser?.uid != uid ||
                    (EmailOtpBackend.isEnabledForProject() && auth.currentUser?.isEmailVerified != true)
                ) {
                    return@addOnSuccessListener
                }
                val event = snapshot.children
                    .filter { child ->
                        val id = child.key
                        id != null &&
                                validKey.matches(id) &&
                                child.child("id").getValue(String::class.java) == id &&
                                child.child("userUid").getValue(String::class.java) == uid &&
                                child.child("status").getValue(String::class.java) == "active"
                    }
                    .maxByOrNull { child ->
                        child.child("createdAt").getValue(Long::class.java) ?: 0L
                    }
                val eventId = event?.key ?: return@addOnSuccessListener
                SosLocationService.start(
                    context = context,
                    senderUid = uid,
                    eventId = eventId
                )
            }
    }
}
