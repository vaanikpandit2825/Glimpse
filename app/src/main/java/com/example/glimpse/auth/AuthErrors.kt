package com.example.glimpse.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException

/** Plain-language auth errors. The pure [login] overload is unit-tested. */
object AuthErrors {
    private val badCredentials = setOf(
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_INVALID_LOGIN_CREDENTIALS",
        "ERROR_WRONG_PASSWORD",
        "ERROR_USER_NOT_FOUND"
    )

    fun login(code: String?, network: Boolean): String = when {
        network -> "No connection. Check your internet and try again."
        code in badCredentials -> "That email and password don't match. Check them and try again."
        code == "ERROR_INVALID_EMAIL" -> "That email address doesn't look right."
        code == "ERROR_USER_DISABLED" -> "This account has been disabled."
        code == "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a few minutes and try again."
        else -> "Couldn't sign in. Try again in a moment."
    }

    fun reset(code: String?, network: Boolean): String = when {
        network -> "No connection. Check your internet and try again."
        code == "ERROR_INVALID_EMAIL" -> "That email address doesn't look right."
        code == "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a few minutes and try again."
        else -> "Couldn't send the reset email. Try again in a moment."
    }

    fun forLogin(error: Throwable?): String =
        login((error as? FirebaseAuthException)?.errorCode, error is FirebaseNetworkException)

    fun forReset(error: Throwable?): String =
        reset((error as? FirebaseAuthException)?.errorCode, error is FirebaseNetworkException)

    fun signup(code: String?, network: Boolean): String = when {
        network -> "No connection. Check your internet and try again."
        code == "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with this email already exists. Try signing in instead."
        code == "ERROR_WEAK_PASSWORD" -> "Choose a stronger password (at least 6 characters)."
        code == "ERROR_INVALID_EMAIL" -> "That email address doesn't look right."
        code == "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Wait a few minutes and try again."
        else -> "Couldn't create your account. Try again in a moment."
    }

    /** Keeps the repository's own "account created but profile setup failed" guidance intact. */
    fun forSignup(error: Throwable?): String {
        val m = error?.message
        if (m != null && m.startsWith("Your account was created")) return m
        return signup((error as? FirebaseAuthException)?.errorCode, error is FirebaseNetworkException)
    }
}
