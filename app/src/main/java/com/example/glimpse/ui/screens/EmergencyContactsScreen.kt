package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.EmergencyContactEntry
import com.example.glimpse.firebase.EmergencyContactRepository
import com.example.glimpse.model.EmergencyContact
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme

private val Purple: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val PurpleSoft: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)
private val Ink: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val Muted: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val Background: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val CardBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairlineStrong else Color(0xFFE2EAF1)
private val CardSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White
private val OnPurple: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White

@Composable
fun EmergencyContactsScreen(
    navController: NavController,
    onBack: () -> Unit,
    onAddContact: () -> Unit
) {
    val repository = remember { EmergencyContactRepository() }
    val context = LocalContext.current
    val route = navController.currentBackStackEntryAsState().value?.destination?.route

    var mine by remember { mutableStateOf<List<EmergencyContactEntry>?>(null) }
    var incoming by remember { mutableStateOf<List<EmergencyContactEntry>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var busyUid by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<EmergencyContactEntry?>(null) }

    LaunchedEffect(route, attempt) {
        if (route == "emergencyContacts") {
            loadError = null
            repository.load(
                onSuccess = { m, i -> mine = m; incoming = i },
                onFailure = { loadError = Diag.friendly(it) }
            )
        }
    }

    fun answer(entry: EmergencyContactEntry, accept: Boolean) {
        if (busyUid != null) return
        busyUid = entry.otherUid
        actionError = null
        repository.respond(
            requesterUid = entry.otherUid,
            accept = accept,
            onSuccess = {
                busyUid = null
                incoming = incoming.filterNot { it.otherUid == entry.otherUid }
                Toast.makeText(context, if (accept) "You are now their emergency contact" else "Declined", Toast.LENGTH_SHORT).show()
            },
            onFailure = { busyUid = null; actionError = Diag.friendly(it) }
        )
    }

    Scaffold(
            modifier = Modifier.background(coastalCanvasBrush()),
            containerColor = Color.Transparent,
        topBar={
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Transparent)
                    .statusBarsPadding()
                    .padding(
                        horizontal = 12.dp,
                        vertical = 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ){
                IconButton(onClick = onBack){
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint=Ink
                    )
                }
                Column{
                    Text(
                        text="Emergency Contacts",
                        color=Ink,
                        fontSize = 26.sp,
                        fontWeight= FontWeight.Bold
                    )
                    Text (
                        text = "Your trusted emergency circle",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    ) { padding ->
        val list = mine
        when {
            loadError != null && list == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { mine = null; attempt++ },
                modifier = Modifier.padding(padding)
            )
            list == null -> SkeletonList(modifier = Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PurpleSoft).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Purple, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Only people who accept your invitation become emergency contacts. SOS is designed to alert them and share your live location. It does not contact emergency services.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = Ink
                        )
                    }
                }
                if (actionError != null) {
                    item { InlineBanner(text = actionError ?: "", tone = GlimpseTone.Safety) }
                }
                if (loadError != null) {
                    item {
                        EmergencyListCard {
                            Text("Could not refresh emergency contacts.", color = Ink, fontSize = 14.sp)
                            Text(loadError.orEmpty(), color = Muted, fontSize = 12.sp)
                            TextButton(onClick = { attempt++ }, enabled = busyUid == null) {
                                Text("Retry", color = Purple)
                            }
                        }
                    }
                }
                if (incoming.isNotEmpty()) {
                    item { SectionHeader("Waiting for your answer", Modifier.padding(horizontal = 0.dp)) }
                    items(incoming, key = { "in-" + it.otherUid }) { entry ->
                        EmergencyListCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GlimpseAvatar(name = entry.name.ifEmpty { "?" }, photoUrl = entry.photoUrl.ifBlank { null })
                                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                                    Text(entry.name.ifEmpty { "GLIMPSE member" }, style = MaterialTheme.typography.titleMedium, color = Ink)
                                    Text("wants you as an emergency contact", style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = busyUid == null,
                                    onClick = { answer(entry, true) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(28.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Purple,
                                        contentColor = OnPurple
                                    )
                                ) {
                                    if (busyUid == entry.otherUid) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Accept")
                                    }
                                }
                                OutlinedButton(
                                    enabled = busyUid == null,
                                    onClick = { answer(entry, false) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(28.dp),
                                    border = BorderStroke(1.dp, CardBorder)
                                ) {
                                    Text("Decline", color = if (busyUid == null) Purple else Muted)
                                }
                            }
                        }
                    }
                }
                if (list.isNotEmpty()) {
                    item { SectionHeader("Your emergency contacts") }
                }
                if (list.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = 22.dp,
                                        vertical = 36.dp
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {

                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .clip(CircleShape)
                                        .background(PurpleSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PeopleOutline,
                                        contentDescription = null,
                                        tint = Purple,
                                        modifier = Modifier.size(46.dp)
                                    )
                                }

                                Spacer(Modifier.height(20.dp))

                                Text(
                                    text = "No emergency contacts yet",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(Modifier.height(10.dp))

                                Text(
                                    text = "Choose people you trust to respond when you need help.",
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    color = Muted,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(Modifier.height(28.dp))

                                Button(
                                    onClick = onAddContact,
                                    enabled = busyUid == null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(28.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Purple,
                                        contentColor = OnPurple
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null
                                    )

                                    Spacer(Modifier.width(8.dp))

                                    Text(
                                        text = "Add Emergency Contact",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(list, key = { "out-" + it.otherUid }) { entry ->
                        EmergencyListCard {
                            GlimpseListRow(
                                title = entry.name.ifEmpty { "GLIMPSE member" },
                                subtitle = when (entry.status) {
                                    EmergencyContact.STATUS_ACCEPTED -> "Eligible to receive your SOS alerts"
                                    EmergencyContact.STATUS_PENDING -> "Waiting for them to accept"
                                    else -> "Declined your invitation"
                                },
                                leading = { GlimpseAvatar(name = entry.name.ifEmpty { "?" }, photoUrl = entry.photoUrl.ifBlank { null }) },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        GlimpseChip(
                                            when (entry.status) {
                                                EmergencyContact.STATUS_ACCEPTED -> "Active"
                                                EmergencyContact.STATUS_PENDING -> "Pending"
                                                else -> "Declined"
                                            },
                                            tone = when (entry.status) {
                                                EmergencyContact.STATUS_ACCEPTED -> GlimpseTone.Success
                                                EmergencyContact.STATUS_PENDING -> GlimpseTone.Warning
                                                else -> GlimpseTone.Neutral
                                            }
                                        )
                                        if (entry.status != EmergencyContact.STATUS_DECLINED) {
                                            TextButton(
                                                onClick = { removing = entry },
                                                enabled = busyUid == null
                                            ) {
                                                Text(if (entry.isPending) "Withdraw" else "Remove", color = if (busyUid == null) Purple else Muted)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                    item {
                        Button(
                            onClick = onAddContact,
                            enabled = busyUid == null,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = OnPurple)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Emergency Contact", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item {
                    EmergencyListCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = Purple)
                            Spacer(Modifier.width(10.dp))
                            Text("How it works", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        val steps = listOf(
                            "1. Choose someone from your GLIMPSE connections.",
                            "2. Send an emergency contact invitation.",
                            "3. They must accept before becoming an active emergency contact.",
                            "4. Withdraw pending invitations or remove emergency contacts later."
                        )
                        steps.forEach { step ->
                            Text(step, fontSize = 13.sp, lineHeight = 20.sp, color = Muted)
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }

            }
        }
    }

    removing?.let { entry ->
        GlimpseConfirmDialog(
            title = if (entry.isPending) "Withdraw invitation?" else "Remove ${entry.name.ifEmpty { "this contact" }}?",
            message = if (entry.isPending) "They will no longer see your invitation."
            else "They will no longer be an emergency contact for your future SOS alerts. You can invite them again later.",
            confirmText = if (entry.isPending) "Withdraw" else "Remove",
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                if (busyUid != null) return@GlimpseConfirmDialog
                busyUid = entry.otherUid
                actionError = null
                repository.remove(
                    entry = entry,
                    onSuccess = {
                        busyUid = null
                        mine = mine?.filterNot { it.otherUid == entry.otherUid }
                    },
                    onFailure = {
                        busyUid = null
                        actionError = Diag.friendly(it)
                    }
                )
            }
        )
    }
}

@Composable
private fun EmergencyListCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(18.dp), content = content)
    }
}
