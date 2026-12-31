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

/** Asks the free Cloudflare Worker to push a place alert to eligible connections. */
object AlertBackend {
    private const val BASE_URL = "https://glimpse-sos-backend.vaanikpandit-dev.workers.dev"
    private val client = OkHttpClient()

    suspend fun notifyPlaceAlert(placeId: String, placeName: String, event: String): Boolean {
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return false
            val token = user.getIdToken(false).await().token ?: return false
            val body = JSONObject()
                .put("placeId", placeId)
                .put("placeName", placeName)
                .put("event", event)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL/alerts/notify")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { it.isSuccessful }
            }
        } catch (e: Exception) {
            false
        }
    }

    /** kind: started | arrived | overdue | cancelled. The Worker re-checks the stored journey state. */
    suspend fun notifyJourney(journeyId: String, kind: String, expectedOwner: String? = null): Boolean {
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return false
            if (expectedOwner != null && user.uid != expectedOwner) return false
            val token = user.getIdToken(false).await().token ?: return false
            if (FirebaseAuth.getInstance().currentUser?.uid != user.uid) return false
            val body = JSONObject()
                .put("journeyId", journeyId)
                .put("kind", kind)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL/journey/notify")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { it.isSuccessful }
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun notifySpeed(speedKmh: Double, limitKmh: Int): Boolean {
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return false
            val token = user.getIdToken(false).await().token ?: return false
            val body = JSONObject()
                .put("speedKmh", speedKmh)
                .put("limitKmh", limitKmh)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL/alerts/speed")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { it.isSuccessful }
            }
        } catch (e: Exception) {
            false
        }
    }

    /** kind: created | cancelled. The Worker re-checks the stored meet-up. */
    suspend fun notifyMeetup(meetupId: String, kind: String): Boolean {
        return try {
            val user = FirebaseAuth.getInstance().currentUser ?: return false
            val token = user.getIdToken(false).await().token ?: return false
            val body = JSONObject()
                .put("meetupId", meetupId)
                .put("kind", kind)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$BASE_URL/meetup/notify")
                .header("Authorization", "Bearer $token")
                .post(body)
                .build()
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { it.isSuccessful }
            }
        } catch (e: Exception) {
            false
        }
    }
}
