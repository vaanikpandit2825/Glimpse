package com.example.glimpse.firebase

import android.util.Log
import com.example.glimpse.model.UserLocation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.FirebaseDatabase
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.model.SavedPlace
import com.example.glimpse.model.GroupMember


class FirebaseRepository {

    private val database = 
GlimpseDatabase.instance
    private val locationsRef = database.getReference("locations")
    private val profilesRef = database.getReference("profiles")
    private val glimpseIdsRef = database.getReference("glimpseIds")
    private val connectionRequestsRef = database.getReference("connectionRequests")
    private val savedPlacesRef=database.getReference("SavedPlaces")

    private val groupsRef=database.getReference("groups")


    fun updateLocation(
        uid: String,
        latitude: Double,
        longitude: Double,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        SharingGate.ensureStarted()
        if (!SharingGate.canShare()) {
            SharingGate.clearPositionOnce(uid)
            onSuccess()
            return
        }

        val location = hashMapOf(
            "latitude" to latitude,
            "longitude" to longitude,
            "timestamp" to System.currentTimeMillis()
        )

        Log.d("FIREBASE", "UID = $uid")
        Log.d("FIREBASE", "Database URL = ${database.reference}")

        locationsRef.child(uid)
            .setValue(location)
            .addOnSuccessListener {
                Log.d("FIREBASE", "LOCATION WRITE SUCCESS")
                onSuccess()

                locationsRef.child(uid)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        Log.d(
                            "FIREBASE",
                            "LOCATION READ BACK = ${snapshot.value}"
                        )
                    }
                    .addOnFailureListener { error ->
                        Log.e(
                            "FIREBASE",
                            "LOCATION READ BACK FAILED",
                            error
                        )
                    }
            }
            .addOnFailureListener { error ->
                Log.e("FIREBASE", "LOCATION WRITE FAILED", error)
                onFailure(error)
            }
    }



    fun getUsersLocations(
        onResult: (List<UserLocation>) -> Unit
    ) {
        val myUid = FirebaseAuth.getInstance().currentUser?.uid

        if (myUid == null) {
            onResult(emptyList())
            return
        }

        fun loadLocations(uids: List<String>) {
            val locations = mutableListOf<UserLocation>()
            var remaining = uids.size

            uids.forEach { uid ->
                locationsRef.child(uid)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        snapshot.getValue(UserLocation::class.java)
                            ?.copy(uid = uid)
                            ?.let { locations.add(it) }

                        remaining--

                        if (remaining == 0) {
                            onResult(locations)
                        }
                    }
                    .addOnFailureListener { error ->
                        Log.e(
                            "FIREBASE",
                            "Failed to read location for $uid",
                            error
                        )

                        remaining--

                        if (remaining == 0) {
                            onResult(locations)
                        }
                    }
            }
        }

        getConnections(
            uid = myUid,

            onResult = { connections ->
                val allowedUids = (
                        listOf(myUid) +
                                connections
                                    .filter { it.senderSharing.location }
                                    .map { it.senderUid }
                        ).distinct()

                loadLocations(allowedUids)
            },

            onFailure = { error ->
                Log.e(
                    "FIREBASE",
                    "Failed to load connections",
                    error
                )

                loadLocations(listOf(myUid))
            }
        )
    }


    fun updateProfilePhoto(
        uid: String,
        photoUrl: String,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        profilesRef
            .child(uid)
            .child("profilePhotoUrl")
            .setValue(photoUrl)
            .addOnSuccessListener {
                Log.d("FIREBASE", "PROFILE PHOTO URL SAVED")
                onSuccess()
            }
            .addOnFailureListener { error ->
                Log.e(
                    "FIREBASE",
                    "FAILED TO SAVE PROFILE PHOTO URL",
                    error
                )
                onFailure(error)
            }
    }

    fun getCurrentUserProfile(
        onResult: (name: String, profilePhotoUrl: String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid

        if (uid == null) {
            onFailure(Exception("User is not logged in"))
            return
        }

        database.getReference("profiles")
            .child(uid)
            .get()
            .addOnSuccessListener { snapshot ->

                val name = snapshot.child("name")
                    .getValue(String::class.java) ?: ""

                val profilePhotoUrl = snapshot.child("profilePhotoUrl")
                    .getValue(String::class.java) ?: ""

                onResult(name, profilePhotoUrl)
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    fun updateProfileName(
        uid: String,
        name: String,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        profilesRef
            .child(uid)
            .child("name")
            .setValue(name)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    private fun generateGlimpseId(): String {
        val characters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        return buildString {
            repeat(8) {
                append(characters.random())
            }
        }
    }

    fun ensureGlimpseId(
        uid: String,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        profilesRef
            .child(uid)
            .child("glimpseId")
            .get()
            .addOnSuccessListener { snapshot ->

                val existingId =
                    snapshot.getValue(String::class.java)

                if (!existingId.isNullOrEmpty()) {
                    onSuccess(existingId)
                    return@addOnSuccessListener
                }

                reserveGlimpseId(
                    uid = uid,
                    onSuccess = onSuccess,
                    onFailure = onFailure
                )
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    private fun reserveGlimpseId(
        uid: String,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val glimpseId = generateGlimpseId()

        glimpseIdsRef
            .child(glimpseId)
            .runTransaction(object : Transaction.Handler {

                override fun doTransaction(
                    currentData: MutableData
                ): Transaction.Result {

                    if (currentData.value != null) {
                        return Transaction.abort()
                    }

                    currentData.value = uid

                    return Transaction.success(currentData)
                }

                override fun onComplete(
                    error: DatabaseError?,
                    committed: Boolean,
                    currentData: DataSnapshot?
                ) {

                    if (error != null) {
                        onFailure(error.toException())
                        return
                    }

                    if (!committed) {
                        reserveGlimpseId(
                            uid = uid,
                            onSuccess = onSuccess,
                            onFailure = onFailure
                        )
                        return
                    }

                    profilesRef
                        .child(uid)
                        .child("glimpseId")
                        .setValue(glimpseId)
                        .addOnSuccessListener {
                            onSuccess(glimpseId)
                        }
                        .addOnFailureListener { saveError ->
                            onFailure(saveError)
                        }
                }
            })
    }

    fun getCurrentUserGlimpseId(
        onResult: (String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid

        if (uid == null) {
            onFailure(Exception("User is not logged in"))
            return
        }

        profilesRef
            .child(uid)
            .child("glimpseId")
            .get()
            .addOnSuccessListener { snapshot ->
                val glimpseId =
                    snapshot.getValue(String::class.java) ?: ""

                onResult(glimpseId)
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    fun findUidByGlimpseId(
        glimpseId: String,
        onSuccess: (String?) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        glimpseIdsRef
            .child(glimpseId.uppercase())
            .get()
            .addOnSuccessListener { snapshot ->
                val uid = snapshot.getValue(String::class.java)
                onSuccess(uid)
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    fun sendConnectionRequest(
        senderUid: String,
        receiverUid: String,
        sharingPermissions: SharingPermissions,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        if (senderUid == receiverUid) {
            onFailure(Exception("You cannot connect with yourself"))
            return
        }

        val requestRef = connectionRequestsRef
            .child(receiverUid)
            .child(senderUid)

        requestRef.get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.exists()) {
                    val status = snapshot
                        .child("status")
                        .getValue(String::class.java)

                    if (status == "pending") {
                        onFailure(
                            Exception("Connection request already sent")
                        )
                        return@addOnSuccessListener
                    }
                }

                val request = hashMapOf(
                    "status" to "pending",
                    "createdAt" to System.currentTimeMillis(),
                    "senderSharing" to mapOf(
                        "location" to sharingPermissions.location,
                        "profile" to sharingPermissions.profile,
                        "locationHistory" to sharingPermissions.locationHistory
                    )
                )

                requestRef
                    .setValue(request)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener {
                        onFailure(it)
                    }
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun getUserProfile(
        uid: String,
        onResult: (name: String, profilePhotoUrl: String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        val profileRef = profilesRef.child(uid)
        profileRef.child("name").get()
            .addOnSuccessListener { nameSnapshot ->
                val name = nameSnapshot
                    .getValue(String::class.java) ?: ""
                profileRef.child("profilePhotoUrl").get()
                    .addOnSuccessListener { photoSnapshot ->
                        val profilePhotoUrl = photoSnapshot
                            .getValue(String::class.java) ?: ""

                        onResult(name, profilePhotoUrl)
                    }
                    .addOnFailureListener { error ->
                        onFailure(error)
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
    fun getIncomingConnectionRequests(
        receiverUid: String,
        onResult: (List<ConnectionRequest>) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        connectionRequestsRef
            .child(receiverUid)
            .get()
            .addOnSuccessListener { snapshot ->

                val requests = snapshot.children.mapNotNull { requestSnapshot ->

                    val senderUid = requestSnapshot.key ?: return@mapNotNull null

                    val status = requestSnapshot
                        .child("status")
                        .getValue(String::class.java) ?: ""

                    if (status != "pending") {
                        return@mapNotNull null
                    }

                    val createdAt = requestSnapshot
                        .child("createdAt")
                        .getValue(Long::class.java) ?: 0L

                    val senderSharing = SharingPermissions(
                        location = requestSnapshot
                            .child("senderSharing/location")
                            .getValue(Boolean::class.java) ?: false,
                        profile = requestSnapshot
                            .child("senderSharing/profile")
                            .getValue(Boolean::class.java) ?: false,
                        locationHistory = requestSnapshot
                            .child("senderSharing/locationHistory")
                            .getValue(Boolean::class.java) ?: false
                    )

                    ConnectionRequest(
                        senderUid = senderUid,
                        status = status,
                        createdAt = createdAt,
                        senderSharing = senderSharing
                    )
                }

                if (requests.isEmpty()) {
                    onResult(emptyList())
                    return@addOnSuccessListener
                }

                val enrichedRequests = mutableListOf<ConnectionRequest>()
                var completed = 0

                requests.forEach { request ->

                    getUserProfile(
                        uid = request.senderUid,
                        onResult = { name, profilePhotoUrl ->

                            enrichedRequests.add(
                                request.copy(
                                    name = name,
                                    profilePhotoUrl = profilePhotoUrl
                                )
                            )

                            completed++

                            if (completed == requests.size) {
                                onResult(
                                    enrichedRequests.sortedByDescending {
                                        it.createdAt
                                    }
                                )
                            }
                        },
                        onFailure = {
                            enrichedRequests.add(request)

                            completed++

                            if (completed == requests.size) {
                                onResult(
                                    enrichedRequests.sortedByDescending {
                                        it.createdAt
                                    }
                                )
                            }
                        }
                    )
                }
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    fun declineConnectionRequest(
        receiverUid: String,
        senderUid: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        connectionRequestsRef
            .child(receiverUid)
            .child(senderUid)
            .removeValue()
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    fun acceptConnectionRequest(
        receiverUid: String,
        senderUid: String,
        sharingPermissions: SharingPermissions,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {

        val signedInUid = FirebaseAuth.getInstance().currentUser?.uid

        if (signedInUid != receiverUid || senderUid == receiverUid) {
            onFailure(
                IllegalStateException(
                    "You are not authorized to accept this connection request."
                )
            )
            return
        }

        val requestRef = connectionRequestsRef
            .child(receiverUid)
            .child(senderUid)

        val receiverConnectionRef = database
            .getReference("connections")
            .child(receiverUid)
            .child(senderUid)

        val senderConnectionRef = database
            .getReference("connections")
            .child(senderUid)
            .child(receiverUid)

        val receiverSharing = mapOf<String, Any>(
            "location" to sharingPermissions.location,
            "profile" to sharingPermissions.profile,
            "locationHistory" to sharingPermissions.locationHistory
        )

        requestRef.get()
            .addOnSuccessListener { snapshot ->
                val requestStatus = snapshot
                    .child("status")
                    .getValue(String::class.java)

                if (requestStatus != "pending") {
                    onFailure(
                        IllegalStateException(
                            "This connection request is no longer pending."
                        )
                    )
                    return@addOnSuccessListener
                }
                val senderSharing = mapOf(
                    "location" to (snapshot.child("senderSharing/location")
                        .getValue(Boolean::class.java) ?: false),
                    "profile" to (snapshot.child("senderSharing/profile")
                        .getValue(Boolean::class.java) ?: false),
                    "locationHistory" to (snapshot.child("senderSharing/locationHistory")
                        .getValue(Boolean::class.java) ?: false)
                )

                val receiverConnection = mapOf(
                    "status" to "connected",
                    "connectedAt" to System.currentTimeMillis(),
                    "sharing" to receiverSharing,
                    "partnerSharing" to senderSharing
                )

                val senderConnection = mapOf(
                    "status" to "connected",
                    "connectedAt" to System.currentTimeMillis(),
                    "sharing" to senderSharing,
                    "partnerSharing" to receiverSharing
                )

                val updates = hashMapOf<String, Any?>(
                    "connections/$receiverUid/$senderUid" to receiverConnection,
                    "connections/$senderUid/$receiverUid" to senderConnection,
                    "connectionRequests/$receiverUid/$senderUid" to null
                )

                database.reference
                    .updateChildren(updates)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener {
                        onFailure(it)
                    }
            }
    }
    fun getConnections(
        uid: String,
        onResult: (List<ConnectionRequest>) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        database
            .getReference("connections")
            .child(uid)
            .get()
            .addOnSuccessListener { snapshot ->

                val connections = snapshot.children.mapNotNull { connectionSnapshot ->

                    val partnerUid =
                        connectionSnapshot.key ?: return@mapNotNull null

                    val status =
                        connectionSnapshot
                            .child("status")
                            .getValue(String::class.java) ?: ""

                    if (status != "connected") {
                        return@mapNotNull null
                    }

                    ConnectionRequest(
                        senderUid = partnerUid,
                        status = status,
                        createdAt = connectionSnapshot
                            .child("connectedAt")
                            .getValue(Long::class.java) ?: 0L,
                        senderSharing = SharingPermissions(
                            location = connectionSnapshot
                                .child("partnerSharing/location")
                                .getValue(Boolean::class.java) ?: false,

                            profile = connectionSnapshot
                                .child("partnerSharing/profile")
                                .getValue(Boolean::class.java) ?: false,

                            locationHistory = connectionSnapshot
                                .child("partnerSharing/locationHistory")
                                .getValue(Boolean::class.java) ?: false
                        )
                    )
                }

                if (connections.isEmpty()) {
                    onResult(emptyList())
                    return@addOnSuccessListener
                }

                val enrichedConnections = mutableListOf<ConnectionRequest>()
                var completed = 0

                connections.forEach { connection ->

                    getUserProfile(
                        uid = connection.senderUid,

                        onResult = { name, profilePhotoUrl ->

                            enrichedConnections.add(
                                connection.copy(
                                    name = name,
                                    profilePhotoUrl = profilePhotoUrl
                                )
                            )

                            completed++

                            if (completed == connections.size) {
                                onResult(
                                    enrichedConnections.sortedByDescending {
                                        it.createdAt
                                    }
                                )
                            }
                        },

                        onFailure = {
                            enrichedConnections.add(connection)

                            completed++

                            if (completed == connections.size) {
                                onResult(
                                    enrichedConnections.sortedByDescending {
                                        it.createdAt
                                    }
                                )
                            }
                        }
                    )
                }
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun savePlace(
        uid:String,
        place:SavedPlace,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ){
        savedPlacesRef
            .child(uid)
            .child(place.id)
            .setValue(place)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun updateSavedPlace(
        uid: String,
        place: SavedPlace,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        savedPlacesRef
            .child(uid)
            .child(place.id)
            .setValue(place)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun deleteSavedPlace(
        uid: String,
        placeId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        savedPlacesRef
            .child(uid)
            .child(placeId)
            .removeValue()
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun getSavedPlaces(
        uid: String,
        onResult: (List<SavedPlace>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        savedPlacesRef
            .child(uid)
            .get()
            .addOnSuccessListener { snapshot ->
                val places = snapshot.children.mapNotNull {child->
                    child.getValue(SavedPlace::class.java)
                }

                onResult(places)
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }
    fun createGroup(
        group: GlimpseGroup,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val groupRef = groupsRef.child(group.id)
        groupRef.setValue(group)
            .addOnSuccessListener {
                val updates = mutableMapOf<String, Any?>()
                group.members.forEach { (memberUid, isMember) ->
                    if (isMember) {
                        updates["userGroups/$memberUid/${group.id}"] = true
                    }
                }
                database.reference
                    .updateChildren(updates)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener { indexError ->
                        groupRef.removeValue()
                            .addOnSuccessListener {
                                onFailure(
                                    IllegalStateException(
                                        "Group indexing failed. Group creation was rolled back.",
                                        indexError
                                    )
                                )
                            }
                            .addOnFailureListener { cleanupError ->
                                onFailure(
                                    IllegalStateException(
                                        "Group indexing and cleanup failed. Group ${group.id} may still exist. Index error: ${indexError.message}",
                                        cleanupError
                                    )
                                )
                            }
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    fun getGroup(
        uid: String,
        onSuccess: (List<GlimpseGroup>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        getIndexedGroups(
            uid = uid,
            onSuccess = onSuccess,
            onFailure = onFailure
        )
    }

    fun getIndexedGroups(
        uid: String,
        onSuccess: (List<GlimpseGroup>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val signedInUid = FirebaseAuth.getInstance()
            .currentUser?.uid
        if (signedInUid != uid) {
            onFailure(
                IllegalStateException("Not authorized to load these groups")
            )
            return
        }
        database.getReference("userGroups")
            .child(uid)
            .get()
            .addOnSuccessListener { indexSnapshot ->

                val groupIds = indexSnapshot.children
                    .mapNotNull { it.key }
                    .distinct()

                if (groupIds.isEmpty()) {
                    onSuccess(emptyList())
                    return@addOnSuccessListener
                }
                val groups = mutableListOf<GlimpseGroup>()
                var remaining = groupIds.size
                var firstError: Exception? = null

                fun completeOne() {
                    remaining--

                    if (remaining == 0) {
                        val error = firstError

                        if (error != null) {
                            onFailure(error)
                        } else {
                            onSuccess(groups)
                        }
                    }
                }
                groupIds.forEach { groupId ->
                    groupsRef.child(groupId)
                        .get()
                        .addOnSuccessListener { snapshot ->

                            val group = snapshot.getValue(
                                GlimpseGroup::class.java
                            )
                            if (group != null &&
                                group.members.containsKey(uid)
                            ) {
                                groups.add(group)
                            }
                            completeOne()
                        }
                        .addOnFailureListener { error ->
                            if (firstError == null) {
                                firstError = error
                            }

                            completeOne()
                        }
                }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    fun addMembersToGroup(
        groupId: String,
        uid: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val currentUid = com.google.firebase.auth.FirebaseAuth
            .getInstance().currentUser?.uid
        if (currentUid == null) {
            onFailure(IllegalStateException("User not signed in"))
            return
        }
        val groupRef = groupsRef.child(groupId)
        val memberRef = groupRef.child("members").child(uid)
        val indexRef = database.reference
            .child("userGroups")
            .child(uid)
            .child(groupId)
        groupRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onFailure(IllegalStateException("Group not found"))
                    return@addOnSuccessListener
                }
                val creatorUid = snapshot.child("createdBy")
                    .getValue(String::class.java)

                if (creatorUid != currentUid) {
                    onFailure(
                        IllegalStateException(
                            "Only the group creator can add members"
                        )
                    )
                    return@addOnSuccessListener
                }
                val alreadyMember = snapshot.child("members")
                    .child(uid)
                    .getValue(Boolean::class.java) == true
                if (alreadyMember) {
                    indexRef.setValue(true)
                        .addOnSuccessListener { onSuccess() }
                        .addOnFailureListener { onFailure(it) }

                    return@addOnSuccessListener
                }
                memberRef.setValue(true)
                    .addOnSuccessListener {
                        indexRef.setValue(true)
                            .addOnSuccessListener {
                                onSuccess()
                            }
                            .addOnFailureListener { indexError ->
                                memberRef.removeValue()
                                    .addOnSuccessListener {
                                        onFailure(
                                            IllegalStateException(
                                                "Adding the member failed; membership was rolled back.",
                                                indexError
                                            )
                                        )
                                    }
                                    .addOnFailureListener { rollbackError ->
                                        onFailure(
                                            IllegalStateException(
                                                "Indexing failed and membership rollback also failed. Check group $groupId.",
                                                rollbackError
                                            )
                                        )
                                    }
                            }
                    }
                    .addOnFailureListener { error ->
                        onFailure(error)
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
    fun removeMemberFromGroup(
        groupId: String,
        uid: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val currentUid = com.google.firebase.auth.FirebaseAuth
            .getInstance().currentUser?.uid
        if (currentUid == null) {
            onFailure(IllegalStateException("User not signed in"))
            return
        }
        groupsRef.child(groupId).get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onFailure(IllegalStateException("Group not found"))
                    return@addOnSuccessListener
                }
                val creatorUid = snapshot.child("createdBy")
                    .getValue(String::class.java)
                if (creatorUid != currentUid) {
                    onFailure(
                        IllegalStateException(
                            "Only the group creator can remove members"
                        )
                    )
                    return@addOnSuccessListener
                }
                if (uid == creatorUid) {
                    onFailure(
                        IllegalStateException(
                            "The group creator cannot remove themselves"
                        )
                    )
                    return@addOnSuccessListener
                }
                val isMember = snapshot.child("members")
                    .child(uid)
                    .getValue(Boolean::class.java) == true

                if (!isMember) {
                    onFailure(
                        IllegalStateException(
                            "This user is not a group member"
                        )
                    )
                    return@addOnSuccessListener
                }
                val updates = mapOf<String, Any?>(
                    "groups/$groupId/members/$uid" to null,
                    "userGroups/$uid/$groupId" to null
                )
                database.reference
                    .updateChildren(updates)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener { error ->
                        onFailure(error)
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }
    fun deleteGroup(
        groupId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val groupRef = groupsRef.child(groupId)
        groupRef.get()
            .addOnSuccessListener { snapshot ->
                if (!snapshot.exists()) {
                    onFailure(
                        IllegalStateException("Group not found")
                    )
                    return@addOnSuccessListener
                }
                val memberUids = snapshot
                    .child("members")
                    .children
                    .mapNotNull { it.key }

                val updates = mutableMapOf<String, Any?>(
                    "groups/$groupId" to null
                )
                memberUids.forEach { uid ->
                    updates["userGroups/$uid/$groupId"] = null
                }
                database.reference
                    .updateChildren(updates)
                    .addOnSuccessListener {
                        onSuccess()
                    }
                    .addOnFailureListener { error ->
                        onFailure(error)
                    }
            }
            .addOnFailureListener { error ->
                onFailure(error)
            }
    }

    fun getGroupMembers(
        memberIds: List<String>,
        onSuccess: (List<GroupMember>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        if (memberIds.isEmpty()) {
            onSuccess(emptyList())
            return
        }

        val members = mutableListOf<GroupMember>()
        var completed = 0

        memberIds.forEach { uid ->
            profilesRef.child(uid)
                .get()
                .addOnSuccessListener { snapshot ->

                    val name = snapshot.child("name")
                        .getValue(String::class.java) ?: ""

                    val profilePhotoUrl = snapshot.child("profilePhotoUrl")
                        .getValue(String::class.java) ?: ""

                    members.add(
                        GroupMember(
                            uid = uid,
                            name = name,
                            profilePhotoUrl = profilePhotoUrl
                        )
                    )

                    completed++

                    if (completed == memberIds.size) {
                        onSuccess(members)
                    }
                }
                .addOnFailureListener {
                    onFailure(it)
                }
        }
    }
    fun getGroupSharingPermissions(
        groupId: String,
        uid: String,
        onSuccess: (SharingPermissions) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        groupsRef
            .child(groupId)
            .child("sharing")
            .child(uid)
            .get()
            .addOnSuccessListener { snapshot ->
                val permissions = SharingPermissions(
                    location = snapshot.child("location")
                        .getValue(Boolean::class.java) ?: false,
                    profile = snapshot.child("profile")
                        .getValue(Boolean::class.java) ?: true,
                    locationHistory = snapshot.child("locationHistory")
                        .getValue(Boolean::class.java) ?: false
                )

                onSuccess(permissions)
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    fun updateGroupSharingPermissions(
        groupId: String,
        uid: String,
        permissions: SharingPermissions,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val sharing = mapOf(
            "location" to permissions.location,
            "profile" to permissions.profile,
            "locationHistory" to permissions.locationHistory
        )

        groupsRef
        groupsRef
            .child(groupId)
            .child("sharing")
            .child(uid)
            .setValue(sharing)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener {
                onFailure(it)
            }
    }

    fun getSharedLocation(
        myUid:String,
        onResult: (List<UserLocation>)->Unit
    ){
        getConnections(
            uid = myUid,
            onResult={connections->
                
            }
        )
    }
}

