package com.example.glimpse.calling

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

enum class SosVoiceState {
    NEW,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    FAILED,
    CLOSED
}

class SosVoiceEngine(
    context: Context,
    private val onStateChanged: (SosVoiceState) -> Unit,
    private val onLocalDescription: (SessionDescription) -> Unit,
    private val onLocalCandidate: (IceCandidate) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        private val initializationLock = Any()
        private var initialized = false

        private fun initializeFactory(context: Context) {
            synchronized(initializationLock) {
                if (initialized) return
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions
                        .builder(context.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                initialized = true
            }
        }
    }

    private val applicationContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val pendingCandidates = mutableListOf<IceCandidate>()
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var previousAudioMode = AudioManager.MODE_NORMAL
    private var previousSpeakerEnabled = false
    private var audioConfigured = false
    private var remoteDescriptionSet = false
    private var remoteDescriptionPending = false
    private var localDescriptionStarted = false
    private var started = false
    private var closed = false
    private var failed = false
    private var muted = false
    private var speakerEnabled = false

    private fun dispatch(action: () -> Unit) {
        handler.post {
            if (!closed && !failed) {
                action()
            }
        }
    }

    fun start() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (started || closed || failed) return
        if (
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            fail("Microphone permission is required")
            return
        }
        started = true
        try {
            initializeFactory(applicationContext)
            configureAudio()
            val audioDeviceModule = JavaAudioDeviceModule
                .builder(applicationContext)
                .createAudioDeviceModule()
            try {
                factory = PeerConnectionFactory.builder()
                    .setAudioDeviceModule(audioDeviceModule)
                    .createPeerConnectionFactory()
            } finally {
                audioDeviceModule.release()
            }
            val connectionFactory = factory
                ?: throw IllegalStateException(
                    "Unable to initialize WebRTC"
                )
            val iceServers = listOf(
                PeerConnection.IceServer.builder(
                    "stun:stun.l.google.com:19302"
                ).createIceServer()
            )
            val configuration = PeerConnection
                .RTCConfiguration(iceServers)
                .apply {
                    sdpSemantics =
                        PeerConnection.SdpSemantics.UNIFIED_PLAN
                    continualGatheringPolicy =
                        PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
                    iceTransportsType =
                        PeerConnection.IceTransportsType.ALL
                }
            peerConnection = connectionFactory
                .createPeerConnection(
                    configuration,
                    createPeerObserver()
                )
            val peer = peerConnection
                ?: throw IllegalStateException(
                    "Unable to create voice connection"
                )
            audioSource = connectionFactory.createAudioSource(
                MediaConstraints()
            )
            val source = audioSource
                ?: throw IllegalStateException(
                    "Unable to initialize microphone"
                )
            localAudioTrack = connectionFactory.createAudioTrack(
                "glimpse_sos_audio",
                source
            )
            val track = localAudioTrack
                ?: throw IllegalStateException(
                    "Unable to create audio track"
                )
            track.setEnabled(!muted)
            val sender = peer.addTrack(
                track,
                listOf("glimpse_sos_stream")
            )
            if (sender == null) {
                throw IllegalStateException(
                    "Unable to attach microphone"
                )
            }
            onStateChanged(SosVoiceState.CONNECTING)
        } catch (_: Exception) {
            fail("Unable to initialize emergency voice calling")
        }
    }

    fun createOffer() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (
            !started ||
            closed ||
            failed ||
            localDescriptionStarted
        ) return
        val peer = peerConnection ?: return
        localDescriptionStarted = true
        peer.createOffer(
            createDescriptionObserver(),
            MediaConstraints()
        )
    }

    private fun createAnswer() {
        if (
            closed ||
            failed ||
            localDescriptionStarted ||
            !remoteDescriptionSet
        ) return
        val peer = peerConnection ?: return
        localDescriptionStarted = true
        peer.createAnswer(
            createDescriptionObserver(),
            MediaConstraints()
        )
    }

    private fun createDescriptionObserver(): SdpObserver {
        return object : SdpObserver {
            override fun onCreateSuccess(
                description: SessionDescription
            ) {
                dispatch {
                    setLocalDescription(description)
                }
            }

            override fun onCreateFailure(error: String) {
                dispatch {
                    fail("Unable to prepare call connection")
                }
            }

            override fun onSetSuccess() {}

            override fun onSetFailure(error: String) {
                dispatch {
                    fail("Unable to configure call connection")
                }
            }
        }
    }

    private fun setLocalDescription(
        description: SessionDescription
    ) {
        val peer = peerConnection ?: return
        peer.setLocalDescription(
            object : SdpObserver {
                override fun onSetSuccess() {
                    dispatch {
                        onLocalDescription(description)
                    }
                }

                override fun onSetFailure(error: String) {
                    dispatch {
                        fail("Unable to save local call description")
                    }
                }

                override fun onCreateSuccess(
                    description: SessionDescription
                ) {}

                override fun onCreateFailure(error: String) {}
            },
            description
        )
    }

    fun receiveOffer(sdp: String) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!validSdp(sdp)) {
            fail("Invalid incoming call description")
            return
        }
        setRemoteDescription(
            SessionDescription(
                SessionDescription.Type.OFFER,
                sdp
            )
        ) {
            createAnswer()
        }
    }

    fun receiveAnswer(sdp: String) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!validSdp(sdp)) {
            fail("Invalid emergency call answer")
            return
        }
        setRemoteDescription(
            SessionDescription(
                SessionDescription.Type.ANSWER,
                sdp
            )
        ) {}
    }

    private fun validSdp(sdp: String): Boolean {
        return sdp.isNotBlank() && sdp.length <= 65536
    }

    private fun setRemoteDescription(
        description: SessionDescription,
        onSuccess: () -> Unit
    ) {
        if (
            closed ||
            failed ||
            !started ||
            remoteDescriptionSet ||
            remoteDescriptionPending
        ) return
        val peer = peerConnection ?: return
        remoteDescriptionPending = true
        peer.setRemoteDescription(
            object : SdpObserver {
                override fun onSetSuccess() {
                    dispatch {
                        remoteDescriptionPending = false
                        remoteDescriptionSet = true
                        flushPendingCandidates()
                        if (!failed && !closed) {
                            onSuccess()
                        }
                    }
                }

                override fun onSetFailure(error: String) {
                    dispatch {
                        remoteDescriptionPending = false
                        fail("Unable to establish remote connection")
                    }
                }

                override fun onCreateSuccess(
                    description: SessionDescription
                ) {}

                override fun onCreateFailure(error: String) {}
            },
            description
        )
    }

    fun receiveCandidate(candidate: IceCandidate) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (
            closed ||
            failed ||
            !started ||
            candidate.sdp.isBlank() ||
            candidate.sdp.length > 4096 ||
            candidate.sdpMLineIndex < 0
        ) return
        if (!remoteDescriptionSet) {
            if (pendingCandidates.size >= 256) {
                fail("Too many call connection candidates")
                return
            }
            pendingCandidates.add(candidate)
            return
        }
        addCandidate(candidate)
    }

    private fun flushPendingCandidates() {
        val candidates = pendingCandidates.toList()
        pendingCandidates.clear()
        for (candidate in candidates) {
            if (closed || failed) break
            addCandidate(candidate)
        }
    }

    private fun addCandidate(candidate: IceCandidate) {
        val peer = peerConnection ?: return
        if (!peer.addIceCandidate(candidate)) {
            fail("Unable to establish call network route")
        }
    }

    private fun createPeerObserver(): PeerConnection.Observer {
        return object : PeerConnection.Observer {
            override fun onSignalingChange(
                state: PeerConnection.SignalingState
            ) {}

            override fun onIceConnectionChange(
                state: PeerConnection.IceConnectionState
            ) {}

            override fun onIceConnectionReceivingChange(
                receiving: Boolean
            ) {}

            override fun onIceGatheringChange(
                state: PeerConnection.IceGatheringState
            ) {}

            override fun onIceCandidate(
                candidate: IceCandidate
            ) {
                dispatch {
                    onLocalCandidate(candidate)
                }
            }

            override fun onIceCandidatesRemoved(
                candidates: Array<out IceCandidate>
            ) {}

            override fun onAddStream(stream: MediaStream) {}

            override fun onRemoveStream(stream: MediaStream) {}

            override fun onDataChannel(channel: DataChannel) {}

            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(
                receiver: RtpReceiver,
                streams: Array<out MediaStream>
            ) {
                dispatch {
                    val track = receiver.track()
                    if (track is AudioTrack) {
                        track.setEnabled(true)
                    }
                }
            }

            override fun onConnectionChange(
                state: PeerConnection.PeerConnectionState
            ) {
                dispatch {
                    when (state) {
                        PeerConnection.PeerConnectionState.NEW ->
                            onStateChanged(SosVoiceState.NEW)
                        PeerConnection.PeerConnectionState.CONNECTING ->
                            onStateChanged(SosVoiceState.CONNECTING)
                        PeerConnection.PeerConnectionState.CONNECTED ->
                            onStateChanged(SosVoiceState.CONNECTED)
                        PeerConnection.PeerConnectionState.DISCONNECTED ->
                            onStateChanged(SosVoiceState.DISCONNECTED)
                        PeerConnection.PeerConnectionState.FAILED ->
                            fail("Emergency voice connection failed")
                        PeerConnection.PeerConnectionState.CLOSED ->
                            close()
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudio() {
        previousAudioMode = audioManager.mode
        previousSpeakerEnabled = audioManager.isSpeakerphoneOn
        audioConfigured = true
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = speakerEnabled
    }

    fun setMuted(value: Boolean) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed || failed) return
        muted = value
        localAudioTrack?.setEnabled(!value)
    }

    fun isMuted(): Boolean = muted

    @Suppress("DEPRECATION")
    fun setSpeakerEnabled(value: Boolean) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed || failed) return
        speakerEnabled = value
        if (audioConfigured) {
            audioManager.isSpeakerphoneOn = value
        }
    }

    fun isSpeakerEnabled(): Boolean = speakerEnabled

    private fun fail(message: String) {
        if (closed || failed) return
        failed = true
        releaseResources()
        onStateChanged(SosVoiceState.FAILED)
        onError(message)
    }

    fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        releaseResources()
        onStateChanged(SosVoiceState.CLOSED)
    }

    @Suppress("DEPRECATION")
    private fun releaseResources() {
        handler.removeCallbacksAndMessages(null)
        pendingCandidates.clear()
        runCatching {
            localAudioTrack?.setEnabled(false)
        }
        runCatching {
            peerConnection?.close()
        }
        runCatching {
            peerConnection?.dispose()
        }
        peerConnection = null
        runCatching {
            localAudioTrack?.dispose()
        }
        localAudioTrack = null
        runCatching {
            audioSource?.dispose()
        }
        audioSource = null
        runCatching {
            factory?.dispose()
        }
        factory = null
        if (audioConfigured) {
            runCatching {
                audioManager.isSpeakerphoneOn =
                    previousSpeakerEnabled
                audioManager.mode = previousAudioMode
            }
            audioConfigured = false
        }
    }
}