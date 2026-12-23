package com.example.glimpse.firebase

import com.example.glimpse.model.EmergencyContact
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue

/** One row of the emergency-contact list, from my point of view. */
data class EmergencyContactEntry(
    val otherUid: String,
    val name: String,
    val photoUrl: String,
    val status: String,
    val iInvited: Boolean,
) {
    val isPending get() = status == EmergencyContact.STATUS_PENDING
    val isAccepted get() = status == EmergencyContact.STATUS_ACCEPTED
}

/**
 * Emergency contacts: people I trust to be told when I trigger SOS.
 *
 * Data model (see database.rules.json):
 *  - emergencyContacts/{requester}/{contact} = {requesterUid, contactUid, status, createdAt, updatedAt}
 *  - emergencyContactInbox/{contact}/{requester} = true   (so the contact can discover invitations)
 *
 * The rules judge each write against the data as it was before the write, so the invitation and the
 * inbox pointer are written one after the other, not in one multi-path update.
 */
class EmergencyContactRepository {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val database: DatabaseReference = GlimpseDatabase.instance.reference
    private val profiles = FirebaseRepository()

    private fun me(): String? = auth.currentUser?.uid

    /** My own contact list (people I invited) plus invitations waiting for my answer. */
    fun load(onSuccess: (mine: List<EmergencyContactEntry>, incoming: List<EmergencyContactEntry>) -> Unit, onFailure: (Exception) -> Unit) {
        val uid = me() ?: return onFailure(IllegalStateException("User is not signed in"))
        database.child("emergencyContacts").child(uid).get()
            .addOnSuccessListener { sent ->
                database.child("emergencyContactInbox").child(uid).get()
                    .addOnSuccessListener { inbox ->
                        val requesters = inbox.children.mapNotNull { it.key }
                        readIncoming(uid, requesters) { incoming ->
                            val mine = sent.children.mapNotNull { snap -> parse(snap, snap.key ?: return@mapNotNull null, true) }
                                .filter { it.status != EmergencyContact.STATUS_CANCELLED }
                            enrich(mine) { m -> enrich(incoming) { i -> onSuccess(m, i) } }
                        }
                    }
                    .addOnFailureListener(onFailure)
            }
            .addOnFailureListener(onFailure)
    }

    private fun parse(snap: DataSnapshot, other: String, iInvited: Boolean): EmergencyContactEntry? {
        val status = snap.child("status").getValue(String::class.java) ?: return null
        return EmergencyContactEntry(other, "", "", status, iInvited)
    }

    private fun readIncoming(uid: String, requesters: List<String>, done: (List<EmergencyContactEntry>) -> Unit) {
        if (requesters.isEmpty()) return done(emptyList())
        val result = java.util.Collections.synchronizedList(mutableListOf<EmergencyContactEntry>())
        var left = requesters.size
        requesters.forEach { requester ->
            database.child("emergencyContacts").child(requester).child(uid).get()
                .addOnSuccessListener { snap ->
                    parse(snap, requester, false)?.takeIf { it.isPending }?.let { result.add(it) }
                }
                .addOnCompleteListener {
                    left--
                    if (left == 0) done(result.toList())
                }
        }
    }

    private fun enrich(list: List<EmergencyContactEntry>, done: (List<EmergencyContactEntry>) -> Unit) {
        if (list.isEmpty()) return done(emptyList())
        val out = java.util.Collections.synchronizedList(mutableListOf<EmergencyContactEntry>())
        var left = list.size
        list.forEach { entry ->
            profiles.getUserProfile(
                uid = entry.otherUid,
                onResult = { name, photo -> out.add(entry.copy(name = name, photoUrl = photo)); finish(--left, out, list, done) },
                onFailure = { out.add(entry); finish(--left, out, list, done) }
            )
        }
    }

    private fun finish(
        left: Int,
        out: List<EmergencyContactEntry>,
        original: List<EmergencyContactEntry>,
        done: (List<EmergencyContactEntry>) -> Unit
    ) {
        if (left == 0) done(original.mapNotNull { o -> out.firstOrNull { it.otherUid == o.otherUid } })
    }

    /** Invite an existing connection. Safe to repeat: a half-finished earlier attempt is completed. */
    fun invite(contactUid: String, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        val requester = me() ?: return onFailure(IllegalStateException("User is not signed in"))
        if (contactUid.isBlank() || contactUid == requester) {
            return onFailure(IllegalStateException("Choose someone else."))
        }
        val recordRef = database.child("emergencyContacts").child(requester).child(contactUid)
        val inboxRef = database.child("emergencyContactInbox").child(contactUid).child(requester)

        fun writeInbox(tolerateExisting: Boolean) {
            inboxRef.setValue(true)
                .addOnSuccessListener { onSuccess() }
                .addOnFailureListener { error ->
                    // The pointer may already exist from an earlier invite that was cancelled while pending.
                    if (tolerateExisting) onSuccess() else onFailure(error)
                }
        }

        recordRef.get()
            .addOnSuccessListener { snap ->
                when (snap.child("status").getValue(String::class.java)) {
                    null, EmergencyContact.STATUS_CANCELLED -> {
                        val record = mapOf(
                            "requesterUid" to requester,
                            "contactUid" to contactUid,
                            "status" to EmergencyContact.STATUS_PENDING,
                            "createdAt" to ServerValue.TIMESTAMP,
                            "updatedAt" to ServerValue.TIMESTAMP
                        )
                        recordRef.setValue(record)
                            .addOnSuccessListener { writeInbox(tolerateExisting = snap.exists()) }
                            .addOnFailureListener { error ->
                                Diag.fail("emergency.invite", error)
                                onFailure(error)
                            }
                    }
                    EmergencyContact.STATUS_PENDING -> writeInbox(tolerateExisting = true)
                    EmergencyContact.STATUS_ACCEPTED -> onFailure(IllegalStateException("They are already your emergency contact."))
                    else -> onFailure(IllegalStateException("They declined this invitation earlier."))
                }
            }
            .addOnFailureListener(onFailure)
    }

    /** Contact answers an invitation. Either way the inbox pointer is cleaned up. */
    fun respond(requesterUid: String, accept: Boolean, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        val contact = me() ?: return onFailure(IllegalStateException("User is not signed in"))
        val status = if (accept) EmergencyContact.STATUS_ACCEPTED else EmergencyContact.STATUS_DECLINED
        database.child("emergencyContacts").child(requesterUid).child(contact)
            .updateChildren(mapOf("status" to status, "updatedAt" to ServerValue.TIMESTAMP))
            .addOnSuccessListener {
                database.child("emergencyContactInbox").child(contact).child(requesterUid).removeValue()
                onSuccess()
            }
            .addOnFailureListener { Diag.fail("emergency.respond", it); onFailure(it) }
    }

    /** Either person can end the relationship (or withdraw a pending invitation). */
    fun remove(entry: EmergencyContactEntry, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) {
        val uid = me() ?: return onFailure(IllegalStateException("User is not signed in"))
        val requester = if (entry.iInvited) uid else entry.otherUid
        val contact = if (entry.iInvited) entry.otherUid else uid
        database.child("emergencyContacts").child(requester).child(contact)
            .updateChildren(mapOf("status" to EmergencyContact.STATUS_CANCELLED, "updatedAt" to ServerValue.TIMESTAMP))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { Diag.fail("emergency.remove", it); onFailure(it) }
    }
}
