package com.example.glimpse.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ServerValue
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener

/**
 * Reads and writes the user's sharing controls (Invisible Mode, auto-stop timer, block list).
 * The same values are enforced on the server by database.rules.json, so a modified client
 * cannot make a hidden user visible.
 */
class PrivacyRepository {

    private val auth = FirebaseAuth.getInstance()
    private val database = GlimpseDatabase.instance

    private fun uid(): String? = auth.currentUser?.uid

    /** Returns a function that removes the listener. */
    fun listenPrivacy(onChange: (invisible: Boolean, shareUntil: Long?) -> Unit): () -> Unit =
        listenPrivacy({}, onChange)

    fun listenPrivacy(
        onUnavailable: () -> Unit,
        onChange: (invisible: Boolean, shareUntil: Long?) -> Unit
    ): () -> Unit {
        val uid = uid() ?: return {}
        val ref = database.getReference("privacy").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onChange(
                    snapshot.child("invisible").getValue(Boolean::class.java) == true,
                    snapshot.child("shareUntil").getValue(Long::class.java)
                )
            }

            override fun onCancelled(error: DatabaseError) { onUnavailable() }
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun listenBlocked(onChange: (Set<String>) -> Unit): () -> Unit {
        val uid = uid() ?: return {}
        val ref = database.getReference("blocks").child(uid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onChange(snapshot.children.mapNotNull { it.key }.toSet())
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(listener)
        return { ref.removeEventListener(listener) }
    }

    fun setInvisible(on: Boolean, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        database.getReference("privacy").child(uid).child("invisible").setValue(on)
            .addOnSuccessListener {
                if (on) {
                    // Remove the last known position so nobody can mistake it for a live one.
                    database.getReference("locations").child(uid).removeValue()
                }
                onDone(null)
            }
            .addOnFailureListener { onDone(it) }
    }

    /** [untilMillis] null means "share until I stop". */
    fun setAutoStop(untilMillis: Long?, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        val ref = database.getReference("privacy").child(uid).child("shareUntil")
        val task = if (untilMillis == null) ref.removeValue() else ref.setValue(untilMillis)
        task.addOnSuccessListener { onDone(null) }.addOnFailureListener { onDone(it) }
    }

    /** Files a private report. Nobody but the server side can read it back. */
    fun report(otherUid: String, reason: String, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        database.getReference("reports").child(uid).push().setValue(
            mapOf(
                "reportedUid" to otherUid,
                "reason" to reason.take(500),
                "createdAt" to ServerValue.TIMESTAMP
            )
        ).addOnSuccessListener { onDone(null) }.addOnFailureListener { onDone(it) }
    }

    fun setBlocked(otherUid: String, blocked: Boolean, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        val ref = database.getReference("blocks").child(uid).child(otherUid)
        val task = if (blocked) ref.setValue(true) else ref.removeValue()
        task.addOnSuccessListener { onDone(null) }.addOnFailureListener { onDone(it) }
    }
}

/**
 * Single choke point for outgoing location. Until the user's settings have been read the answer
 * is "do not share", so a hidden user is never exposed during app start.
 */
object SharingGate {
    @Volatile private var loaded = false
    @Volatile private var invisible = false
    @Volatile private var shareUntil: Long? = null
    @Volatile private var cleared = false
    private var boundUid: String? = null
    private var listenerFailed = false
    private var stop: (() -> Unit)? = null

    fun ensureStarted() {
        LocationConnectivity.ensureStarted()
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == boundUid && !listenerFailed) return
        stop?.invoke()
        boundUid = uid
        listenerFailed = false
        loaded = false
        invisible = false
        shareUntil = null
        cleared = false
        stop = PrivacyRepository().listenPrivacy(onUnavailable = {
            if (boundUid == uid) {
                loaded = false
                listenerFailed = true
            }
        }) { inv, until ->
            if (boundUid != uid || FirebaseAuth.getInstance().currentUser?.uid != uid) return@listenPrivacy
            invisible = inv
            shareUntil = until
            loaded = true
            if (canShare()) cleared = false
        }
    }

    fun canShare(now: Long = ServerClock.now()): Boolean {
        val until = shareUntil
        return loaded && !invisible && (until == null || now < until)
    }

    /** Call when [canShare] is false so the stale position is removed once. */
    fun clearPositionOnce(uid: String) {
        if (cleared || !loaded || boundUid != uid || canShare() ||
            FirebaseAuth.getInstance().currentUser?.uid != uid || !LocationConnectivity.connected) return
        cleared = true
        GlimpseDatabase.instance.getReference("locations").child(uid).removeValue()
            .addOnFailureListener {
                if (boundUid == uid) cleared = false
                Diag.fail("location.clear", it)
            }
    }
}
