package com.example.glimpse.domain

/** Quiet hours as minutes after midnight. A window may wrap past midnight (22:00 to 07:00). */
object QuietHours {
    fun isQuiet(nowMinuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        if (startMinute == endMinute) return false
        return if (startMinute < endMinute) nowMinuteOfDay in startMinute until endMinute
        else nowMinuteOfDay >= startMinute || nowMinuteOfDay < endMinute
    }
}
