package com.example.glimpse.network

import android.net.Uri
import com.example.glimpse.cloudinary.CloudinaryConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Signed profile-photo upload: ask the Worker for a signature, then upload straight to Cloudinary. */
object PhotoBackend {
    private const val BASE_URL = "https://glimpse-sos-backend.vaanikpandit-dev.workers.dev"
    private const val MAX_BYTES = 5 * 1024 * 1024
    private val client = OkHttpClient()

    sealed class Outcome {
        data class Uploaded(val url: String) : Outcome()
        data class Failed(val message: String) : Outcome()
        /** The Worker has no Cloudinary secrets yet. */
        object NotConfigured : Outcome()
    }

    suspend fun uploadSigned(uri: Uri): Outcome = withContext(Dispatchers.IO) {
        try {
            val context = CloudinaryConfig.appContext ?: return@withContext Outcome.Failed("App is not ready. Try again.")
            val user = FirebaseAuth.getInstance().currentUser ?: return@withContext Outcome.Failed("Please log in first.")
            val token = user.getIdToken(false).await().token ?: return@withContext Outcome.Failed("Please log in again.")

            // Read the photo first so an oversized file never costs a signature.
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) return@withContext Outcome.Failed("Photo is too large (max 5 MB).")
                }
                out.toByteArray()
            } ?: return@withContext Outcome.Failed("Could not read the photo.")

            val signRequest = Request.Builder()
                .url("$BASE_URL/photo/sign")
                .header("Authorization", "Bearer $token")
                .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val sign = client.newCall(signRequest).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                when {
                    response.code == 503 -> return@withContext Outcome.NotConfigured
                    !response.isSuccessful -> return@withContext Outcome.Failed(
                        json?.optString("error")?.takeIf { it.isNotBlank() } ?: "Could not start the upload."
                    )
                    json == null -> return@withContext Outcome.Failed("Unexpected response from the server.")
                    else -> json
                }
            }

            val params = sign.getJSONObject("params")
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", "photo", bytes.toRequestBody("application/octet-stream".toMediaType()))
                .addFormDataPart("api_key", sign.getString("apiKey"))
                .addFormDataPart("signature", sign.getString("signature"))
                .addFormDataPart("signature_algorithm", sign.getString("signatureAlgorithm"))
            params.keys().forEach { key -> form.addFormDataPart(key, params.getString(key)) }

            val upload = Request.Builder()
                .url("https://api.cloudinary.com/v1_1/${CloudinaryConfig.CLOUD_NAME}/image/upload")
                .post(form.build())
                .build()
            client.newCall(upload).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                val url = json?.optString("secure_url").orEmpty()
                if (response.isSuccessful && url.startsWith("https://")) Outcome.Uploaded(url)
                else Outcome.Failed(json?.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: "Upload failed.")
            }
        } catch (e: Exception) {
            Outcome.Failed("Upload failed. Check your connection and try again.")
        }
    }
}
