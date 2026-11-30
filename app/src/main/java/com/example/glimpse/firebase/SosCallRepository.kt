package com.example.glimpse.firebase

import com.example.glimpse.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener

data class SosCallSession(
    val callId: String = "",
    val senderUid: String = "",
    val recipientUid: String = "",
    val eventId: String = "",
    val round: Int = 0,
    val status: String = "",
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
    val answeredAt: Long = 0L,
    val response: String = ""
)

class SosCallRepository {
    private val auth = FirebaseAuth.getInstance()
    private val database = GlimpseDatabase.instance
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")

    private fun valid(value: String): Boolean {
        return validKey.matches(value) &&
                value !in setOf(
            "__proto__",
            "constructor",
            "prototype"
        )
    }

    private fun eventRef(
        senderUid: String,
        eventId: String
    ): DatabaseReference {
        return database.getReference("sosInternetCalls")
            .child(senderUid)
            .child(eventId)
    }

    private fun sessionRef(
        senderUid: String,
        eventId: String,
        recipientUid: String
    ): DatabaseReference {
        return eventRef(senderUid, eventId)
            .child("sessions")
            .child(recipientUid)
    }

    private fun parseSession(
        snapshot: DataSnapshot
    ): SosCallSession? {
        val session = snapshot
            .getValue(SosCallSession::class.java)
            ?: return null
        if (
            !valid(session.callId) ||
            !valid(session.senderUid) ||
            !valid(session.recipientUid) ||
            !valid(session.eventId) ||
            session.senderUid == session.recipientUid ||
            session.round !in 1..5
        ) return null
        return session
    }

    fun observeIncomingCall(
        senderUid: String,
        eventId: String,
        callId: String,
        onChanged: (SosCallSession?) -> Unit,
        onFailure: (Exception) -> Unit
    ): () -> Unit {
        val uid = auth.currentUser?.uid
        if (
            !BuildConfig.IS_STAGING ||
            uid == null ||
            !valid(uid) ||
            !valid(senderUid) ||
            !valid(eventId) ||
            !valid(callId) ||
            uid == senderUid
        ) {
            onFailure(
                IllegalStateException("Invalid incoming call")
            )
            return {}
        }
        val ref = sessionRef(senderUid, eventId, uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (auth.currentUser?.uid != uid) {
                    onChanged(null)
                    return
                }
                val session = parseSession(snapshot)
                onChanged(
                    session?.takeIf {
                        it.callId == callId &&
                                it.senderUid == senderUid &&
                                it.recipientUid == uid &&
                                it.eventId == eventId
                    }
                )
            }

            override fun onCancelled(error: DatabaseError) {
                onFailure(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        return {
            ref.removeEventListener(listener)
        }
    }

    fun observeOutgoingCalls(
        eventId: String,
        onChanged: (List<SosCallSession>) -> Unit,
        onFailure: (Exception) -> Unit
    ): () -> Unit {
        val uid = auth.currentUser?.uid
        if (
            !BuildConfig.IS_STAGING ||
            uid == null ||
            !valid(uid) ||
            !valid(eventId)
        ) {
            onFailure(
                IllegalStateException("Invalid outgoing call")
            )
            return {}
        }
        val ref = eventRef(uid, eventId).child("sessions")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (auth.currentUser?.uid != uid) {
                    onChanged(emptyList())
                    return
                }
                val sessions = snapshot.children
                    .mapNotNull { child ->
                        parseSession(child)?.takeIf {
                            it.senderUid == uid &&
                                    it.eventId == eventId &&
                                    it.recipientUid == child.key
                        }
                    }
                    .sortedByDescending { it.createdAt }
                onChanged(sessions)
            }

            override fun onCancelled(error: DatabaseError) {
                onFailure(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        return {
            ref.removeEventListener(listener)
        }
    }

    fun submitResponse(
        senderUid: String,
        eventId: String,
        callId: String,
        answer: Boolean,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (
            !BuildConfig.IS_STAGING ||
            uid == null ||
            !valid(uid) ||
            !valid(senderUid) ||
            !valid(eventId) ||
            !valid(callId) ||
            uid == senderUid
        ) {
            onFailure(
                IllegalStateException("Invalid call response")
            )
            return
        }
        val ref = sessionRef(senderUid, eventId, uid)
        ref.get().addOnSuccessListener { snapshot ->
            val session = parseSession(snapshot)
            if (
                auth.currentUser?.uid != uid ||
                session == null ||
                session.callId != callId ||
                session.senderUid != senderUid ||
                session.recipientUid != uid ||
                session.eventId != eventId ||
                session.status !in setOf("offered", "ringing") ||
                session.expiresAt <= System.currentTimeMillis()
            ) {
                onFailure(
                    IllegalStateException(
                        "This emergency call is no longer available"
                    )
                )
                return@addOnSuccessListener
            }
            ref.child("response")
                .setValue(
                    "$callId:${if (answer) "answer" else "decline"}"
                )
                .addOnSuccessListener {
                    if (auth.currentUser?.uid == uid) {
                        onSuccess()
                    } else {
                        onFailure(
                            IllegalStateException(
                                "Account changed"
                            )
                        )
                    }
                }
                .addOnFailureListener(onFailure)
        }.addOnFailureListener(onFailure)
    }
}