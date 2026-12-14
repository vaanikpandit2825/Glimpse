package com.example.glimpse.firebase

import com.example.glimpse.BuildConfig
import com.example.glimpse.model.SOSEvent
import com.example.glimpse.network.SosBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
class SOSRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val database: FirebaseDatabase = GlimpseDatabase.instance
) {
    private val sosEventsRef = database.getReference("sosEvents")
    companion object {
        private const val STATUS_ACTIVE = "active"
        private const val STATUS_CANCELLED = "cancelled"
        private const val STATUS_RESOLVED = "resolved"
        private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
    }
    fun createSosevents(
        onSuccess: (SOSEvent) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid == null || !validKey.matches(uid)) {
            onFailure(Exception("You must log in to create an SOS event."))
            return
        }
        val requestId = sosEventsRef.child(uid).push().key
        if (requestId.isNullOrBlank()) {
            onFailure(Exception("Could not generate an SOS request ID."))
            return
        }
        val onCreated: (Boolean, String?) -> Unit = created@{ success, eventId ->
            if (auth.currentUser?.uid != uid) {
                onFailure(Exception("Your login session has changed."))
                return@created
            }
            if (!success || eventId == null || !validKey.matches(eventId)) {
                onFailure(Exception("Unable to confirm emergency creation."))
                return@created
            }
            getSosEvent(
                senderUid = uid,
                eventId = eventId,
                onSuccess = { event ->
                    if (event.status == STATUS_ACTIVE) {
                        onSuccess(event)
                    } else {
                        onFailure(Exception("This emergency is no longer active."))
                    }
                },
                onFailure = onFailure
            )
        }
        if (!BuildConfig.DEBUG) {
            // Release builds use the free Worker. Debug and staging builds keep the Cloud Function.
            CoroutineScope(Dispatchers.Main).launch {
                SosBackend.createSos(requestId).fold(
                    onSuccess = { id -> onCreated(true, id) },
                    onFailure = { e -> onFailure(Exception(e.message ?: "Unable to create the emergency.")) }
                )
            }
            return
        }
        GlimpseFunctions.instance
            .getHttpsCallable("createEmergencySos")
            .call(mapOf("requestId" to requestId))
            .addOnSuccessListener { result ->
                val data = result.data as? Map<*, *>
                onCreated(data?.get("success") == true, data?.get("eventId") as? String)
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
    fun getSosEvent(
        senderUid: String,
        eventId: String,
        onSuccess: (SOSEvent) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val recipientUid = auth.currentUser?.uid
        if (recipientUid.isNullOrBlank()) {
            onFailure(Exception("You must log in to view this SOS event."))
            return
        }
        if (!validKey.matches(senderUid) || !validKey.matches(eventId)) {
            onFailure(Exception("Invalid sender UID or SOS event ID."))
            return
        }
        sosEventsRef.child(senderUid).child(eventId).get()
            .addOnSuccessListener { snapshot ->
                try {
                    val event = snapshot.getValue(SOSEvent::class.java)
                    when {
                        auth.currentUser?.uid != recipientUid ->
                            onFailure(Exception("Your login session has changed."))
                        event == null ->
                            onFailure(Exception("The SOS event could not be found."))
                        event.userUid != senderUid || event.id != eventId ->
                            onFailure(Exception("SOS sender verification failed."))
                        recipientUid != senderUid &&
                                event.recipientUids[recipientUid] != true ->
                            onFailure(Exception("You are not an intended recipient of this SOS."))
                        else -> onSuccess(event)
                    }
                } catch (error: Exception) {
                    onFailure(error)
                }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
    fun cancelSosEvent(
        eventId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        updateActiveEventStatus(
            eventId = eventId,
            newStatus = STATUS_CANCELLED,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }
    fun resolveSosEvent(
        eventId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        updateActiveEventStatus(
            eventId = eventId,
            newStatus = STATUS_RESOLVED,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }
    private fun updateActiveEventStatus(
        eventId: String,
        newStatus: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            onFailure(Exception("You must be logged in."))
            return
        }
        if (!validKey.matches(eventId)) {
            onFailure(Exception("Invalid SOS event ID."))
            return
        }
        if (newStatus != STATUS_CANCELLED && newStatus != STATUS_RESOLVED) {
            onFailure(Exception("Invalid SOS status."))
            return
        }
        val eventRef = sosEventsRef.child(uid).child(eventId)
        eventRef.get()
            .addOnSuccessListener { snapshot ->
                if (auth.currentUser?.uid != uid) {
                    onFailure(Exception("Your login session has changed."))
                    return@addOnSuccessListener
                }
                if (!snapshot.exists()) {
                    onFailure(Exception("SOS event not found."))
                    return@addOnSuccessListener
                }
                val currentStatus = snapshot.child("status")
                    .getValue(String::class.java)
                if (currentStatus == newStatus) {
                    onSuccess()
                    return@addOnSuccessListener
                }
                if (currentStatus != STATUS_ACTIVE) {
                    onFailure(Exception("SOS event is no longer active."))
                    return@addOnSuccessListener
                }
                val updates = mapOf<String, Any?>(
                    "status" to newStatus,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
                eventRef.updateChildren(updates)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener { error ->
                        onFailure(error)
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
}
