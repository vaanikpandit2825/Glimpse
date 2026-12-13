package com.example.glimpse.timeline

import android.content.Context
import android.location.Location
import com.example.glimpse.domain.GeoMath
import com.example.glimpse.domain.GpsPoint
import com.google.firebase.auth.FirebaseAuth
import java.io.File

/**
 * Optional on-device timeline. Points never leave the phone (no upload, no backup) and are kept
 * for 7 days. Off by default. Recording happens only while a location source is already running.
 */
object TimelineStore {
    private const val PREFS = "glimpse_timeline"
    private const val KEY_ENABLED = "enabled"
    private const val KEEP_MS = 7 * 24 * 3_600_000L
    private const val MIN_MOVE_M = 100.0
    private const val MIN_INTERVAL_MS = 5 * 60_000L
    private const val MAX_ACCURACY = 100f

    private var lastRecorded: GpsPoint? = null
    private var appends = 0

    fun isEnabled(context: Context): Boolean = try {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    } catch (e: Exception) {
        false
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        } catch (_: Exception) {
        }
        if (!enabled) clear(context)
    }

    private fun file(context: Context): File? {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        if (!uid.matches(Regex("[A-Za-z0-9_-]{1,128}"))) return null
        return File(context.filesDir, "timeline_$uid.csv")
    }

    @Synchronized
    fun onLocation(context: Context, location: Location) {
        if (!isEnabled(context)) return
        if (!location.hasAccuracy() || location.accuracy > MAX_ACCURACY) return
        val point = GpsPoint(location.latitude, location.longitude, System.currentTimeMillis(), location.accuracy)
        if (!point.isValid) return
        val previous = lastRecorded
        if (previous != null &&
            point.timeMs - previous.timeMs < MIN_INTERVAL_MS &&
            GeoMath.distanceMeters(previous, point) < MIN_MOVE_M
        ) return
        val f = file(context) ?: return
        try {
            f.appendText("${point.timeMs},${point.latitude},${point.longitude},${point.accuracyMeters}\n")
            lastRecorded = point
            if (++appends % 200 == 0) prune(f)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun load(context: Context, sinceMs: Long = System.currentTimeMillis() - KEEP_MS): List<GpsPoint> {
        val f = file(context) ?: return emptyList()
        if (!f.exists()) return emptyList()
        return try {
            f.readLines().mapNotNull { line ->
                val p = line.split(",")
                if (p.size != 4) return@mapNotNull null
                val t = p[0].toLongOrNull() ?: return@mapNotNull null
                if (t < sinceMs) return@mapNotNull null
                GpsPoint(
                    p[1].toDoubleOrNull() ?: return@mapNotNull null,
                    p[2].toDoubleOrNull() ?: return@mapNotNull null,
                    t,
                    p[3].toFloatOrNull()
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun prune(f: File) {
        try {
            val cutoff = System.currentTimeMillis() - KEEP_MS
            val kept = f.readLines().filter { (it.substringBefore(',').toLongOrNull() ?: 0L) >= cutoff }
            f.writeText(kept.joinToString("\n", postfix = if (kept.isEmpty()) "" else "\n"))
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun clear(context: Context) {
        lastRecorded = null
        try {
            context.filesDir.listFiles { f -> f.name.startsWith("timeline_") }?.forEach { it.delete() }
        } catch (_: Exception) {
        }
    }
}
