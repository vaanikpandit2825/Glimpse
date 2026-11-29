package com.example.glimpse.firebase

import com.google.firebase.auth.FirebaseAuth

class SosCallbackRepository {
    private val auth = FirebaseAuth.getInstance()
    private val functions = GlimpseFunctions.instance
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
    private val validPhone = Regex("\\+[1-9][0-9]{7,14}")
    fun getCallbackNumber(
        senderUid: String,
        eventId: String,
        onSuccess: (String) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val uid = auth.currentUser?.uid
        if (uid == null || uid == senderUid ||
            !validKey.matches(senderUid) || !validKey.matches(eventId)
        ) {
            onFailure("Invalid emergency callback request.")
            return
        }
        functions.getHttpsCallable("getSosCallbackNumber")
            .call(mapOf("senderUid" to senderUid, "eventId" to eventId))
            .addOnSuccessListener { result ->
                if (auth.currentUser?.uid != uid) {
                    onFailure("Your account has changed.")
                    return@addOnSuccessListener
                }
                val data = result.data as? Map<*, *>
                val phoneNumber = data?.get("phoneNumber") as? String
                if (data?.get("available") == true &&
                    phoneNumber != null && validPhone.matches(phoneNumber)
                ) {
                    onSuccess(phoneNumber)
                } else {
                    onFailure("The sender has not enabled emergency callbacks or has no verified phone number.")
                }
            }
            .addOnFailureListener {
                onFailure("Unable to retrieve the emergency callback number.")
            }
    }
}