
package com.example.glimpse.network

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object SosBackend {

    private const val BASE_URL =
        "https://glimpse-sos-backend.vaanikpandit-dev.workers.dev"

    private val client = OkHttpClient()

    suspend fun notifySos(
        senderUid: String,
        eventId: String
    ): Result<Unit> {
        return try {
            val user = FirebaseAuth.getInstance().currentUser
                ?: return Result.failure(
                    IllegalStateException("Please log in first.")
                )

            if (user.uid != senderUid) {
                return Result.failure(
                    SecurityException(
                        "SOS sender does not match logged-in user."
                    )
                )
            }

            val idToken = user.getIdToken(false).await().token
                ?: return Result.failure(
                    IllegalStateException(
                        "Could not obtain Firebase ID token."
                    )
                )

            val body = JSONObject()
                .put("eventId", eventId)
                .toString()
                .toRequestBody(
                    "application/json; charset=utf-8".toMediaType()
                )

            val request = Request.Builder()
                .url("$BASE_URL/sos/notify")
                .header("Authorization", "Bearer $idToken")
                .post(body)
                .build()

            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val responseBody =
                        response.body?.string().orEmpty()

                    android.util.Log.d(
                        "GLIMPSE_SOS",
                        "Backend HTTP ${response.code}: $responseBody"
                    )

                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "SOS backend failed (HTTP ${response.code}): " +
                                        responseBody
                            )
                        )
                    }

                    val json = runCatching {
                        JSONObject(responseBody)
                    }.getOrNull()

                    val notificationStatus =
                        json?.optString("notificationStatus", "")

                    if (
                        notificationStatus == "failed" ||
                        notificationStatus == "partially_sent"
                    ) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "SOS notification status: $notificationStatus. " +
                                        responseBody
                            )
                        )
                    }

                    Result.success(Unit)
                }
            }
        } catch (error: Exception) {
            android.util.Log.e(
                "GLIMPSE_SOS",
                "SOS backend request failed",
                error
            )
            Result.failure(error)
        }
    }

    data class AckResult(val acknowledgedBy: String, val firstResponder: Boolean)

    /** Creates the SOS event on the Worker. Returns the event ID. */
    suspend fun createSos(requestId: String): Result<String> {
        val json = post("/sos/create", JSONObject().put("requestId", requestId))
            .getOrElse { return Result.failure(it) }
        val eventId = json.optString("eventId", "")
        return if (json.optBoolean("success", false) && eventId.isNotBlank()) Result.success(eventId)
        else Result.failure(IllegalStateException("Unable to confirm emergency creation."))
    }

    suspend fun acknowledgeSos(senderUid: String, eventId: String): Result<AckResult> {
        val json = post("/sos/acknowledge", JSONObject().put("senderUid", senderUid).put("eventId", eventId))
            .getOrElse { return Result.failure(it) }
        val by = json.optString("acknowledgedBy", "")
        return if (json.optBoolean("acknowledged", false) && by.isNotBlank())
            Result.success(AckResult(by, json.optBoolean("firstResponder", false)))
        else Result.failure(IllegalStateException("Unable to confirm emergency acknowledgment."))
    }

    /** POST with the user's ID token. Failure messages come from the server's "error" field. */
    private suspend fun post(path: String, body: JSONObject): Result<JSONObject> {
        return try {
            val user = FirebaseAuth.getInstance().currentUser
                ?: return Result.failure(IllegalStateException("Please log in first."))
            val token = user.getIdToken(false).await().token
                ?: return Result.failure(IllegalStateException("Could not obtain Firebase ID token."))
            val request = Request.Builder()
                .url("$BASE_URL$path")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (!response.isSuccessful) {
                        Result.failure(
                            IllegalStateException(
                                json?.optString("error")?.takeIf { it.isNotBlank() }
                                    ?: "Emergency service unavailable (HTTP ${response.code})."
                            )
                        )
                    } else if (json == null) {
                        Result.failure(IllegalStateException("Unexpected response from emergency service."))
                    } else {
                        Result.success(json)
                    }
                }
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
}
