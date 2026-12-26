package com.example.glimpse.ui.screens

import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.EmergencyContactEntry
import com.example.glimpse.firebase.EmergencyContactRepository
import com.example.glimpse.model.EmergencyContact
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme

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

    GlimpseScaffold(title = "Emergency contacts", onBack = onBack) { padding ->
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
                        EmptyState(
                            icon = Icons.Rounded.Shield,
                            title = "No emergency contacts yet",
                            message = "Choose people you trust to respond when you need help.",
                            actionLabel = "Add emergency contact",
                            onAction = onAddContact
                        )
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
