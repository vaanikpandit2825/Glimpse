package com.example.glimpse.meetups

import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.network.AlertBackend
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class Meetup(
    val id: String,
    val title: String,
    val lat: Double,
    val lng: Double,
    val startsAt: Long,
    val status: String,
    val createdBy: String,
    val participants: Map<String, String>
)

class MeetupRepository {
    private val database = GlimpseDatabase.instance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun uid() = FirebaseAuth.getInstance().currentUser?.uid

    /** Writes the meet-up, indexes it for everyone invited, then asks the Worker to notify them. */
    fun create(
        title: String, lat: Double, lng: Double, startsAt: Long, invitees: Set<String>,
        onDone: (id: String?, error: Exception?) -> Unit
    ) {
        val me = uid() ?: return onDone(null, Exception("Not logged in"))
        val ref = database.getReference("meetups").push()
        val id = ref.key ?: return onDone(null, Exception("Could not create meet-up"))
        val participants = invitees.filter { it != me }.take(10).associateWith { "invited" } + (me to "going")
        ref.setValue(
            mapOf(
                "createdBy" to me,
                "title" to title.trim().take(60),
                "lat" to lat,
                "lng" to lng,
                "startsAt" to startsAt,
                "createdAt" to ServerValue.TIMESTAMP,
                "status" to "active",
                "participants" to participants
            )
        ).addOnSuccessListener {
            val index = participants.keys.associate { "userMeetups/$it/$id" to true }
            database.reference.updateChildren(index).addOnCompleteListener {
                scope.launch { AlertBackend.notifyMeetup(id, "created") }
                onDone(id, null)
            }
        }.addOnFailureListener { onDone(null, it) }
    }

    /** Loads the most recent meet-ups the user is part of. Items that can no longer be read are skipped. */
    fun load(onResult: (List<Meetup>) -> Unit, onError: () -> Unit) {
        val me = uid() ?: return onError()
        database.getReference("userMeetups").child(me).orderByKey().limitToLast(20).get()
            .addOnSuccessListener { index ->
                val ids = index.children.mapNotNull { it.key }
                if (ids.isEmpty()) return@addOnSuccessListener onResult(emptyList())
                val found = mutableListOf<Meetup>()
                var pending = ids.size
                ids.forEach { id ->
                    database.getReference("meetups").child(id).get()
                        .addOnSuccessListener { parse(id, it)?.let(found::add) }
                        .addOnCompleteListener {
                            pending--
                            if (pending == 0) onResult(found.sortedByDescending { m -> m.startsAt })
                        }
                }
            }
            .addOnFailureListener { onError() }
    }

    private fun parse(id: String, s: DataSnapshot): Meetup? {
        if (!s.exists()) return null
        val participants = s.child("participants").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            val v = c.getValue(String::class.java) ?: return@mapNotNull null
            k to v
        }.toMap()
        return Meetup(
            id,
            s.child("title").getValue(String::class.java) ?: return null,
            s.child("lat").getValue(Double::class.java) ?: return null,
            s.child("lng").getValue(Double::class.java) ?: return null,
            s.child("startsAt").getValue(Long::class.java) ?: 0L,
            s.child("status").getValue(String::class.java) ?: "active",
            s.child("createdBy").getValue(String::class.java) ?: return null,
            participants
        )
    }

    /** response: going | declined */
    fun respond(id: String, response: String, onDone: (Exception?) -> Unit) {
        val me = uid() ?: return onDone(Exception("Not logged in"))
        database.getReference("meetups").child(id).child("participants").child(me).setValue(response)
            .addOnCompleteListener { onDone(it.exception) }
    }

    fun cancel(id: String, onDone: (Exception?) -> Unit) {
        database.getReference("meetups").child(id).child("status").setValue("cancelled")
            .addOnSuccessListener {
                scope.launch { AlertBackend.notifyMeetup(id, "cancelled") }
                onDone(null)
            }
            .addOnFailureListener { onDone(it) }
    }

    /** Removes the meet-up from the user's own list only. */
    fun leave(id: String, onDone: (Exception?) -> Unit) {
        val me = uid() ?: return onDone(Exception("Not logged in"))
        database.getReference("userMeetups").child(me).child(id).removeValue()
            .addOnCompleteListener { onDone(it.exception) }
    }
}
