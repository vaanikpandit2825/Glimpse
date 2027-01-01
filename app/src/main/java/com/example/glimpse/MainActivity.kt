package com.example.glimpse

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.glimpse.Location.SosTrackingRecovery
import com.example.glimpse.auth.EmailOtpBackend
import com.example.glimpse.cloudinary.CloudinaryConfig
import com.example.glimpse.firebase.GlimpseMessagingService
import com.example.glimpse.navigation.AppNavigation
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.android.libraries.places.api.Places
class MainActivity : ComponentActivity() {
    private var incomingSos by mutableStateOf<Pair<String, String>?>(null)
    private var incomingRequestId by mutableStateOf(0L)
    private val sosTrackingRecovery by lazy {
        SosTrackingRecovery(this)
    }
    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CloudinaryConfig.initialize(this)
        com.example.glimpse.firebase.ServerClock.ensureStarted()
        if (!EmailOtpBackend.isEnabledForProject()) {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.let { user ->
                com.example.glimpse.firebase.FirebaseRepository().ensureProfile(
                    uid = user.uid,
                    fallbackName = user.displayName.orEmpty(),
                    onSuccess = { },
                    onFailure = { }
                )
            }
        }
        if (!Places.isInitialized()) {
            Places.initializeWithNewPlacesApiEnabled(
                applicationContext,
                BuildConfig.GOOGLE_PLACES_API_KEY
            )
        }
        if (savedInstanceState == null) {
            handleIncomingSos(intent)
        } else {
            val senderUid = savedInstanceState.getString("pendingSenderUid")
            val eventId = savedInstanceState.getString("pendingEventId")
            incomingRequestId = savedInstanceState.getLong("incomingRequestId", 0L)
            if (
                senderUid != null &&
                eventId != null &&
                isValidKey(senderUid) &&
                isValidKey(eventId)
            ) {
                incomingSos = senderUid to eventId
            }
        }
        enableEdgeToEdge()
        setContent {
            GlimpseTheme {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                    com.example.glimpse.ui.components.OfflineBanner()
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
                        AppNavigation(
                            incomingSenderUid = incomingSos?.first,
                            incomingEventId = incomingSos?.second,
                            incomingRequestId = incomingRequestId,
                            onIncomingSosConsumed = { requestId ->
                                if (requestId == incomingRequestId) {
                                    incomingSos = null
                                    intent?.removeExtra("senderUid")
                                    intent?.removeExtra("eventId")
                                }
                            }
                        )
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            requestNotificationPermission()
        }
    }
    override fun onResume() {
        super.onResume()
        sosTrackingRecovery.start()
        com.example.glimpse.journey.JourneyEngine.onResume(this)
    }
    override fun onPause() {
        sosTrackingRecovery.stop()
        com.example.glimpse.journey.JourneyEngine.onPause()
        super.onPause()
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingSos(intent)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingSenderUid", incomingSos?.first)
        outState.putString("pendingEventId", incomingSos?.second)
        outState.putLong("incomingRequestId", incomingRequestId)
        super.onSaveInstanceState(outState)
    }
    private fun isValidKey(value: String): Boolean {
        return Regex("[A-Za-z0-9_-]{1,128}").matches(value)
    }
    private fun handleIncomingSos(intent: Intent?) {
        if (intent?.action != GlimpseMessagingService.ACTION_OPEN_SOS) {
            return
        }
        val senderUid = intent.getStringExtra("senderUid") ?: return
        val eventId = intent.getStringExtra("eventId") ?: return
        if (!isValidKey(senderUid) || !isValidKey(eventId)) {
            return
        }
        incomingSos = senderUid to eventId
        incomingRequestId++
    }
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    permission
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(permission)
            }
        }
    }
}
