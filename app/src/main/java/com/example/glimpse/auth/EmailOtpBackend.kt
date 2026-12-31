package com.example.glimpse.auth

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class EmailOtpSendResult(
    val verified: Boolean,
    val resendAfterSeconds: Int
)

class EmailOtpException(
    message: String,
    val retryAfterSeconds: Int = 0
) : Exception(message)

object EmailOtpBackend {
    private const val PROJECT_ID = "glimpse-staging-28022505"
    private const val BASE_URL = "https://glimpse-sos-backend-staging.vaanikpandit-dev.workers.dev"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(65, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    fun isEnabledForProject(): Boolean =
        FirebaseApp.getInstance().options.projectId == PROJECT_ID

    private fun requireAccount(user: FirebaseUser, email: String) {
        if (!isEnabledForProject()) {
            throw EmailOtpException("Email OTP is available only in the staging app.")
        }
        val active = FirebaseAuth.getInstance().currentUser
        if (active?.uid != user.uid || active?.email != email || email.isBlank()) {
            throw EmailOtpException("Your account has changed. Sign in again.")
        }
    }

    suspend fun refreshVerified(user: FirebaseUser, email: String): Boolean {
        requireAccount(user, email)
        user.reload().await()
        requireAccount(user, email)
        val active = FirebaseAuth.getInstance().currentUser
        if (active?.isEmailVerified != true) return false
        val token = active.getIdToken(true).await()
        requireAccount(user, email)
        if (token.claims["email_verified"] != true) {
            throw EmailOtpException("Unable to confirm verification. Please try again.")
        }
        return true
    }

    suspend fun send(user: FirebaseUser, email: String): EmailOtpSendResult {
        val data = post(user, email, "/auth/email-otp/send", JSONObject())
        if (data.optBoolean("verified")) {
            if (!refreshVerified(user, email)) {
                throw EmailOtpException("Unable to confirm verification. Please try again.")
            }
            return EmailOtpSendResult(true, 0)
        }
        if (!data.optBoolean("sent")) {
            throw EmailOtpException("Email delivery was not confirmed.")
        }
        return EmailOtpSendResult(
            false,
            data.optInt("resendAfterSeconds", 60).coerceIn(0, 300)
        )
    }

    suspend fun verify(user: FirebaseUser, email: String, code: String) {
        if (!Regex("^[0-9]{6}$").matches(code)) {
            throw EmailOtpException("Enter your six-digit code.")
        }
        val data = post(
            user,
            email,
            "/auth/email-otp/verify",
            JSONObject().put("code", code)
        )
        if (!data.optBoolean("verified") || !refreshVerified(user, email)) {
            throw EmailOtpException("Unable to confirm verification. Please try again.")
        }
    }

    private suspend fun post(
        user: FirebaseUser,
        email: String,
        path: String,
        body: JSONObject
    ): JSONObject {
        requireAccount(user, email)
        val idToken = user.getIdToken(true).await().token
            ?: throw EmailOtpException("Please sign in again.")
        requireAccount(user, email)
        val request = Request.Builder()
            .url(BASE_URL + path)
            .header("Authorization", "Bearer $idToken")
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody(jsonType))
            .build()

        val result = withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val data = runCatching { JSONObject(raw) }.getOrNull()
                if (!response.isSuccessful) {
                    val retry = data?.optInt("retryAfterSeconds", 0)
                        ?.coerceIn(0, 300) ?: 0
                    val message = when (response.code) {
                        401 -> "Your session has expired. Sign in again."
                        503 -> "Email verification is not enabled yet."
                        429 -> if (retry > 0) {
                            "Please wait before requesting another code."
                        } else {
                            "Daily verification limit reached. Try again tomorrow."
                        }
                        400 -> when {
                            data?.optString("error") == "Incorrect verification code." ->
                                "Incorrect verification code."
                            path.endsWith("/verify") ->
                                "Code expired or unavailable. Request a new code."
                            else -> "Unable to request a verification code."
                        }
                        409 -> "Another verification request is in progress. Try again."
                        else -> "Unable to confirm the request. Check your inbox or try again."
                    }
                    throw EmailOtpException(message, retry)
                }
                data ?: throw EmailOtpException("Invalid response from verification service.")
            }
        }
        requireAccount(user, email)
        return result
    }
}
