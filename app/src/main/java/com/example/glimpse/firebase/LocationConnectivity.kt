package com.example.glimpse.firebase

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener

/** RTDB connectivity, not merely a Wi-Fi indicator. Call observe on the main thread. */
object LocationConnectivity {
    @Volatile var connected: Boolean = false
        private set
    @Volatile var generation: Long = 0L
        private set
    private var started = false
    private val observers = linkedSetOf<(Boolean) -> Unit>()

    fun observe(onChanged: (Boolean) -> Unit): () -> Unit {
        observers.add(onChanged)
        onChanged(connected)
        ensureStarted()
        return { observers.remove(onChanged) }
    }

    fun ensureStarted() {
        if (started) return
        started = true
        try {
            GlimpseDatabase.instance.getReference(".info/connected")
                .addValueEventListener(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        update(snapshot.getValue(Boolean::class.java) == true)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        started = false
                        update(false)
                        Diag.fail("location.connection", error.toException())
                    }
                })
        } catch (error: Exception) {
            started = false
            update(false)
            Diag.fail("location.connection", error)
        }
    }

    private fun update(value: Boolean) {
        if (connected == value) return
        generation++
        connected = value
        observers.toList().forEach { it(value) }
    }
}
