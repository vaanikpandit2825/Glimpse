package com.example.glimpse.firebase

import android.util.Log
import com.example.glimpse.BuildConfig
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.database.DatabaseException

/**
 * Diagnostic log lines for debug and staging builds only (tag GLIMPSE_DIAG). They contain the
 * operation name and a safe error code, never emails, passwords, tokens, UIDs or locations.
 * Release builds log nothing.
 */
object Diag {
    private const val TAG = "GLIMPSE_DIAG"

    fun ok(operation: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "$operation ok")
    }

    fun fail(operation: String, error: Throwable?) {
        if (BuildConfig.DEBUG) Log.w(TAG, "$operation FAILED ${describe(error)}")
    }

    /** Only error codes and class names. Database messages such as "Permission denied" are fixed strings. */
    fun describe(error: Throwable?): String = when (error) {
        null -> "unknown"
        is FirebaseAuthException -> "auth:${error.errorCode}"
        is DatabaseException -> "db:${(error.message ?: "").take(60)}"
        is FirebaseException -> "firebase:${error.javaClass.simpleName}"
        else -> error.javaClass.simpleName
    }

    /** Short text a person can act on, without internal details. */
    fun friendly(error: Throwable?): String {
        val text = (error?.message ?: "").lowercase()
        return when {
            text.contains("permission") ->
                "The server refused this. Make sure your phone's date and time are set to automatic, then try again."
            text.contains("offline") || text.contains("network") || text.contains("unable to resolve") ->
                "No connection. Check your internet and try again."
            else -> "Something went wrong. Please try again."
        }
    }
}
