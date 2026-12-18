package com.example.glimpse.domain

/** How recent a shared location is. Pure logic so it can be unit tested. */
enum class Freshness {
    LIVE, RECENT, STALE, UNKNOWN;

    companion object {
        const val LIVE_MAX_MS = 2 * 60_000L
        const val RECENT_MAX_MS = 15 * 60_000L

        fun of(ageMillis: Long?): Freshness = when {
            ageMillis == null || ageMillis < 0 -> UNKNOWN
            ageMillis <= LIVE_MAX_MS -> LIVE
            ageMillis <= RECENT_MAX_MS -> RECENT
            else -> STALE
        }

        fun label(ageMillis: Long?): String {
            if (ageMillis == null || ageMillis < 0) return "No location"
            val min = ageMillis / 60_000L
            return when {
                ageMillis <= LIVE_MAX_MS -> "Live"
                min < 60 -> "$min min ago"
                min < 24 * 60 -> "${min / 60} h ago"
                else -> "${min / (24 * 60)} d ago"
            }
        }
    }
}
