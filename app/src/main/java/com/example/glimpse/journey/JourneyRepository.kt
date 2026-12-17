package com.example.glimpse.journey

import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.firebase.GlimpseDatabase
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
    private fun uid() = FirebaseAuth.getInstance().currentUser?.uid

    /** Writes the journey, then asks the Worker to tell the chosen contacts. */
    fun start(journey: NewJourney, onDone: (id: String?, error: Exception?) -> Unit) {
        val uid = uid() ?: return onDone(null, Exception("Not logged in"))
        val ref = database.getReference("journeys").child(uid).push()
        val id = ref.key ?: return onDone(null, Exception("Could not create journey"))
        val now = ServerClock.now()
        ref.setValue(
            mapOf(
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
        ).addOnSuccessListener {
            // Registers the deadline so the server can report "not arrived" even if this phone dies.
            // Best effort: the journey still works (client-side overdue check) if this write fails.
            database.getReference("activeJourneys").child("${uid}_$id").setValue(journey.expectedBy)
            scope.launch { AlertBackend.notifyJourney(id, "started") }
            onDone(id, null)
        }.addOnFailureListener { onDone(null, it) }
    }

    /** status: arrived | overdue | cancelled */
    fun setStatus(id: String, status: String, onDone: (Exception?) -> Unit = {}) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        val updates = mutableMapOf<String, Any?>(
            "journeys/$uid/$id/status" to status,
            "journeys/$uid/$id/updatedAt" to ServerValue.TIMESTAMP
        )
        // The server only needs the deadline while the journey is still active.
        if (status == "arrived" || status == "cancelled" || status == "overdue") {
            updates["activeJourneys/${uid}_$id"] = null
        }
        database.getReference().updateChildren(updates).addOnSuccessListener {
            val kind = status
            scope.launch { AlertBackend.notifyJourney(id, kind) }
            onDone(null)
        }.addOnFailureListener { onDone(it) }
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
