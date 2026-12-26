package com.example.glimpse.domain

enum class ActivityKind { PLACE, SPEED, JOURNEY, MEETUP }

data class ActivityItem(val kind: ActivityKind, val title: String, val detail: String, val timeMs: Long)

/** Builds one newest-first feed out of the separate histories. Pure so it can be unit tested. */
object ActivityFeed {
    fun place(name: String, event: String, timeMs: Long) = ActivityItem(
        ActivityKind.PLACE,
        (if (event == "arrived") "Arrived at " else "Left ") + name.ifBlank { "a saved place" },
        "Place alert", timeMs
    )

    fun speed(speedKmh: Double, limitKmh: Int, timeMs: Long) = ActivityItem(
        ActivityKind.SPEED, "Speed alert: ${Math.round(speedKmh)} km/h", "Limit was $limitKmh km/h", timeMs
    )

    fun journey(destination: String, status: String, timeMs: Long): ActivityItem {
        val state = when (status) {
            "active" -> "In progress"
            "arrived" -> "Arrived safely"
            "overdue" -> "Did not arrive on time"
            "cancelled" -> "Cancelled"
            else -> status
        }
        return ActivityItem(ActivityKind.JOURNEY, "Journey to ${destination.ifBlank { "a saved place" }}", state, timeMs)
    }

    fun meetup(title: String, status: String, timeMs: Long) = ActivityItem(
        ActivityKind.MEETUP, "Meet-up: $title", if (status == "cancelled") "Cancelled" else "Scheduled", timeMs
    )

    fun merge(sources: List<List<ActivityItem>>, limit: Int = 50): List<ActivityItem> =
        sources.flatten().filter { it.timeMs > 0 }.sortedByDescending { it.timeMs }.take(limit)
}
