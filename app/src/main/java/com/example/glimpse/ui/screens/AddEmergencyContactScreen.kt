package com.example.glimpse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.selects.select

private val EmergencyPurple = Color(0xFF4F46E5)
private val EmergencyPurpleSoft = Color(0xFFEDEBFF)
private val EmergencyInk = Color(0xFF111827)
private val EmergencyMuted = Color(0xFF6B7280)
private val EmergencyBackground = Color(0xFFF8F9FC)
private val EmergencyBorder = Color(0xFFE7E9F0)

/** Pick connections to invite as emergency contacts. Each one must accept before SOS can reach them. */
@Composable
fun AddEmergencyContactScreen(onBack: () -> Unit) {
    val repository = remember { FirebaseRepository() }
    val contacts = remember { EmergencyContactRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var connections by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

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
        if (selected.isEmpty() || sending) return
        sending = true
        sendError = null
        val queue = selected.toList()
        var left = queue.size
        val failures = mutableListOf<String>()
        queue.forEach { target ->
            contacts.invite(
                contactUid = target,
                onSuccess = {
                    left--
                    if (left == 0) { sending = false; if (failures.isEmpty()) onBack() else sendError = failures.first() }
                },
                onFailure = { error ->
                    left--
                    failures.add(error.message?.takeIf { it.length < 80 && !it.contains("Permission", true) } ?: Diag.friendly(error))
                    if (left == 0) { sending = false; sendError = failures.first() }
                }
            )
        }
    }

    val list = connections
    val filteredConnections = list.orEmpty().filter { it.name.contains(query.trim(), ignoreCase = true) }
    Scaffold(
        containerColor = EmergencyBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EmergencyBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = EmergencyInk
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add Emergency Contact",
                        color = EmergencyInk,
                        fontSize = 20.sp,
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
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmergencyPurple,
                        contentColor = Color.White,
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
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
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
    onSelectionChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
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
                    text = "Connected",
                    color = EmergencyMuted,
                    fontSize = 12.sp
                )
            }
            Checkbox(
                checked = isSelected,
                onCheckedChange = onSelectionChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = EmergencyPurple,
                    uncheckedColor = EmergencyMuted,
                    checkmarkColor = Color.White
                ),
                modifier = Modifier.size(48.dp)
            )
        }
    }
}
