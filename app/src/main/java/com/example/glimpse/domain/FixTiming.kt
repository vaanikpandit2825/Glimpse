package com.example.glimpse.domain

/** Pure normal-location timestamp policy: use monotonic sample age, never the phone wall clock of a fix. */
object FixTiming {
    const val MAX_FIX_AGE_MS = 30_000L

    fun ageMillis(elapsedNowMs: Long, fixElapsedMs: Long): Long? {
        if (fixElapsedMs <= 0L || elapsedNowMs < fixElapsedMs) return null
        return (elapsedNowMs - fixElapsedMs).takeIf { it <= MAX_FIX_AGE_MS }
    }

    /** Freeze the capture time at submission. SDK transport delays must not make this fix younger. */
    fun captureTime(serverNowMs: Long, elapsedNowMs: Long, fixElapsedMs: Long): Long? {
        val age = ageMillis(elapsedNowMs, fixElapsedMs) ?: return null
        if (serverNowMs <= age) return null
        return serverNowMs - age
    }

    fun newerThanLastAttempt(fixElapsedMs: Long, lastAttemptElapsedMs: Long?): Boolean =
        fixElapsedMs > 0L && (lastAttemptElapsedMs == null || fixElapsedMs > lastAttemptElapsedMs)
}
