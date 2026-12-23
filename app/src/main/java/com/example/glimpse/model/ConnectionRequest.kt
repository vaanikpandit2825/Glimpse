package com.example.glimpse.model

data class ConnectionRequest(
    val senderUid: String = "",
    val status: String = "",
    val createdAt: Long = 0L,
    val name: String = "",
    val profilePhotoUrl: String = "",
    val senderSharing: SharingPermissions = SharingPermissions(),
    /** What I currently share with this person (connections/me/them/sharing). Null for plain requests. */
    val mySharing: SharingPermissions? = null
)