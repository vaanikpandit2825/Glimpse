package com.example.glimpse.domain

/** GLIMPSE IDs are 8 letters/digits. Scanned or typed input is cleaned the same way. */
object GlimpseCode {
    const val LENGTH = 8

    /** Uppercase, letters and digits only, at most [LENGTH] characters (for live typing). */
    fun clean(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }.take(LENGTH)

    /** Returns the 8-character code, or null if [raw] is not exactly one valid code. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim().uppercase()
        if (trimmed.length != LENGTH || !trimmed.all { it.isLetterOrDigit() }) return null
        return trimmed
    }
}
