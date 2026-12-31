package com.example.glimpse.firebase

import android.os.SystemClock
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener

/**
 * Time as the Firebase server sees it. Several database rules compare written timestamps with the
 * server clock (for example a connection request must be within about 30 seconds of "now"), so a
 * phone whose own clock is off would have those writes rejected. Values the app computes itself
 * (a journey deadline, a meet-up start, an auto-stop time) must use this, not the device clock.
 * For "created at" style fields prefer ServerValue.TIMESTAMP, which the server fills in itself.
 */
object ServerClock {
    @Volatile private var offsetMs = 0L
    @Volatile private var started = false
    private data class TimeAnchor(val serverMs: Long, val elapsedMs: Long)
    @Volatile private var anchor: TimeAnchor? = null

    /** Pure so it can be unit tested without Firebase. */
    fun applyOffset(localMs: Long, offsetMs: Long): Long = localMs + offsetMs

    @Synchronized
    fun ensureStarted() {
        if (started) return
        started = true
        try {
            GlimpseDatabase.instance.getReference(".info/serverTimeOffset")
                .addValueEventListener(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val offset = snapshot.getValue(Long::class.java)
                        if (offset != null) offsetMs = offset
                        anchor = offset?.let { TimeAnchor(applyOffset(System.currentTimeMillis(), it), SystemClock.elapsedRealtime()) }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        anchor = null
                        started = false
                        Diag.fail("clock.offset", error.toException())
                    }
                })
        } catch (e: Exception) {
            started = false
            Diag.fail("clock.offset", e)
        }
    }

    /** Estimated server time in milliseconds. Falls back to the device clock until the offset is known. */
    fun now(): Long {
        ensureStarted()
        return applyOffset(System.currentTimeMillis(), offsetMs)
    }

    /** Normal location uploads wait for an offset instead of guessing the capture time. */
    fun synchronizedNow(): Long? {
        ensureStarted()
        val sample = anchor ?: return null
        return sample.serverMs + (SystemClock.elapsedRealtime() - sample.elapsedMs)
    }

    /** How far the device clock is from the server clock (positive = device is behind). 0 until connected. */
    fun offsetMillis(): Long = offsetMs
}
