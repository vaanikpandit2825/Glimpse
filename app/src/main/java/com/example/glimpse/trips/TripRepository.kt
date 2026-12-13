package com.example.glimpse.trips

import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.auth.FirebaseAuth

data class SavedTrip(
    val id: String,
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val durationMs: Long,
    val averageSpeedMps: Double,
    val topSpeedMps: Double
)

class TripRepository {
    private val database = GlimpseDatabase.instance
    private fun uid() = FirebaseAuth.getInstance().currentUser?.uid

    fun save(trip: FinishedTrip, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        val ref = database.getReference("trips").child(uid).push()
        val s = trip.stats
        ref.setValue(
            mapOf(
                "startedAt" to trip.startedAt,
                "endedAt" to maxOf(trip.endedAt, trip.startedAt),
                "distanceMeters" to s.distanceMeters,
                "durationMs" to s.durationMs,
                "averageSpeedMps" to s.averageSpeedMps,
                "topSpeedMps" to s.topSpeedMps
            )
        ).addOnSuccessListener { onDone(null) }.addOnFailureListener { onDone(it) }
    }

    fun recent(limit: Int = 30, onResult: (List<SavedTrip>) -> Unit, onFailure: (Exception) -> Unit) {
        val uid = uid() ?: return onResult(emptyList())
        database.getReference("trips").child(uid)
            .orderByChild("endedAt").limitToLast(limit).get()
            .addOnSuccessListener { snap ->
                onResult(
                    snap.children.mapNotNull { c ->
                        val id = c.key ?: return@mapNotNull null
                        SavedTrip(
                            id = id,
                            startedAt = c.child("startedAt").getValue(Long::class.java) ?: 0L,
                            endedAt = c.child("endedAt").getValue(Long::class.java) ?: 0L,
                            distanceMeters = c.child("distanceMeters").getValue(Double::class.java) ?: 0.0,
                            durationMs = c.child("durationMs").getValue(Long::class.java) ?: 0L,
                            averageSpeedMps = c.child("averageSpeedMps").getValue(Double::class.java) ?: 0.0,
                            topSpeedMps = c.child("topSpeedMps").getValue(Double::class.java) ?: 0.0
                        )
                    }.sortedByDescending { it.endedAt }
                )
            }
            .addOnFailureListener { onFailure(it) }
    }

    fun delete(id: String, onDone: (Exception?) -> Unit) {
        val uid = uid() ?: return onDone(Exception("Not logged in"))
        database.getReference("trips").child(uid).child(id).removeValue()
            .addOnSuccessListener { onDone(null) }.addOnFailureListener { onDone(it) }
    }
}
