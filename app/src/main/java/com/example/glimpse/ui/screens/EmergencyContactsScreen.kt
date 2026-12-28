package com.example.glimpse.ui.screens

import android.webkit.WebSettings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.google.firebase.datatransport.TransportBackend
import org.maplibre.compose.expressions.dsl.image

private val Purple = Color(0xFF4F46E5)
private val PurpleSoft = Color(0xFFEDEBFF)
private val Ink = Color(0xFF111827)
private val Muted = Color(0xFF6B7280)
private val Background = Color(0xFFF8F9FC)
private val CardBorder = Color(0xFFE7E9F0)

/**
 * The people who are told when you trigger SOS. Invitations need the other person's acceptance,
 * and either side can end it at any time.
 */
@Composable
fun EmergencyContactsScreen(
    navController: NavController,
    onBack: () -> Unit,
    onAddContact: () -> Unit
) {
    val repository = remember { EmergencyContactRepository() }
    val context = LocalContext.current
    val c = GlimpseTheme.colors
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
        containerColor=Background,
        topBar={
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Background)
                    .padding(
                        horizontal = 12.dp,
                        vertical = 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ){
                IconButton(onClick = onBack){
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint=Ink
                    )
                }
                Column{
                    Text(
                        text="Emergency Contacts",
                        color=Ink,
                        fontSize = 20.sp,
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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PurpleSoft).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = Purple, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Only people who accept your invitation can become emergency contacts.", fontSize = 13.sp, lineHeight = 19.sp, color = Ink)
                    }
                }
                if (actionError != null) {
                    item { InlineBanner(text = actionError ?: "", tone = GlimpseTone.Safety) }
                }
                item {
                    InlineBanner(
                        text = "Only people who accept your invitation become emergency contacts. SOS tells them and shares your live location. It does not contact emergency services.",
                        tone = GlimpseTone.Accent,
                        icon = Icons.Rounded.Shield
                    )
                }
                if (incoming.isNotEmpty()) {
                    item { SectionHeader("Waiting for your answer", Modifier.padding(horizontal = 0.dp)) }
                    items(incoming, key = { "in-" + it.otherUid }) { entry ->
                        GlimpseCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GlimpseAvatar(name = entry.name.ifEmpty { "?" }, photoUrl = entry.photoUrl.ifBlank { null })
                                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                                    Text(entry.name.ifEmpty { "GLIMPSE member" }, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                    Text("wants you as an emergency contact", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlimpseButton(
                                    text = "Accept",
                                    loading = busyUid == entry.otherUid,
                                    enabled = busyUid == null,
                                    onClick = { answer(entry, true) },
                                    modifier = Modifier.weight(1f)
                                )
                                GlimpseButton(
                                    text = "Decline",
                                    style = GlimpseButtonStyle.Secondary,
                                    enabled = busyUid == null,
                                    onClick = { answer(entry, false) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                item { SectionHeader("Your emergency contacts") }
                if (list.isEmpty()) {
                    item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = c.surface,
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
                        color = c.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "Choose people you trust to respond when you need help.",
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(28.dp))

                    Button(
                        onClick = onAddContact,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Purple,
                            contentColor = Color.White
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
                        GlimpseCard {
                            GlimpseListRow(
                                title = entry.name.ifEmpty { "GLIMPSE member" },
                                subtitle = when (entry.status) {
                                    EmergencyContact.STATUS_ACCEPTED -> "Will be told if you trigger SOS"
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
                                            GlimpseButton(text = "Remove", style = GlimpseButtonStyle.Text, onClick = { removing = entry })
                                        }
                                    }
                                }
                            )
                        }
                    }
                    item {
                        GlimpseButton(
                            text = "Add emergency contact",
                            leadingIcon = Icons.Rounded.Add,
                            style = GlimpseButtonStyle.Tonal,
                            onClick = onAddContact,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    removing?.let { entry ->
        GlimpseConfirmDialog(
            title = if (entry.isPending) "Withdraw invitation?" else "Remove ${entry.name.ifEmpty { "this contact" }}?",
            message = if (entry.isPending) "They will no longer see your invitation."
            else "They will stop being told when you trigger SOS. You can invite them again later.",
            confirmText = if (entry.isPending) "Withdraw" else "Remove",
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                repository.remove(
                    entry = entry,
                    onSuccess = { mine = mine?.filterNot { it.otherUid == entry.otherUid } },
                    onFailure = { actionError = Diag.friendly(it) }
                )
            }
        )
    }
}
