package com.example.glimpse.Location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.glimpse.domain.FixTiming

/** Device-wide location switch, separately from a granted app permission. */
object LocationAvailability {
    fun enabled(context: Context): Boolean = try {
        val manager = context.getSystemService(LocationManager::class.java)
        manager != null && LocationManagerCompat.isLocationEnabled(manager)
    } catch (_: Exception) {
        false
    }

    /** Only kept by visible UI / active normal tracking consumers. */
    fun observe(context: Context, onChanged: (Boolean) -> Unit): () -> Unit {
        val app = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                onChanged(enabled(app))
            }
        }
        val filter = IntentFilter(LocationManager.MODE_CHANGED_ACTION).apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        onChanged(enabled(app))
        return try {
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            val stop: () -> Unit = { app.unregisterReceiver(receiver) }
            stop
        } catch (_: Exception) {
            {}
        }
    }

    /** Validate quality for the normal route only. Emergency handling is independent. */
    fun usableFix(location: Location): Boolean =
        location.latitude.isFinite() && location.longitude.isFinite() &&
            location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0 &&
            location.hasAccuracy() && location.accuracy.isFinite() && location.accuracy in 0f..50f &&
            FixTiming.ageMillis(SystemClock.elapsedRealtime(), location.elapsedRealtimeNanos / 1_000_000L) != null
}
