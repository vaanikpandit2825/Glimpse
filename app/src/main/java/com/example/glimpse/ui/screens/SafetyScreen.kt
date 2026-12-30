package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.example.glimpse.Location.SosLocationService
import com.example.glimpse.firebase.GlimpseDatabase
import com.example.glimpse.firebase.SOSRepository
import com.example.glimpse.model.SOSEvent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date
private val SafetyPurple: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF4F46E5)
private val SafetyPurpleSoft: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFEDEBFF)
private val SafetyRed: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.safety else Color(0xFFDC3545)
private val SafetyRedSoft: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.safetySoft else Color(0xFFFFEAEE)
private val SafetyInk: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF111827)
private val SafetyMuted: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF6B7280)
private val SafetyBackground: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF8F9FC)
private val SafetyBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairline else Color(0xFFE7E9F0)
private val SafetyGreen: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.live else Color(0xFF15803D)
private enum class SenderSafetyState {
    Loading,
    Ready,
    Countdown,
    Creating,
    Active,
    Failed
}
@Composable
fun SafetyScreen(
    navController: NavController,
    incomingSenderUid: String? = null,
    incomingEventId: String? = null
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val database = remember { GlimpseDatabase.instance }
    val repository = remember { SOSRepository() }
    var currentUid by remember {
        mutableStateOf(auth.currentUser?.uid)
    }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            currentUid = it.currentUser?.uid
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }
    key(currentUid) {
        val uid = currentUid
        var state by remember {
            mutableStateOf(SenderSafetyState.Loading)
        }
        var activeEvent by remember {
            mutableStateOf<SOSEvent?>(null)
        }
        var countdown by remember {
            mutableIntStateOf(3)
        }
        var errorMessage by remember {
            mutableStateOf("")
        }
        var statusMessage by remember {
            mutableStateOf("")
        }
        var trackingRequested by remember {
            mutableStateOf(false)
        }
        var connected by remember {
            mutableStateOf(false)
        }
        var acknowledgedBy by remember {
            mutableStateOf<String?>(null)
        }
        var acknowledgmentMethod by remember {
            mutableStateOf("")
        }
        var acknowledgmentAvailable by remember {
            mutableStateOf(false)
        }
        var closingEvent by remember {
            mutableStateOf(false)
        }
        var confirmationAction by remember {
            mutableStateOf<String?>(null)
        }
        var reloadKey by remember {
            mutableIntStateOf(0)
        }
        var activeEventCount by remember {
            mutableIntStateOf(0)
        }
        var pendingCreation by remember {
            mutableStateOf(false)
        }
        fun hasLocationPermission(): Boolean {
            val fine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }
        fun requestEmergencyTracking(event: SOSEvent) {
            if (
                auth.currentUser?.uid != event.userUid ||
                event.status != "active"
            ) {
                return
            }
            trackingRequested = SosLocationService.start(
                context = context,
                senderUid = event.userUid,
                eventId = event.id
            )
            statusMessage = if (trackingRequested) {
                "Emergency tracking requested. Check the tracking notification for upload status."
            } else {
                "Emergency tracking could not start. Check location permissions and resume tracking."
            }
        }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            val event = activeEvent
            if (event != null && hasLocationPermission()) {
                requestEmergencyTracking(event)
            } else {
                statusMessage =
                    "Location permission is unavailable. SOS remains active, but live tracking may be unavailable."
            }
        }
        DisposableEffect(database) {
            val reference = database.getReference(".info/connected")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    connected = snapshot.getValue(Boolean::class.java) == true
                }
                override fun onCancelled(error: DatabaseError) {
                    connected = false
                }
            }
            reference.addValueEventListener(listener)
            onDispose {
                reference.removeEventListener(listener)
            }
        }
        DisposableEffect(uid, reloadKey) {
            if (uid == null) {
                state = SenderSafetyState.Failed
                errorMessage = "Please log in to use Emergency SOS."
                onDispose {}
            } else {
                val query = database.getReference("sosEvents")
                    .child(uid)
                    .orderByChild("status")
                    .equalTo("active")
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (auth.currentUser?.uid != uid) {
                            return
                        }
                        val events = snapshot.children.mapNotNull { child ->
                            runCatching {
                                child.getValue(SOSEvent::class.java)
                            }.getOrNull()?.takeIf {
                                it.id == child.key &&
                                        it.userUid == uid &&
                                        it.status == "active"
                            }
                        }
                        activeEventCount = events.size
                        val event = events.firstOrNull {
                            it.id == activeEvent?.id
                        } ?: events.maxByOrNull {
                            it.createdAt
                        }
                        if (event != null) {
                            activeEvent = event
                            if (!pendingCreation) {
                                state = SenderSafetyState.Active
                            }
                        } else if (!pendingCreation) {
                            activeEvent = null
                            trackingRequested = false
                            if (state != SenderSafetyState.Countdown) {
                                state = SenderSafetyState.Ready
                            }
                        }
                    }
                    override fun onCancelled(error: DatabaseError) {
                        errorMessage = error.message
                        if (activeEvent == null) {
                            state = SenderSafetyState.Failed
                        }
                    }
                }
                query.addValueEventListener(listener)
                onDispose {
                    query.removeEventListener(listener)
                }
            }
        }
        val eventId = activeEvent?.id
        DisposableEffect(uid, eventId) {
            acknowledgedBy = null
            acknowledgmentMethod = ""
            acknowledgmentAvailable = false
            if (uid == null || eventId == null) {
                onDispose {}
            } else {
                val reference = database.getReference("sosAcknowledgements")
                    .child(uid)
                    .child(eventId)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (
                            auth.currentUser?.uid != uid ||
                            activeEvent?.id != eventId
                        ) {
                            return
                        }
                        acknowledgedBy = snapshot.child("acknowledgedBy")
                            .getValue(String::class.java)
                        acknowledgmentMethod = snapshot.child("method")
                            .getValue(String::class.java).orEmpty()
                        acknowledgmentAvailable = true
                    }
                    override fun onCancelled(error: DatabaseError) {
                        acknowledgmentAvailable = false
                    }
                }
                reference.addValueEventListener(listener)
                onDispose {
                    reference.removeEventListener(listener)
                }
            }
        }
        LaunchedEffect(uid, eventId, state) {
            if (
                state == SenderSafetyState.Active &&
                activeEvent != null
            ) {
                if (hasLocationPermission()) {
                    requestEmergencyTracking(activeEvent!!)
                } else {
                    trackingRequested = false
                    statusMessage =
                        "Grant location permission to enable emergency tracking."
                }
            }
        }
        LaunchedEffect(state) {
            if (state == SenderSafetyState.Countdown) {
                countdown = 3
                while (countdown > 0) {
                    delay(1000)
                    countdown--
                }
                if (state == SenderSafetyState.Countdown) {
                    if (
                        !connected ||
                        auth.currentUser?.uid != uid ||
                        uid == null
                    ) {
                        errorMessage =
                            "Internet connection and login are required to activate SOS."
                        state = SenderSafetyState.Failed
                        return@LaunchedEffect
                    }
                    if (activeEvent != null) {
                        state = SenderSafetyState.Active
                        return@LaunchedEffect
                    }
                    pendingCreation = true
                    state = SenderSafetyState.Creating
                    repository.createSosevents(
                        onSuccess = { event ->
                            pendingCreation = false
                            if (auth.currentUser?.uid == uid) {
                                activeEvent = event
                                state = SenderSafetyState.Active
                            }
                        },
                        onFailure = { error ->
                            pendingCreation = false
                            errorMessage = error.localizedMessage
                                ?: "SOS activation failed."
                            state = if (activeEvent != null) {
                                SenderSafetyState.Active
                            } else {
                                SenderSafetyState.Failed
                            }
                        }
                    )
                }
            }
        }
        fun leaveSafetyScreen() {
            when (state) {
                SenderSafetyState.Countdown -> {
                    state = SenderSafetyState.Ready
                }
                SenderSafetyState.Creating -> {
                    statusMessage =
                        "Please wait while SOS activation is being confirmed."
                }
                else -> {
                    if (!navController.popBackStack()) {
                        navController.navigate("home") {
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
        BackHandler {
            leaveSafetyScreen()
        }
        confirmationAction?.let { action ->
            AlertDialog(
                onDismissRequest = {
                    if (!closingEvent) {
                        confirmationAction = null
                    }
                },
                title = {
                    Text(
                        if (action == "cancel") {
                            "Cancel emergency?"
                        } else {
                            "Resolve emergency?"
                        }
                    )
                },
                text = {
                    Text(
                        if (action == "cancel") {
                            "Cancel this SOS if it was activated accidentally. Emergency tracking and further escalation will be stopped."
                        } else {
                            "Confirm that you are safe. Emergency tracking and further escalation will be stopped."
                        }
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = !closingEvent && connected,
                        onClick = {
                            val event = activeEvent ?: return@TextButton
                            if (auth.currentUser?.uid != event.userUid) {
                                return@TextButton
                            }
                            closingEvent = true
                            confirmationAction = null
                            val onSuccess: () -> Unit = {
                                closingEvent = false
                                statusMessage = if (action == "cancel") {
                                    "SOS cancelled."
                                } else {
                                    "SOS resolved."
                                }
                                trackingRequested = false
                                if (activeEvent?.id == event.id) {
                                    activeEvent = null
                                    state = SenderSafetyState.Loading
                                }
                                reloadKey++
                            }
                            val onFailure: (Exception) -> Unit = { error ->
                                closingEvent = false
                                errorMessage = error.localizedMessage
                                    ?: "Unable to end SOS."
                            }
                            if (action == "cancel") {
                                repository.cancelSosEvent(
                                    eventId = event.id,
                                    onSuccess = onSuccess,
                                    onFailure = onFailure
                                )
                            } else {
                                repository.resolveSosEvent(
                                    eventId = event.id,
                                    onSuccess = onSuccess,
                                    onFailure = onFailure
                                )
                            }
                        }
                    ) {
                        Text(
                            if (action == "cancel") {
                                "Cancel SOS"
                            } else {
                                "Resolve SOS"
                            },
                            color = SafetyRed
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            confirmationAction = null
                        }
                    ) {
                        Text("Keep SOS active")
                    }
                }
            )
        }
        Scaffold(
            containerColor = SafetyBackground,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            leaveSafetyScreen()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = SafetyInk
                        )
                    }
                    Column {
                        Text(
                            text = "Emergency SOS",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = SafetyInk
                        )
                        Text(
                            text = "Your safety comes first",
                            fontSize = 13.sp,
                            color = SafetyMuted
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!connected) {
                    SenderStatusCard(
                        title = "Connection unavailable",
                        description =
                            "Emergency status may be outdated. Internet access is required for new alerts and status changes.",
                        accent = SafetyRed
                    )
                }
                if (errorMessage.isNotBlank()) {
                    SenderStatusCard(
                        title = "Attention required",
                        description = errorMessage,
                        accent = SafetyRed
                    )
                    TextButton(
                        onClick = {
                            errorMessage = ""
                        }
                    ) {
                        Text("Dismiss")
                    }
                }
                when (state) {
                    SenderSafetyState.Loading -> {
                        Spacer(Modifier.height(60.dp))
                        CircularProgressIndicator(
                            color = SafetyPurple
                        )
                        Text(
                            "Checking emergency status...",
                            color = SafetyMuted
                        )
                        OutlinedButton(
                            onClick = {
                                reloadKey++
                            }
                        ) {
                            Text("Refresh status")
                        }
                    }
                    SenderSafetyState.Ready -> {
                        SenderReadyContent(
                            enabled = connected &&
                                    uid != null &&
                                    !closingEvent &&
                                    !pendingCreation,
                            disabledReason = when {
                                !connected -> "You're offline. SOS needs an internet connection."
                                uid == null -> "You're signed out. Log in to use SOS."
                                closingEvent -> "Closing the previous emergency…"
                                pendingCreation -> "Starting your emergency…"
                                else -> null
                            },
                            onActivate = {
                                errorMessage = ""
                                statusMessage = ""
                                state = SenderSafetyState.Countdown
                            },
                            onManageContacts = {
                                navController.navigate("emergencyContacts")
                            }
                        )
                        if (statusMessage.isNotBlank()) {
                            SenderStatusCard(
                                title = "Emergency status",
                                description = statusMessage,
                                accent = SafetyGreen
                            )
                        }
                    }
                    SenderSafetyState.Countdown -> {
                        Spacer(Modifier.height(40.dp))
                        Box(
                            modifier = Modifier
                                .size(200.dp)
                                .background(
                                    SafetyRedSoft,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = countdown.toString(),
                                fontSize = 82.sp,
                                fontWeight = FontWeight.Bold,
                                color = SafetyRed
                            )
                        }
                        Text(
                            text = "Activating SOS",
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                            color = SafetyInk
                        )
                        Text(
                            text = "Your selected emergency contacts will be alerted.",
                            color = SafetyMuted,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                state = SenderSafetyState.Ready
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SafetyRed
                            )
                        ) {
                            Text("Cancel countdown")
                        }
                    }
                    SenderSafetyState.Creating -> {
                        Spacer(Modifier.height(60.dp))
                        CircularProgressIndicator(
                            color = SafetyRed
                        )
                        Text(
                            "Activating emergency SOS...",
                            fontWeight = FontWeight.Bold,
                            color = SafetyInk
                        )
                        Text(
                            "Waiting for Firebase to confirm your emergency.",
                            textAlign = TextAlign.Center,
                            color = SafetyMuted
                        )
                    }
                    SenderSafetyState.Active -> {
                        val event = activeEvent
                        if (event != null) {
                            SenderActiveContent(
                                event = event,
                                connected = connected,
                                acknowledged = acknowledgedBy != null,
                                acknowledgmentAvailable = acknowledgmentAvailable,
                                acknowledgmentMethod = acknowledgmentMethod,
                                trackingRequested = trackingRequested,
                                trackingMessage = statusMessage,
                                closingEvent = closingEvent,
                                onResumeTracking = {
                                    if (hasLocationPermission()) {
                                        requestEmergencyTracking(event)
                                    } else {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                },
                                onCancel = {
                                    confirmationAction = "cancel"
                                },
                                onResolve = {
                                    confirmationAction = "resolve"
                                },
                                onReturnHome = {
                                    leaveSafetyScreen()
                                }
                            )
                            SosEscalationStatusCard(
                                senderUid = event.userUid,
                                eventId = event.id,
                                connected = connected,
                                acknowledged = acknowledgedBy != null,
                                acknowledgmentAvailable = acknowledgmentAvailable
                            )
                            if (com.example.glimpse.BuildConfig.DEBUG) {
                                SosOutgoingCallCard(
                                    senderUid = event.userUid,
                                    eventId = event.id,
                                    connected = connected,
                                    acknowledged = acknowledgedBy != null
                                )
                            }
                            if (activeEventCount > 1) {
                                SenderStatusCard(
                                    title = "Multiple active emergencies",
                                    description =
                                        "More than one SOS is active. Ending this emergency will display the next active event.",
                                    accent = SafetyRed
                                )
                            }
                        }
                    }
                    SenderSafetyState.Failed -> {
                        Spacer(Modifier.height(30.dp))
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = SafetyRed,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            "Unable to confirm SOS status",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = SafetyInk
                        )
                        Button(
                            enabled = connected && !pendingCreation,
                            onClick = {
                                errorMessage = ""
                                state = SenderSafetyState.Loading
                                reloadKey++
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SafetyPurple
                            )
                        ) {
                            Text("Refresh emergency status")
                        }
                        OutlinedButton(
                            onClick = {
                                navController.navigate("emergencyContacts")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Manage emergency contacts")
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
@Composable
private fun SenderReadyContent(
    enabled: Boolean,
    disabledReason: String?,
    onActivate: () -> Unit,
    onManageContacts: () -> Unit
) {
    var holding by remember {
        mutableStateOf(false)
    }
    val latestActivate by rememberUpdatedState(onActivate)
    val haptics = com.example.glimpse.ui.theme.rememberGlimpseHaptics()
    val progress by animateFloatAsState(
        targetValue = if (holding) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (holding) 1500 else 200
        ),
        label = "sosHoldProgress"
    )
    Spacer(Modifier.height(12.dp))
    Box(
        modifier = Modifier.size(228.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxSize(),
            color = SafetyRed,
            trackColor = SafetyRedSoft,
            strokeWidth = 8.dp
        )
        Box(
            modifier = Modifier
                .size(198.dp)
                .background(
                    if (enabled) SafetyRed else SafetyMuted,
                    CircleShape
                )
                .pointerInput(enabled) {
                    if (enabled) {
                        detectTapGestures(
                            onPress = {
                                holding = true
                                haptics.tick()
                                try {
                                    val released = withTimeoutOrNull(1500L) {
                                        tryAwaitRelease()
                                    }
                                    if (released == null) {
                                        haptics.press()
                                        latestActivate()
                                    }
                                } finally {
                                    holding = false
                                }
                            }
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "SOS",
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White
                )
                Text(
                    text = "Hold to activate",
                    fontSize = 13.sp,
                    color = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White
                )
            }
        }
    }
    disabledReason?.let {
        com.example.glimpse.ui.designsystem.InlineBanner(
            text = it,
            tone = com.example.glimpse.ui.designsystem.GlimpseTone.Warning,
            modifier = Modifier.fillMaxWidth()
        )
    }
    Text(
        text = "Emergency assistance",
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold,
        color = SafetyInk
    )
    Text(
        text =
            "Press and hold the SOS button for 1.5 seconds to alert your trusted emergency contacts.",
        color = SafetyMuted,
        textAlign = TextAlign.Center
    )
    SenderStatusCard(
        title = "Emergency alerts",
        description =
            "Your selected contacts receive emergency alerts. Unanswered emergencies can escalate to automated calls when configured.",
        accent = SafetyRed
    )
    SenderStatusCard(
        title = "Emergency location",
        description =
            "Your location is shared during an active emergency when GPS, permissions and internet access are available.",
        accent = SafetyPurple
    )
    OutlinedButton(
        onClick = onManageContacts,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            "Manage emergency contacts",
            color = SafetyPurple
        )
    }
    Text(
        text = "GLIMPSE is not a replacement for emergency services.",
        fontSize = 12.sp,
        color = SafetyMuted,
        textAlign = TextAlign.Center
    )
}
@Composable
private fun SenderActiveContent(
    event: SOSEvent,
    connected: Boolean,
    acknowledged: Boolean,
    acknowledgmentAvailable: Boolean,
    acknowledgmentMethod: String,
    trackingRequested: Boolean,
    trackingMessage: String,
    closingEvent: Boolean,
    onResumeTracking: () -> Unit,
    onCancel: () -> Unit,
    onResolve: () -> Unit,
    onReturnHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(100.dp)
            .background(
                if (acknowledged) {
                    if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surfaceSunken else Color(0xFFE8F5E9)
                } else {
                    SafetyRedSoft
                },
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (acknowledged) {
                Icons.Default.CheckCircle
            } else {
                Icons.Default.NotificationsActive
            },
            contentDescription = null,
            tint = if (acknowledged) {
                SafetyGreen
            } else {
                SafetyRed
            },
            modifier = Modifier.size(52.dp)
        )
    }
    Text(
        text = "SOS Active",
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        color = SafetyRed
    )
    Text(
        text = "Your emergency remains active until you cancel or resolve it.",
        color = SafetyMuted,
        textAlign = TextAlign.Center
    )
    SenderStatusCard(
        title = "Emergency created",
        description =
            "${event.recipientUids.count { it.value }} selected emergency contact(s). Notification and call delivery are not yet confirmed.",
        accent = SafetyPurple
    )
    SenderStatusCard(
        title = when {
            !connected || !acknowledgmentAvailable ->
                "Response status unavailable"
            acknowledged ->
                "Emergency acknowledged"
            else ->
                "Waiting for acknowledgment"
        },
        description = when {
            !connected ->
                "Reconnect to confirm the latest emergency response."
            !acknowledgmentAvailable ->
                "Unable to confirm acknowledgment status."
            acknowledged && acknowledgmentMethod == "voice_call" ->
                "An emergency contact acknowledged your SOS through an automated call."
            acknowledged ->
                "An emergency contact acknowledged your SOS through GLIMPSE."
            else ->
                "No acknowledgment has been recorded yet."
        },
        accent = if (
            connected &&
            acknowledgmentAvailable &&
            acknowledged
        ) {
            SafetyGreen
        } else {
            SafetyPurple
        }
    )
    SenderStatusCard(
        title = if (trackingRequested) {
            "Emergency tracking requested"
        } else {
            "Emergency tracking"
        },
        description = trackingMessage.ifBlank {
            "Location tracking status is not confirmed."
        },
        accent = SafetyPurple
    )
    SenderStatusCard(
        title = "Last known location at activation",
        description = if (
            event.latitude != null &&
            event.longitude != null
        ) {
            val timestamp = event.locationTimestamp ?: 0L
            if (timestamp > 0L) {
                val recordedTime = DateFormat
                    .getDateTimeInstance()
                    .format(Date(timestamp))
                "Last recorded location: $recordedTime. Live emergency tracking may provide newer updates."
            } else {
                "A saved location is available, but its recording time is unknown."
            }
        } else {
            "No saved location was available when this emergency started."
        },
        accent = SafetyPurple
    )
    OutlinedButton(
        onClick = onResumeTracking,
        enabled = !closingEvent,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = null
        )
        Spacer(Modifier.width(8.dp))
        Text("Resume emergency tracking")
    }
    if (closingEvent) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = SafetyPurple
        )
        Text(
            "Waiting for emergency closure confirmation...",
            color = SafetyMuted
        )
    }
    Button(
        onClick = onResolve,
        enabled = connected && !closingEvent,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SafetyGreen
        )
    ) {
        Text(
            "I am safe — Resolve SOS",
            fontWeight = FontWeight.SemiBold
        )
    }
    OutlinedButton(
        onClick = onCancel,
        enabled = connected && !closingEvent,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            "Cancel SOS",
            color = SafetyRed,
            fontWeight = FontWeight.SemiBold
        )
    }
    TextButton(
        onClick = onReturnHome,
        enabled = !closingEvent
    ) {
        Text(
            "Return without ending SOS",
            color = SafetyPurple
        )
    }
    Text(
        text =
            "Acknowledgment does not mean help has arrived. Contact emergency services directly when necessary.",
        color = SafetyMuted,
        fontSize = 12.sp,
        textAlign = TextAlign.Center
    )
}
@Composable
private fun SenderStatusCard(
    title: String,
    description: String,
    accent: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White,
                RoundedCornerShape(16.dp)
            )
            .border(
                1.dp,
                SafetyBorder,
                RoundedCornerShape(16.dp)
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(
                        accent,
                        CircleShape
                    )
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                color = SafetyInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = description,
            color = SafetyMuted,
            fontSize = 14.sp,
            lineHeight = 21.sp
        )
    }
}
