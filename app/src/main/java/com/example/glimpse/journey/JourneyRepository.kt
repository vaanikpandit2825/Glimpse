package com.example.glimpse.journey

import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.LocationConnectivity
import com.example.glimpse.auth.EmailOtpBackend
import com.example.glimpse.network.AlertBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class NewJourney(
    val destinationName: String,
    val destLat: Double,
    val destLng: Double,
    val radius: Double,
    val expectedBy: Long,
    val contactUids: Set<String>
)

data class JourneyRecord(
    val id: String,
    val destinationName: String,
    val status: String,
    val startedAt: Long,
    val expectedBy: Long
)

class JourneyRepository {
    private val database = GlimpseDatabase.instance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun uid(): String? {
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        if (EmailOtpBackend.isEnabledForProject() && !user.isEmailVerified) return null
        return user.uid
    }

    /** Writes the journey, then asks the Worker to tell the chosen contacts. */
    fun start(journey: NewJourney, onDone: (id: String?, error: Exception?) -> Unit) {
        val uid = uid() ?: return onDone(null, Exception("Not logged in"))
        if (!LocationConnectivity.connected) return onDone(null, Exception("Connect to start a journey"))
        val ref = database.getReference("journeys").child(uid).push()
        val id = ref.key ?: return onDone(null, Exception("Could not create journey"))
        val now = ServerClock.synchronizedNow() ?: return onDone(null, Exception("Waiting for server time"))
        val record = mapOf(
                "destinationName" to journey.destinationName.take(60),
                "destLat" to journey.destLat,
                "destLng" to journey.destLng,
                "radius" to journey.radius.coerceIn(50.0, 2000.0),
                "startedAt" to now,
                "expectedBy" to journey.expectedBy,
                "status" to "active",
                "updatedAt" to ServerValue.TIMESTAMP,
                "contacts" to journey.contactUids.associateWith { true }
            )
        // A confirmed start must also register its deadline for the server sweep.
        database.getReference().updateChildren(mapOf(
            "journeys/$uid/$id" to record,
            "activeJourneys/${uid}_$id" to journey.expectedBy
        )).addOnSuccessListener {
            if (uid() != uid) return@addOnSuccessListener onDone(null, Exception("Account changed"))
            scope.launch { AlertBackend.notifyJourney(id, "started", uid) }
            onDone(id, null)
        }.addOnFailureListener { onDone(null, it) }
    }

    enum class SyncResult { APPLIED, SUPERSEDED, RETRY }

    /** Reconcile an existing journey only. Never create a new one during recovery. */
    fun syncStatus(owner: String, id: String, status: String, onDone: (SyncResult) -> Unit) {
        fun allowed() = uid() == owner && LocationConnectivity.connected
        if (!allowed()) return onDone(SyncResult.RETRY)
        val connection = LocationConnectivity.generation
        val ref = database.getReference("journeys").child(owner).child(id)
        ref.child("status").get().addOnSuccessListener { snap ->
            if (!allowed() || LocationConnectivity.generation != connection) {
                return@addOnSuccessListener onDone(SyncResult.RETRY)
            }
            when (JourneyRecoveryPolicy.decide(snap.getValue(String::class.java), status)) {
                JourneyRecoveryPolicy.Decision.ALREADY_APPLIED -> onDone(SyncResult.APPLIED)
                JourneyRecoveryPolicy.Decision.SUPERSEDED -> onDone(SyncResult.SUPERSEDED)
                JourneyRecoveryPolicy.Decision.UNAVAILABLE -> onDone(SyncResult.RETRY)
                JourneyRecoveryPolicy.Decision.WRITE -> {
                    // Server rules reject invalid transitions even if the read raced another client.
                    val updates = mapOf<String, Any?>(
                        "journeys/$owner/$id/status" to status,
                        "journeys/$owner/$id/updatedAt" to ServerValue.TIMESTAMP,
                        "activeJourneys/${owner}_$id" to null
                    )
                    database.getReference().updateChildren(updates).addOnSuccessListener {
                        if (uid() == owner) scope.launch { AlertBackend.notifyJourney(id, status, owner) }
                        onDone(SyncResult.APPLIED)
                    }.addOnFailureListener { onDone(SyncResult.RETRY) }
                }
            }
        }.addOnFailureListener { onDone(SyncResult.RETRY) }
    }

    fun recent(limit: Int, onResult: (List<JourneyRecord>) -> Unit, onFailure: (Exception) -> Unit) {
        val uid = uid() ?: return onResult(emptyList())
        database.getReference("journeys").child(uid)
            .orderByChild("updatedAt").limitToLast(limit).get()
            .addOnSuccessListener { snap ->
                onResult(
                    snap.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        JourneyRecord(
                            id,
                            c.child("destinationName").getValue(String::class.java).orEmpty(),
                            c.child("status").getValue(String::class.java).orEmpty(),
                            c.child("startedAt").getValue(Long::class.java) ?: 0L,
                            c.child("expectedBy").getValue(Long::class.java) ?: 0L
                        )
                    }.sortedByDescending { it.startedAt }
                )
            }
            .addOnFailureListener { onFailure(it) }
    }
}
