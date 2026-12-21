package com.example.glimpse

import com.example.glimpse.ui.theme.GlimpseTheme
import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.example.glimpse.calling.SosVoiceSignalingController
import com.example.glimpse.calling.SosVoiceState
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.SosCallRepository
import com.example.glimpse.firebase.SosCallSession
import com.example.glimpse.firebase.SosIncomingCallNotification
import com.example.glimpse.ui.screens.SosCallScreen
import com.example.glimpse.ui.screens.SosCallUiState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener

class SosCallActivity : ComponentActivity() {
    private val auth = FirebaseAuth.getInstance()
    private val repository by lazy { SosCallRepository() }
    private val handler = Handler(Looper.getMainLooper())
    private val validKey = Regex("[A-Za-z0-9_-]{1,128}")
    private var senderUid = ""
    private var recipientUid = ""
    private var eventId = ""
    private var invitationCallId = ""
    private var outgoing = false
    private var visible = false
    private var terminal = false
    private var generation = 0L
    private var ringtone: Ringtone? = null
    private var disposeSession: (() -> Unit)? = null
    private var connectionRef: DatabaseReference? = null
    private var connectionListener: ValueEventListener? = null
    private var acknowledgmentRef: DatabaseReference? = null
    private var acknowledgmentListener: ValueEventListener? = null
    private var currentSession: SosCallSession? = null
    private var voiceController: SosVoiceSignalingController? = null
    private var voiceCallId: String? = null
    private var voiceGeneration = 0L
    private var connectedAt = 0L
    private var acknowledgmentKnown = false
    private var permissionPending = false
    private var permissionCallId: String? = null
    private var checking by mutableStateOf(true)
    private var connected by mutableStateOf(false)
    private var actionPending by mutableStateOf(false)
    private var acknowledged by mutableStateOf(false)
    private var contactName by mutableStateOf("Emergency contact")
    private var callState by mutableStateOf(SosCallUiState.INCOMING)
    private var remainingSeconds by mutableIntStateOf(0)
    private var connectedSeconds by mutableLongStateOf(0L)
    private var muted by mutableStateOf(false)
    private var speakerEnabled by mutableStateOf(false)

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val requestedCallId = permissionCallId
        permissionPending = false
        permissionCallId = null
        if (!visible || terminal || !validAccount()) {
            return@registerForActivityResult
        }
        val session = currentSession
        if (
            session == null ||
            session.callId != requestedCallId
        ) {
            actionPending = false
            renderSession(session)
            return@registerForActivityResult
        }
        if (!granted) {
            actionPending = false
            Toast.makeText(
                this,
                "Microphone permission is required for voice calls",
                Toast.LENGTH_LONG
            ).show()
            endLocally(SosCallUiState.FAILED)
            return@registerForActivityResult
        }
        actionPending = false
        if (
            !outgoing &&
            session.status in setOf("offered", "ringing")
        ) {
            submitResponse(true)
        } else {
            maybeStartVoice()
        }
    }

    private val authListener = FirebaseAuth.AuthStateListener {
        if (!validAccount()) {
            endLocally(SosCallUiState.ENDED)
            finish()
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!visible || terminal || isFinishing) return
            val session = currentSession
            if (session != null) {
                val remaining =
                    session.expiresAt - System.currentTimeMillis()
                remainingSeconds = (
                        (remaining.coerceAtLeast(0L) + 999L) / 1000L
                        ).coerceAtMost(30L).toInt()
                if (
                    remaining <= 0L &&
                    callState in setOf(
                        SosCallUiState.INCOMING,
                        SosCallUiState.OUTGOING
                    )
                ) {
                    endLocally(SosCallUiState.MISSED)
                    return
                }
            }
            if (connectedAt > 0L) {
                connectedSeconds = (
                        SystemClock.elapsedRealtime() - connectedAt
                        ).coerceAtLeast(0L) / 1000L
            }
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        outgoing = intent.getBooleanExtra("outgoing", false)
        senderUid = intent.getStringExtra("senderUid").orEmpty()
        recipientUid = intent.getStringExtra("recipientUid").orEmpty()
        eventId = intent.getStringExtra("eventId").orEmpty()
        invitationCallId = intent.getStringExtra("callId").orEmpty()
        if (
            !BuildConfig.IS_STAGING ||
            !validKey.matches(senderUid) ||
            !validKey.matches(eventId) ||
            !validAccount() ||
            (!outgoing && !validKey.matches(invitationCallId))
        ) {
            finish()
            return
        }
        if (!outgoing) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            SosIncomingCallNotification.cancel(
                this,
                invitationCallId
            )
        }
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SECURE
        )
        setContent {
            MaterialTheme {
                if (checking) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color(0xFF10121D)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = GlimpseTheme.colors.accentSoft
                            )
                            Text(
                                text = "Checking emergency call...",
                                color = GlimpseTheme.colors.onAccent
                            )
                            TextButton(onClick = { finish() }) {
                                Text("Close")
                            }
                        }
                    }
                } else {
                    SosCallScreen(
                        contactName = contactName,
                        callState = callState,
                        remainingRingSeconds = remainingSeconds,
                        connectedSeconds = connectedSeconds,
                        muted = muted,
                        speakerEnabled = speakerEnabled,
                        acknowledged = acknowledged,
                        canAcknowledge = false,
                        actionPending = actionPending,
                        onAnswer = { answerCall() },
                        onDecline = { submitResponse(false) },
                        onEndCall = {
                            endLocally(SosCallUiState.ENDED)
                        },
                        onToggleMute = { toggleMute() },
                        onToggleSpeaker = { toggleSpeaker() },
                        onAcknowledge = {},
                        onClose = { finish() }
                    )
                }
            }
        }
    }

    private fun validAccount(): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return if (outgoing) {
            uid == senderUid
        } else {
            validKey.matches(recipientUid) &&
                    uid == recipientUid &&
                    senderUid != recipientUid
        }
    }

    private fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing || terminal || !validAccount()) return
        visible = true
        generation++
        checking = true
        connected = false
        acknowledgmentKnown = false
        currentSession = null
        actionPending = permissionPending
        auth.addAuthStateListener(authListener)
        observeConnection()
        observeAcknowledgment()
        observeSessions()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun isCurrent(value: Long): Boolean {
        return visible &&
                !terminal &&
                !isFinishing &&
                generation == value &&
                validAccount()
    }

    private fun observeConnection() {
        val value = generation
        val ref = GlimpseDatabase.instance
            .getReference(".info/connected")
        connectionRef = ref
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isCurrent(value)) return
                connected =
                    snapshot.getValue(Boolean::class.java) == true
                if (!connected) {
                    stopRingtone()
                    if (voiceController != null) {
                        endLocally(SosCallUiState.FAILED)
                    }
                } else {
                    renderSession(currentSession)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (isCurrent(value)) {
                    endLocally(SosCallUiState.FAILED)
                }
            }
        }
        connectionListener = listener
        ref.addValueEventListener(listener)
    }

    private fun observeAcknowledgment() {
        val value = generation
        val ref = GlimpseDatabase.instance
            .getReference("sosAcknowledgements")
            .child(senderUid)
            .child(eventId)
        acknowledgmentRef = ref
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isCurrent(value)) return
                acknowledgmentKnown = true
                acknowledged = snapshot.exists()
                if (acknowledged && voiceController == null) {
                    endLocally(SosCallUiState.ENDED)
                } else {
                    renderSession(currentSession)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (isCurrent(value)) {
                    endLocally(SosCallUiState.FAILED)
                }
            }
        }
        acknowledgmentListener = listener
        ref.addValueEventListener(listener)
    }

    private fun observeSessions() {
        val value = generation
        val failure: (Exception) -> Unit = {
            if (isCurrent(value)) {
                endLocally(SosCallUiState.FAILED)
            }
        }
        disposeSession = if (outgoing) {
            repository.observeOutgoingCalls(
                eventId = eventId,
                onChanged = { sessions ->
                    if (isCurrent(value)) {
                        val active = sessions.filter {
                            it.status in setOf(
                                "offered",
                                "ringing",
                                "answered",
                                "connecting",
                                "connected"
                            )
                        }
                        val selected = active.firstOrNull {
                            it.status in setOf(
                                "answered",
                                "connecting",
                                "connected"
                            )
                        } ?: active.firstOrNull()
                        renderSession(selected)
                    }
                },
                onFailure = failure
            )
        } else {
            repository.observeIncomingCall(
                senderUid = senderUid,
                eventId = eventId,
                callId = invitationCallId,
                onChanged = {
                    if (isCurrent(value)) {
                        renderSession(it)
                    }
                },
                onFailure = failure
            )
        }
    }

    private fun renderSession(session: SosCallSession?) {
        if (!visible || terminal || !validAccount()) return
        if (session == null) {
            if (currentSession != null) {
                endLocally(SosCallUiState.ENDED)
            }
            return
        }
        if (
            voiceCallId != null &&
            voiceCallId != session.callId
        ) {
            endLocally(SosCallUiState.ENDED)
            return
        }
        val previousId = currentSession?.callId
        currentSession = session
        if (previousId != session.callId) {
            contactName = "Emergency contact"
            loadContactName(session)
        }
        checking = false
        val remaining =
            session.expiresAt - System.currentTimeMillis()
        remainingSeconds = (
                (remaining.coerceAtLeast(0L) + 999L) / 1000L
                ).coerceAtMost(30L).toInt()
        when (session.status) {
            "offered", "ringing" -> {
                if (acknowledged) {
                    endLocally(SosCallUiState.ENDED)
                    return
                }
                if (remaining <= 0L) {
                    endLocally(SosCallUiState.MISSED)
                    return
                }
                callState = if (outgoing) {
                    SosCallUiState.OUTGOING
                } else {
                    SosCallUiState.INCOMING
                }
                actionPending = permissionPending ||
                        (!outgoing && session.response.isNotBlank())
                if (
                    !outgoing &&
                    connected &&
                    acknowledgmentKnown &&
                    !actionPending
                ) {
                    startRingtone()
                } else {
                    stopRingtone()
                }
            }
            "answered", "connecting", "connected" -> {
                stopRingtone()
                actionPending = permissionPending
                callState = if (
                    voiceController?.getState() ==
                    SosVoiceState.CONNECTED
                ) {
                    SosCallUiState.CONNECTED
                } else {
                    SosCallUiState.CONNECTING
                }
                maybeStartVoice()
            }
            "declined" ->
                endLocally(SosCallUiState.DECLINED)
            "missed" ->
                endLocally(SosCallUiState.MISSED)
            "ended" ->
                endLocally(SosCallUiState.ENDED)
            else ->
                endLocally(SosCallUiState.FAILED)
        }
    }

    private fun answerCall() {
        val session = currentSession ?: return
        if (
            outgoing ||
            terminal ||
            !connected ||
            !acknowledgmentKnown ||
            acknowledged ||
            actionPending ||
            callState != SosCallUiState.INCOMING ||
            session.expiresAt <= System.currentTimeMillis()
        ) return
        if (!hasMicrophonePermission()) {
            requestMicrophone(session.callId)
            return
        }
        submitResponse(true)
    }

    private fun requestMicrophone(callId: String) {
        if (permissionPending || terminal) return
        permissionPending = true
        permissionCallId = callId
        actionPending = true
        stopRingtone()
        microphonePermission.launch(
            Manifest.permission.RECORD_AUDIO
        )
    }

    private fun submitResponse(answer: Boolean) {
        val session = currentSession ?: return
        if (
            outgoing ||
            terminal ||
            !connected ||
            !acknowledgmentKnown ||
            acknowledged ||
            actionPending ||
            !validAccount() ||
            callState != SosCallUiState.INCOMING ||
            session.expiresAt <= System.currentTimeMillis()
        ) return
        if (answer && !hasMicrophonePermission()) return
        val value = generation
        actionPending = true
        stopRingtone()
        repository.submitResponse(
            senderUid = senderUid,
            eventId = eventId,
            callId = session.callId,
            answer = answer,
            onSuccess = {
                if (isCurrent(value)) {
                    Toast.makeText(
                        this,
                        "Waiting for call confirmation",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onFailure = {
                if (isCurrent(value)) {
                    actionPending = false
                    Toast.makeText(
                        this,
                        "Call response could not be submitted",
                        Toast.LENGTH_SHORT
                    ).show()
                    renderSession(currentSession)
                }
            }
        )
    }

    private fun maybeStartVoice() {
        val session = currentSession ?: return
        if (
            !visible ||
            terminal ||
            !connected ||
            !acknowledgmentKnown ||
            acknowledged ||
            !validAccount() ||
            voiceController != null ||
            voiceCallId != null ||
            permissionPending ||
            session.status !in setOf("answered", "connecting")
        ) return
        if (session.expiresAt <= System.currentTimeMillis()) {
            endLocally(SosCallUiState.FAILED)
            return
        }
        if (!hasMicrophonePermission()) {
            requestMicrophone(session.callId)
            return
        }
        stopRingtone()
        voiceCallId = session.callId
        voiceGeneration++
        val value = voiceGeneration
        val controller = SosVoiceSignalingController(
            context = this,
            session = session,
            outgoing = outgoing,
            onStateChanged = { state ->
                if (
                    visible &&
                    !terminal &&
                    voiceGeneration == value &&
                    validAccount()
                ) {
                    handleVoiceState(state)
                }
            },
            onError = { message ->
                if (
                    visible &&
                    voiceGeneration == value &&
                    validAccount()
                ) {
                    Toast.makeText(
                        this,
                        message,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
        voiceController = controller
        callState = SosCallUiState.CONNECTING
        controller.start()
    }

    private fun handleVoiceState(state: SosVoiceState) {
        when (state) {
            SosVoiceState.NEW,
            SosVoiceState.CONNECTING,
            SosVoiceState.DISCONNECTED -> {
                callState = SosCallUiState.CONNECTING
            }
            SosVoiceState.CONNECTED -> {
                if (connectedAt == 0L) {
                    connectedAt = SystemClock.elapsedRealtime()
                }
                callState = SosCallUiState.CONNECTED
                actionPending = false
            }
            SosVoiceState.FAILED -> {
                endLocally(SosCallUiState.FAILED)
            }
            SosVoiceState.CLOSED -> {
                endLocally(SosCallUiState.ENDED)
            }
        }
    }

    private fun toggleMute() {
        if (callState != SosCallUiState.CONNECTED) return
        val controller = voiceController ?: return
        controller.setMuted(!muted)
        muted = controller.isMuted()
    }

    private fun toggleSpeaker() {
        if (callState != SosCallUiState.CONNECTED) return
        val controller = voiceController ?: return
        controller.setSpeakerEnabled(!speakerEnabled)
        speakerEnabled = controller.isSpeakerEnabled()
    }

    private fun loadContactName(session: SosCallSession) {
        val value = generation
        val uid = if (outgoing) {
            session.recipientUid
        } else {
            session.senderUid
        }
        GlimpseDatabase.instance
            .getReference("profiles")
            .child(uid)
            .child("name")
            .get()
            .addOnSuccessListener { snapshot ->
                if (
                    isCurrent(value) &&
                    currentSession?.callId == session.callId
                ) {
                    contactName = snapshot
                        .getValue(String::class.java)
                        .orEmpty()
                        .ifBlank { "Emergency contact" }
                }
            }
    }

    private fun startRingtone() {
        if (
            !visible ||
            terminal ||
            !connected ||
            outgoing ||
            acknowledged ||
            actionPending ||
            ringtone?.isPlaying == true
        ) return
        try {
            ringtone = RingtoneManager.getRingtone(
                applicationContext,
                RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_RINGTONE
                )
            )?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(
                        AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                    )
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SONIFICATION
                    )
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        } catch (_: Exception) {
            ringtone = null
        }
    }

    private fun stopRingtone() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    private fun releaseVoice() {
        voiceGeneration++
        val controller = voiceController
        voiceController = null
        controller?.close()
    }

    private fun endLocally(state: SosCallUiState) {
        if (terminal) return
        terminal = true
        checking = false
        actionPending = false
        callState = state
        handler.removeCallbacks(ticker)
        stopRingtone()
        releaseVoice()
        detachListeners()
    }

    private fun detachListeners() {
        disposeSession?.invoke()
        disposeSession = null
        connectionListener?.let {
            connectionRef?.removeEventListener(it)
        }
        acknowledgmentListener?.let {
            acknowledgmentRef?.removeEventListener(it)
        }
        connectionRef = null
        connectionListener = null
        acknowledgmentRef = null
        acknowledgmentListener = null
    }

    override fun onStop() {
        visible = false
        generation++
        handler.removeCallbacks(ticker)
        stopRingtone()
        if (voiceCallId != null && !terminal) {
            endLocally(SosCallUiState.ENDED)
        }
        releaseVoice()
        detachListeners()
        auth.removeAuthStateListener(authListener)
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopRingtone()
        releaseVoice()
        detachListeners()
        super.onDestroy()
    }
}