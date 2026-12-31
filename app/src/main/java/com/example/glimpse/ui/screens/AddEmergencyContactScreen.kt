package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.EmergencyContactRepository
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private val EmergencyPurple: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val EmergencyPurpleSoft: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)
private val EmergencyInk: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val EmergencyMuted: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val EmergencyBackground: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val EmergencyBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairlineStrong else Color(0xFFE2EAF1)
private val EmergencyCardSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White
private val EmergencyOnPurple: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White

@Composable
fun AddEmergencyContactScreen(onBack: () -> Unit) {
    val repository = remember { FirebaseRepository() }
    val contacts = remember { EmergencyContactRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    val sent = remember { mutableStateListOf<String>() }
    var connections by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    var screenActive by remember { mutableStateOf(true) }

    fun leave() {
        screenActive = false
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose { screenActive = false }
    }

    BackHandler(enabled = sending) { leave() }

    LaunchedEffect(uid, attempt) {
        if (uid == null) {
            loadError = "Please sign in to view your connections."
            return@LaunchedEffect
        }
        loadError = null
        repository.getConnections(
            uid = uid,
            onResult = { connections = it.sortedBy { c -> c.name.lowercase() } },
            onFailure = { loadError = Diag.friendly(it) }
        )
    }

    fun send() {
        if (selected.isEmpty() || sending || uid == null) return
        sending = true
        sendError = null
        val queue = selected.toList()
        var remaining = queue.size
        val failures = mutableListOf<String>()

        fun finishOne() {
            remaining--
            if (remaining == 0) {
                sending = false
                if (failures.isEmpty()) {
                    if (screenActive) leave()
                } else {
                    val successes = queue.size - failures.size
                    sendError = if (successes > 0) {
                        "$successes invitation(s) sent. ${failures.size} could not be sent. Retry the remaining selections."
                    } else {
                        failures.first()
                    }
                }
            }
        }

        queue.forEach { target ->
            contacts.invite(
                contactUid = target,
                onSuccess = {
                    selected.remove(target)
                    if (!sent.contains(target)) sent.add(target)
                    finishOne()
                },
                onFailure = { error ->
                    failures.add(
                        error.message?.takeIf {
                            it.length < 80 && !it.contains("Permission", true)
                        } ?: Diag.friendly(error)
                    )
                    finishOne()
                }
            )
        }
    }

    val list = connections
    val filteredConnections = list.orEmpty().filter { it.name.contains(query.trim(), ignoreCase = true) }
    Scaffold(
            modifier = Modifier.background(coastalCanvasBrush()),
            containerColor = Color.Transparent,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Transparent)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { leave() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = EmergencyInk
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Emergency Contact",
                        color = EmergencyInk,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Choose from your GLIMPSE connections",
                        color = EmergencyMuted,
                        fontSize = 12.sp
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color=EmergencyBackground,
                shadowElevation = 6.dp
            ){
                Button(
                    onClick={
                        send()
                    },
                    enabled = selected.isNotEmpty() && !sending,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(
                            vertical=12.dp,
                            horizontal = 20.dp
                        )
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmergencyPurple,
                        contentColor = EmergencyOnPurple,
                        disabledContainerColor = EmergencyPurpleSoft,
                        disabledContentColor = EmergencyMuted
                    )
                ){
                    Text(
                        text = if (sending) { "Sending…" } else if(selected.isEmpty()){
                            "Select contacts to send invite"
                        }
                        else{
                            "Send invitations (${selected.size})"
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(EmergencyPurpleSoft)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = EmergencyPurple,
                    modifier = Modifier.size(24.dp)
                )

                Spacer(Modifier.width(12.dp))

                Text(
                    text = "Emergency contacts must accept your invitation before they can receive SOS alerts.",
                    color = EmergencyInk,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                enabled = !sending,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("Search connections")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmergencyPurple,
                    unfocusedBorderColor = EmergencyBorder,
                    focusedContainerColor = EmergencyCardSurface,
                    unfocusedContainerColor = EmergencyCardSurface,
                    focusedTextColor = EmergencyInk,
                    unfocusedTextColor = EmergencyInk,
                    cursorColor = EmergencyPurple
                )
            )

            Text(
                text = "YOUR CONNECTIONS",
                color = EmergencyMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (sendError != null) InlineBanner(text = sendError ?: "", tone = GlimpseTone.Safety)
            when {
                loadError != null && list == null -> ErrorState(message = loadError ?: "", onRetry = { connections = null; attempt++ })
                list == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = EmergencyPurple
                        )
                    }
                }

                filteredConnections.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PeopleOutline,
                            contentDescription = null,
                            tint = EmergencyPurple,
                            modifier = Modifier.size(48.dp)
                        )

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = if (query.isBlank()) {
                                "No connections yet"
                            } else {
                                "No matching connections"
                            },
                            color = EmergencyInk,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = if (query.isBlank()) {
                                "Connect with someone in GLIMPSE before adding them as an emergency contact."
                            } else {
                                "Try searching with a different name."
                            },
                            color = EmergencyMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filteredConnections,
                            key = { it.senderUid }
                        ) { connection ->

                            EmergencyConnectionCard(
                                connection = connection,
                                isSelected = selected.contains(connection.senderUid),
                                enabled = !sending && connection.senderUid !in sent,
                                invitationSent = connection.senderUid in sent,
                                onSelectionChange = { checked ->
                                    if (checked) {
                                        if (!selected.contains(connection.senderUid)) {
                                            selected.add(connection.senderUid)
                                        }
                                    } else {
                                        selected.remove(connection.senderUid)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmergencyConnectionCard(
    connection: ConnectionRequest,
    isSelected: Boolean,
    enabled: Boolean,
    invitationSent: Boolean,
    onSelectionChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = EmergencyCardSurface,
        border = BorderStroke(1.dp, EmergencyBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(EmergencyPurpleSoft),
                contentAlignment = Alignment.Center
            ) {
                if (connection.profilePhotoUrl.isNotBlank()) {
                    AsyncImage(
                        model = connection.profilePhotoUrl,
                        contentDescription = connection.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = connection.name
                            .firstOrNull()
                            ?.uppercase()
                            ?: "?",
                        color = EmergencyPurple,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = connection.name.ifBlank { "GLIMPSE User" },
                    color = EmergencyInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (invitationSent) "Invitation sent" else "Connected",
                    color = EmergencyMuted,
                    fontSize = 12.sp
                )
            }
            Checkbox(
                checked = isSelected || invitationSent,
                onCheckedChange = onSelectionChange,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = EmergencyPurple,
                    uncheckedColor = EmergencyMuted,
                    checkmarkColor = EmergencyOnPurple
                ),
                modifier = Modifier.size(48.dp)
            )
        }
    }
}
