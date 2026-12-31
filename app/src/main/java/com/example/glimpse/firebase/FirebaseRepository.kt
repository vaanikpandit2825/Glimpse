package com.example.glimpse.firebase

import android.util.Log
import com.example.glimpse.model.UserLocation
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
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
            // Stamped by the server, so a wrong phone clock cannot make the rules reject the write.
            "timestamp" to ServerValue.TIMESTAMP
        )

        locationsRef.child(uid)
            .setValue(location)
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { error ->
                Log.e("FIREBASE", "LOCATION WRITE FAILED", error)
                Diag.fail("location.write", error)
                onFailure(error)
            }
    }



    /** Normal-only write: preserve the acquisition timestamp even if RTDB transmits it later. */
    fun updateNormalLocation(
        uid: String,
        latitude: Double,
        longitude: Double,
        capturedAtMillis: Long,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        SharingGate.ensureStarted()
        if (FirebaseAuth.getInstance().currentUser?.uid != uid ||
            !LocationConnectivity.connected || !SharingGate.canShare()
        ) {
            onFailure(IllegalStateException("Location sharing unavailable"))
            return
        }
        val location = mapOf(
            "latitude" to latitude,
            "longitude" to longitude,
            "timestamp" to capturedAtMillis
        )
        locationsRef.child(uid).setValue(location)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { error ->
                Diag.fail("location.normal.write", error)
                onFailure(error)
            }
    }

    fun getUsersLocations(onResult: (List<UserLocation>) -> Unit) {
        getLocationSnapshot { _, locations -> onResult(locations) }
    }

    /**
     * Re-read the connection permission mirror and every authorized location together.
     * Fail closed on a denied/missing/malformed read, sign-out or known backend disconnect.
     * The server's location read rules are authoritative, including Invisible Mode and blocks.
     */
    fun getLocationSnapshot(onResult: (List<ConnectionRequest>, List<UserLocation>) -> Unit) {
        val myUid = FirebaseAuth.getInstance().currentUser?.uid
        LocationConnectivity.ensureStarted()
        val connectionEpoch = LocationConnectivity.generation
        fun stillConnected() = myUid != null &&
            FirebaseAuth.getInstance().currentUser?.uid == myUid &&
            LocationConnectivity.connected && LocationConnectivity.generation == connectionEpoch

        if (!stillConnected() || myUid == null) {
            onResult(emptyList(), emptyList())
            return
        }

        fun loadLocations(connections: List<ConnectionRequest>) {
            if (!stillConnected()) {
                onResult(emptyList(), emptyList())
                return
            }
            val allowedUids = (listOf(myUid) + connections.filter { it.senderSharing.location }
                .map { it.senderUid }).distinct()
            val locations = mutableListOf<UserLocation>()
            var remaining = allowedUids.size
            fun completed() {
                remaining--
                if (remaining == 0) {
                    if (stillConnected()) onResult(connections, locations.toList())
                    else onResult(emptyList(), emptyList())
                }
            }

            allowedUids.forEach { uid ->
                locationsRef.child(uid).get()
                    .addOnSuccessListener { snapshot ->
                        // Never make missing/invalid coordinates look like the model's (0,0) default.
                        try {
                            val latitude = snapshot.child("latitude").getValue(Double::class.java)
                            val longitude = snapshot.child("longitude").getValue(Double::class.java)
                            val timestamp = snapshot.child("timestamp").getValue(Long::class.java)
                            if (latitude != null && longitude != null && timestamp != null &&
                                latitude.isFinite() && longitude.isFinite() &&
                                latitude in -90.0..90.0 && longitude in -180.0..180.0 && timestamp > 0L
                            ) locations.add(UserLocation(uid, latitude, longitude, timestamp))
                        } catch (error: Exception) {
                            Diag.fail("location.parse", error)
                        }
                        completed()
                    }
                    .addOnFailureListener { error ->
                        Diag.fail("location.read", error)
                        completed()
                    }
            }
        }

        getConnections(uid = myUid, onResult = { loadLocations(it) }, onFailure = {
            Diag.fail("location.connections", it)
            onResult(emptyList(), emptyList())
        })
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

    private companion object {
        /** Callbacks waiting on an in-flight ensureGlimpseId per user. */
        val ensureWaiters = HashMap<String, MutableList<Pair<(String) -> Unit, (Exception) -> Unit>>>()
    }

    private fun generateGlimpseId(): String {
        val characters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        return buildString {
            repeat(8) {
                append(characters.random())
            }
        }
    }

    /**
     * Makes sure the signed-in user has exactly one GLIMPSE ID. Safe to call from several screens at
     * once: concurrent calls for the same user share one attempt, so two IDs are never reserved.
     */
    fun ensureGlimpseId(
        uid: String,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        synchronized(ensureWaiters) {
            val waiting = ensureWaiters[uid]
            if (waiting != null) {
                waiting.add(onSuccess to onFailure)
                return
            }
            ensureWaiters[uid] = mutableListOf(onSuccess to onFailure)
        }
        fun finish(id: String?, error: Exception?) {
            val callbacks = synchronized(ensureWaiters) { ensureWaiters.remove(uid).orEmpty() }
            if (id != null) {
                Diag.ok("glimpseId.ensure")
                callbacks.forEach { it.first(id) }
            } else {
                Diag.fail("glimpseId.ensure", error)
                callbacks.forEach { it.second(error ?: Exception("Could not set up your GLIMPSE ID")) }
            }
        }
        profilesRef
            .child(uid)
            .child("glimpseId")
            .get()
            .addOnSuccessListener { snapshot ->
                val existingId = snapshot.getValue(String::class.java)
                if (!existingId.isNullOrEmpty()) {
                    finish(existingId, null)
                    return@addOnSuccessListener
                }
                reserveGlimpseId(
                    uid = uid,
                    attemptsLeft = 8,
                    onSuccess = { finish(it, null) },
                    onFailure = { finish(null, it) }
                )
            }
            .addOnFailureListener { error -> finish(null, error) }
    }

    /**
     * Repairs an account whose profile is missing or incomplete (for example when signup was
     * interrupted after the Firebase account was created). Only missing fields are written, so an
     * existing name, photo or GLIMPSE ID is never overwritten and no second account is created.
     */
    fun ensureProfile(
        uid: String,
        fallbackName: String,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit = {}
    ) {
        val ref = profilesRef.child(uid)
        ref.child("name").get()
            .addOnSuccessListener { nameSnap ->
                ref.child("profilePhotoUrl").get()
                    .addOnSuccessListener { photoSnap ->
                        val updates = HashMap<String, Any>()
                        if (nameSnap.getValue(String::class.java).isNullOrBlank()) {
                            updates["name"] = fallbackName.trim().take(80).ifBlank { "GLIMPSE user" }
                        }
                        if (!photoSnap.exists()) updates["profilePhotoUrl"] = ""
                        val next = { ensureGlimpseId(uid, onSuccess, onFailure) }
                        if (updates.isEmpty()) {
                            next()
                        } else {
                            ref.updateChildren(updates)
                                .addOnSuccessListener { Diag.ok("profile.repair"); next() }
                                .addOnFailureListener { Diag.fail("profile.repair", it); onFailure(it) }
                        }
                    }
                    .addOnFailureListener { Diag.fail("profile.read", it); onFailure(it) }
            }
            .addOnFailureListener { Diag.fail("profile.read", it); onFailure(it) }
    }

    private fun reserveGlimpseId(
        uid: String,
        attemptsLeft: Int,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        if (attemptsLeft <= 0) {
            onFailure(Exception("Could not find a free GLIMPSE ID. Please try again."))
            return
        }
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
                            attemptsLeft = attemptsLeft - 1,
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
                    "createdAt" to ServerValue.TIMESTAMP,
                    "senderSharing" to mapOf(
                        "location" to sharingPermissions.location,
                        "profile" to sharingPermissions.profile,
                        "locationHistory" to sharingPermissions.locationHistory
                    )
                )

                requestRef
                    .setValue(request)
                    .addOnSuccessListener {
                        Diag.ok("connection.request.send")
                        onSuccess()
                    }
                    .addOnFailureListener {
                        Diag.fail("connection.request.send", it)
                        onFailure(it)
                    }
            }
            .addOnFailureListener {
                Diag.fail("connection.request.check", it)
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
                    "connectedAt" to ServerValue.TIMESTAMP,
                    "sharing" to receiverSharing,
                    "partnerSharing" to senderSharing
                )

                val senderConnection = mapOf(
                    "status" to "connected",
                    "connectedAt" to ServerValue.TIMESTAMP,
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
                        Diag.ok("connection.accept")
                        onSuccess()
                    }
                    .addOnFailureListener {
                        Diag.fail("connection.accept", it)
                        onFailure(it)
                    }
            }
            .addOnFailureListener {
                // Previously a failed read of the request was swallowed and the button did nothing.
                Diag.fail("connection.accept.read", it)
                onFailure(it)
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
                        ),
                        mySharing = SharingPermissions(
                            location = connectionSnapshot
                                .child("sharing/location")
                                .getValue(Boolean::class.java) ?: false,
                            profile = connectionSnapshot
                                .child("sharing/profile")
                                .getValue(Boolean::class.java) ?: false,
                            locationHistory = connectionSnapshot
                                .child("sharing/locationHistory")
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

    /**
     * Change what I share with one connection. The write to my own `sharing` node is authoritative
     * (the location read rule checks it), so a failure there is reported. The mirror into the other
     * person's informational `partnerSharing` copy is best effort and never fails the call.
     */
    fun updateMySharing(
        myUid: String,
        partnerUid: String,
        sharing: SharingPermissions,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val signedInUid = FirebaseAuth.getInstance().currentUser?.uid
        if (signedInUid != myUid || partnerUid == myUid) {
            onFailure(IllegalStateException("You are not signed in."))
            return
        }
        val value = mapOf<String, Any>(
            "location" to sharing.location,
            "profile" to sharing.profile,
            "locationHistory" to sharing.locationHistory
        )
        val connections = database.getReference("connections")
        connections.child(myUid).child(partnerUid).child("sharing").setValue(value)
            .addOnSuccessListener {
                connections.child(partnerUid).child(myUid).child("partnerSharing").setValue(value)
                    .addOnFailureListener { Diag.fail("updateMySharing.mirror", it) }
                onSuccess()
            }
            .addOnFailureListener {
                Diag.fail("updateMySharing", it)
                onFailure(it)
            }
    }

    /** Remove a connection for both people in one atomic update. Either party may do this. */
    fun removeConnection(
        myUid: String,
        partnerUid: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val signedInUid = FirebaseAuth.getInstance().currentUser?.uid
        if (signedInUid != myUid || partnerUid == myUid) {
            onFailure(IllegalStateException("You are not signed in."))
            return
        }
        database.getReference().updateChildren(
            mapOf<String, Any?>(
                "connections/$myUid/$partnerUid" to null,
                "connections/$partnerUid/$myUid" to null
            )
        )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener {
                Diag.fail("removeConnection", it)
                onFailure(it)
            }
    }
}

