package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.EmergencyContactRepository
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.designsystem.*
import com.google.firebase.auth.FirebaseAuth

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

    GlimpseScaffold(
        title = "Add emergency contact",
        onBack = onBack,
        bottomBar = {
            GlimpseButton(
                text = if (selected.isEmpty()) "Select people to invite" else "Send invitations (${selected.size})",
                onClick = { send() },
                enabled = selected.isNotEmpty() && !sending,
                loading = sending,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    ) { padding ->
        val list = connections
        when {
            loadError != null && list == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { connections = null; attempt++ },
                modifier = Modifier.padding(padding)
            )
            list == null -> SkeletonList(modifier = Modifier.padding(padding))
            list.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Group,
                title = "Connect with someone first",
                message = "Emergency contacts must be people you are already connected to.",
                modifier = Modifier.padding(padding)
            )
            else -> Column(Modifier.padding(padding).fillMaxSize()) {
                GlimpseField(
                    value = query,
                    onValueChange = { query = it },
                    label = "Search your connections",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                if (sendError != null) {
                    InlineBanner(
                        text = sendError ?: "",
                        tone = GlimpseTone.Safety,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list.filter { it.name.contains(query.trim(), ignoreCase = true) }, key = { it.senderUid }) { person ->
                        val picked = person.senderUid in selected
                        val toggle = { if (picked) selected.remove(person.senderUid) else selected.add(person.senderUid); Unit }
                        GlimpseCard(onClick = { toggle() }) {
                            GlimpseListRow(
                                title = person.name.ifEmpty { "GLIMPSE member" },
                                leading = { GlimpseAvatar(name = person.name.ifEmpty { "?" }, photoUrl = person.profilePhotoUrl.ifBlank { null }) },
                                trailing = { GlimpseSwitch(checked = picked, onCheckedChange = { toggle() }) }
                            )
                        }
                    }
                }
            }
        }
    }
}
