package com.example.glimpse.domain

/** Recent means a recent fix, not proof that the other device is online. */
enum class Freshness {
    LIVE, RECENT, STALE, UNKNOWN;

    companion object {
        const val LIVE_MAX_MS = 2 * 60_000L
        const val RECENT_MAX_MS = 5 * 60_000L

        fun age(nowMs: Long?, timestampMs: Long?): Long? {
            if (nowMs == null) return null
            return timestampMs?.takeIf { it > 0L && nowMs >= it }?.let { nowMs - it }
        }

        fun of(ageMillis: Long?): Freshness = when {
            ageMillis == null || ageMillis < 0 -> UNKNOWN
            ageMillis <= LIVE_MAX_MS -> LIVE
            ageMillis <= RECENT_MAX_MS -> RECENT
            else -> STALE
        }

        fun label(ageMillis: Long?): String = when (of(ageMillis)) {
            LIVE -> "Live"
            RECENT -> "Delayed"
            STALE -> "Last known"
            UNKNOWN -> "Location unavailable"
        }

        fun elapsedLabel(ageMillis: Long?): String? {
            if (ageMillis == null || ageMillis < 0L) return null
            val sec = ageMillis / 1_000L
            val min = sec / 60
            return when {
                sec < 10 -> "Just now"
                sec < 60 -> "$sec s ago"
                min < 60 -> "$min min ago"
                min < 24 * 60 -> "${min / 60} h ago"
                else -> "${min / (24 * 60)} d ago"
            }
        }

        fun detail(ageMillis: Long?): String =
            elapsedLabel(ageMillis)?.let { "${label(ageMillis)} · $it" } ?: label(ageMillis)
    }
}
