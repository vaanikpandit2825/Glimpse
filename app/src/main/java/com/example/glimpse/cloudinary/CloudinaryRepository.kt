package com.example.glimpse.cloudinary

import android.net.Uri
import com.cloudinary.android.MediaManager
import com.example.glimpse.network.PhotoBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.cloudinary.android.callback.ErrorInfo
import com.cloudinary.android.callback.UploadCallback

class CloudinaryRepository {

    companion object {
        private const val UPLOAD_PRESET = "glimpse_profile"
    }

    /**
     * Uploads with a signature from the Worker (the Cloudinary secret stays on the server and the
     * photo always goes to the user's own fixed slot). If the Worker has no Cloudinary secrets
     * configured yet (HTTP 503) it falls back to the old unsigned preset, which anyone who knows
     * the preset name can abuse: disable that preset in Cloudinary once signed uploads work.
     */
    fun uploadProfilePhoto(
        imageUri: Uri,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        CoroutineScope(Dispatchers.Main).launch {
            when (val result = PhotoBackend.uploadSigned(imageUri)) {
                is PhotoBackend.Outcome.Uploaded -> onSuccess(result.url)
                is PhotoBackend.Outcome.Failed -> onFailure(result.message)
                PhotoBackend.Outcome.NotConfigured -> uploadUnsigned(imageUri, onSuccess, onFailure)
            }
        }
    }

    private fun uploadUnsigned(
        imageUri: Uri,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {

        MediaManager.get()
            .upload(imageUri)
            .unsigned(UPLOAD_PRESET)
            .callback(object : UploadCallback {

                override fun onStart(requestId: String) {
                }

                override fun onProgress(
                    requestId: String,
                    bytes: Long,
                    totalBytes: Long
                ) {
                }

                override fun onSuccess(
                    requestId: String,
                    resultData: Map<*, *>
                ) {
                    val secureUrl = resultData["secure_url"] as? String

                    if (secureUrl != null) {
                        onSuccess(secureUrl)
                    } else {
                        onFailure("Cloudinary did not return an image URL")
                    }
                }

                override fun onError(
                    requestId: String,
                    error: ErrorInfo
                ) {
                    onFailure(error.description ?: "Upload failed")
                }

                override fun onReschedule(
                    requestId: String,
                    error: ErrorInfo
                ) {
                    onFailure(
                        error.description ?: "Upload rescheduled"
                    )
                }
            })
            .dispatch()
    }
}