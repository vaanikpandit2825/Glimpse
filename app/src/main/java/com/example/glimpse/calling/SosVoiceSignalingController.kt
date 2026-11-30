package com.example.glimpse.calling

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.glimpse.BuildConfig
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.SosCallSession
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

class SosVoiceSignalingController(
    context: Context,
    private val session: SosCallSession,
    private val outgoing: Boolean,
    private val onStateChanged: (SosVoiceState) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        private const val MAX_CANDIDATES = 256
        private const val MAX_CANDIDATE_LENGTH = 4096
        private const val MAX_SDP_LENGTH = 65536
        private const val CONNECTION_TIMEOUT_MS = 60000L
        private const val DISCONNECT_TIMEOUT_MS = 10000L
    }

    private val applicationContext = context.applicationContext
    private val auth = FirebaseAuth.getInstance()
    private val database = GlimpseDatabase.instance
    private val handler = Handler(Looper.getMainLooper())
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
    private val listeners =
        mutableListOf<Pair<DatabaseReference, ValueEventListener>>()
    private val receivedCandidateIds = mutableSetOf<String>()
    private var engine: SosVoiceEngine? = null
    private var signalRef: DatabaseReference? = null
    private var started = false
    private var closed = false
    private var failed = false
    private var generation = 0L
    private var localDescriptionSent = false
    private var remoteDescriptionReceived = false
    private var sentCandidateCount = 0
    private var voiceState = SosVoiceState.NEW
    private val expectedUid =
        if (outgoing) session.senderUid else session.recipientUid
    private val localDescriptionKey =
        if (outgoing) "offer" else "answer"
    private val remoteDescriptionKey =
        if (outgoing) "answer" else "offer"
    private val localCandidateKey =
        if (outgoing) "senderCandidates" else "recipientCandidates"
    private val remoteCandidateKey =
        if (outgoing) "recipientCandidates" else "senderCandidates"
    private val authListener = FirebaseAuth.AuthStateListener {
        if (it.currentUser?.uid != expectedUid) {
            fail("Emergency call account changed")
        }
    }
    private val connectionTimeout = Runnable {
        if (
            isActive() &&
            voiceState != SosVoiceState.CONNECTED
        ) {
            fail("Emergency voice connection timed out")
        }
    }
    private val disconnectTimeout = Runnable {
        if (
            isActive() &&
            voiceState == SosVoiceState.DISCONNECTED
        ) {
            fail("Emergency voice connection was lost")
        }
    }

    private fun valid(value: String): Boolean {
        return validKey.matches(value) &&
                value !in setOf(
            "__proto__",
            "constructor",
            "prototype"
        )
    }

    private fun validSession(): Boolean {
        return BuildConfig.IS_STAGING &&
                valid(session.senderUid) &&
                valid(session.recipientUid) &&
                valid(session.eventId) &&
                valid(session.callId) &&
                session.senderUid != session.recipientUid &&
                session.round in 1..5 &&
                session.status in setOf(
            "answered",
            "connecting"
        ) &&
                session.expiresAt > System.currentTimeMillis() &&
                auth.currentUser?.uid == expectedUid
    }

    private fun isActive(): Boolean {
        return started &&
                !closed &&
                !failed &&
                auth.currentUser?.uid == expectedUid
    }

    private fun isCurrent(value: Long): Boolean {
        return isActive() && generation == value
    }

    fun start() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (started || closed || failed) return
        if (!validSession()) {
            fail("Emergency voice session is unavailable")
            return
        }
        started = true
        generation++
        val value = generation
        val ref = database.getReference("sosCallSignals")
            .child(session.senderUid)
            .child(session.eventId)
            .child(session.recipientUid)
            .child(session.callId)
        signalRef = ref
        auth.addAuthStateListener(authListener)
        updateState(SosVoiceState.CONNECTING)
        val remaining =
            session.expiresAt - System.currentTimeMillis()
        handler.postDelayed(
            connectionTimeout,
            remaining.coerceIn(1L, CONNECTION_TIMEOUT_MS)
        )
        ref.child(localDescriptionKey)
            .get()
            .addOnSuccessListener { snapshot ->
                if (!isCurrent(value)) {
                    return@addOnSuccessListener
                }
                if (snapshot.exists()) {
                    fail("This voice session has already been initialized")
                    return@addOnSuccessListener
                }
                initializeEngine(value)
            }
            .addOnFailureListener {
                if (isCurrent(value)) {
                    fail("Voice signaling access was denied or unavailable")
                }
            }
    }

    private fun initializeEngine(value: Long) {
        if (!isCurrent(value)) return
        val voiceEngine = SosVoiceEngine(
            context = applicationContext,
            onStateChanged = { state ->
                if (isCurrent(value)) {
                    handleVoiceState(state)
                }
            },
            onLocalDescription = { description ->
                if (isCurrent(value)) {
                    publishDescription(description)
                }
            },
            onLocalCandidate = { candidate ->
                if (isCurrent(value)) {
                    publishCandidate(candidate)
                }
            },
            onError = { message ->
                if (isCurrent(value)) {
                    fail(message)
                }
            }
        )
        engine = voiceEngine
        voiceEngine.start()
        if (!isCurrent(value)) return
        observeRemoteDescription()
        observeRemoteCandidates()
        if (outgoing && isCurrent(value)) {
            voiceEngine.createOffer()
        }
    }

    private fun publishDescription(
        description: SessionDescription
    ) {
        if (!isActive() || localDescriptionSent) return
        val expectedType = if (outgoing) {
            SessionDescription.Type.OFFER
        } else {
            SessionDescription.Type.ANSWER
        }
        if (
            description.type != expectedType ||
            description.description.isBlank() ||
            description.description.length > MAX_SDP_LENGTH
        ) {
            fail("Invalid local voice description")
            return
        }
        val ref = signalRef ?: return
        val value = generation
        localDescriptionSent = true
        ref.child(localDescriptionKey)
            .setValue(description.description)
            .addOnFailureListener {
                if (isCurrent(value)) {
                    fail("Unable to send voice connection description")
                }
            }
    }

    private fun observeRemoteDescription() {
        val ref = signalRef
            ?.child(remoteDescriptionKey)
            ?: return
        val value = generation
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (
                    !isCurrent(value) ||
                    remoteDescriptionReceived ||
                    !snapshot.exists()
                ) return
                val description = snapshot.value as? String
                if (
                    description.isNullOrBlank() ||
                    description.length > MAX_SDP_LENGTH
                ) {
                    fail("Invalid remote voice description")
                    return
                }
                remoteDescriptionReceived = true
                if (outgoing) {
                    engine?.receiveAnswer(description)
                } else {
                    engine?.receiveOffer(description)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (isCurrent(value)) {
                    fail("Remote voice description is unavailable")
                }
            }
        }
        listeners.add(ref to listener)
        ref.addValueEventListener(listener)
    }

    private fun publishCandidate(candidate: IceCandidate) {
        if (!isActive()) return
        if (
            candidate.sdp.isBlank() ||
            candidate.sdpMLineIndex < 0
        ) return
        if (sentCandidateCount >= MAX_CANDIDATES) {
            fail("Voice connection candidate limit reached")
            return
        }
        val payload = try {
            JSONObject()
                .put(
                    "sdpMid",
                    candidate.sdpMid ?: JSONObject.NULL
                )
                .put(
                    "sdpMLineIndex",
                    candidate.sdpMLineIndex
                )
                .put("candidate", candidate.sdp)
                .toString()
        } catch (_: Exception) {
            fail("Unable to prepare voice connection candidate")
            return
        }
        if (payload.length > MAX_CANDIDATE_LENGTH) {
            fail("Voice connection candidate is too large")
            return
        }
        val ref = signalRef
            ?.child(localCandidateKey)
            ?.push()
            ?: return
        val value = generation
        sentCandidateCount++
        ref.setValue(payload)
            .addOnFailureListener {
                if (isCurrent(value)) {
                    fail("Unable to exchange voice connection candidates")
                }
            }
    }

    private fun observeRemoteCandidates() {
        val ref = signalRef
            ?.child(remoteCandidateKey)
            ?: return
        val value = generation
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isCurrent(value)) return
                if (snapshot.childrenCount > MAX_CANDIDATES) {
                    fail("Too many remote voice connection candidates")
                    return
                }
                for (child in snapshot.children) {
                    if (!isCurrent(value)) break
                    val id = child.key ?: continue
                    if (!valid(id)) continue
                    if (!receivedCandidateIds.add(id)) continue
                    val payload = child.value as? String
                    val candidate = parseCandidate(payload)
                    if (candidate == null) {
                        fail("Invalid remote voice connection candidate")
                        return
                    }
                    engine?.receiveCandidate(candidate)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (isCurrent(value)) {
                    fail("Remote voice candidates are unavailable")
                }
            }
        }
        listeners.add(ref to listener)
        ref.addValueEventListener(listener)
    }

    private fun parseCandidate(payload: String?): IceCandidate? {
        if (
            payload.isNullOrBlank() ||
            payload.length > MAX_CANDIDATE_LENGTH
        ) return null
        return try {
            val json = JSONObject(payload)
            val mid = if (json.isNull("sdpMid")) {
                null
            } else {
                json.getString("sdpMid")
            }
            val index = json.getInt("sdpMLineIndex")
            val candidate = json.getString("candidate")
            if (
                index < 0 ||
                index > 16 ||
                candidate.isBlank() ||
                candidate.length > MAX_CANDIDATE_LENGTH ||
                (mid != null && mid.length > 128)
            ) {
                null
            } else {
                IceCandidate(mid, index, candidate)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun handleVoiceState(state: SosVoiceState) {
        if (!isActive()) return
        when (state) {
            SosVoiceState.NEW -> Unit
            SosVoiceState.CONNECTING -> {
                updateState(SosVoiceState.CONNECTING)
            }
            SosVoiceState.CONNECTED -> {
                handler.removeCallbacks(connectionTimeout)
                handler.removeCallbacks(disconnectTimeout)
                updateState(SosVoiceState.CONNECTED)
            }
            SosVoiceState.DISCONNECTED -> {
                handler.removeCallbacks(disconnectTimeout)
                handler.postDelayed(
                    disconnectTimeout,
                    DISCONNECT_TIMEOUT_MS
                )
                updateState(SosVoiceState.DISCONNECTED)
            }
            SosVoiceState.FAILED -> {
                fail("Emergency voice connection failed")
            }
            SosVoiceState.CLOSED -> {
                close()
            }
        }
    }

    private fun updateState(state: SosVoiceState) {
        if (voiceState == state) return
        voiceState = state
        onStateChanged(state)
    }

    fun setMuted(value: Boolean) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!isActive()) return
        engine?.setMuted(value)
    }

    fun setSpeakerEnabled(value: Boolean) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!isActive()) return
        engine?.setSpeakerEnabled(value)
    }

    fun isMuted(): Boolean {
        return engine?.isMuted() ?: false
    }

    fun isSpeakerEnabled(): Boolean {
        return engine?.isSpeakerEnabled() ?: false
    }

    fun getState(): SosVoiceState {
        return voiceState
    }

    private fun fail(message: String) {
        if (closed || failed) return
        failed = true
        releaseResources()
        updateState(SosVoiceState.FAILED)
        onError(message)
    }

    fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        releaseResources()
        updateState(SosVoiceState.CLOSED)
    }

    private fun releaseResources() {
        generation++
        handler.removeCallbacksAndMessages(null)
        auth.removeAuthStateListener(authListener)
        for ((ref, listener) in listeners) {
            ref.removeEventListener(listener)
        }
        listeners.clear()
        receivedCandidateIds.clear()
        val currentEngine = engine
        engine = null
        currentEngine?.close()
        signalRef = null
    }
}