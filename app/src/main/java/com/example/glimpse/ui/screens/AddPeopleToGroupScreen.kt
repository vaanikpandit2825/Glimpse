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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.designsystem.*

/** Pick people you are already connected to and add them to the group. People already in it are marked. */
@Composable
fun AddPeopleToGroupScreen(
    groupId: String,
    onBack: () -> Unit,
    onPeopleAdded: () -> Unit,
    connectionViewModel: ConnectionRequestViewModel = viewModel(),
    groupsViewModel: GroupsViewModel = viewModel()
) {
    var connections by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var existing by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var addError by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        loadError = null
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let { me ->
            groupsViewModel.getGroup(
                uid = me,
                onSuccess = { groups ->
                    existing = groups.firstOrNull { it.id == groupId }?.members?.filterValues { it }?.keys ?: emptySet()
                },
                onFailure = { /* still lets you pick; the server rejects duplicates */ }
            )
        }
        connectionViewModel.getConnections(
            onResult = { connections = it.sortedBy { c -> c.name.lowercase() } },
            onFailure = { loadError = Diag.friendly(it) }
        )
    }

    fun toggle(uid: String) { selected = if (uid in selected) selected - uid else selected + uid }

    fun addSelected() {
        if (selected.isEmpty() || adding) return
        adding = true
        addError = null
        val targets = selected.toList()
        var done = 0
        var failed = false
        targets.forEach { uid ->
            groupsViewModel.addMemberToGroup(
                uid = uid,
                groupId = groupId,
                onSuccess = {
                    if (failed) return@addMemberToGroup
                    done++
                    if (done == targets.size) { adding = false; onPeopleAdded() }
                },
                onFailure = {
                    if (failed) return@addMemberToGroup
                    failed = true
                    adding = false
                    addError = Diag.friendly(it)
                }
            )
        }
    }

    GlimpseScaffold(
        title = "Add people",
        onBack = onBack,
        bottomBar = {
            GlimpseButton(
                text = if (selected.isEmpty()) "Select people to add" else "Add ${selected.size} ${if (selected.size == 1) "person" else "people"}",
                loading = adding,
                enabled = selected.isNotEmpty() && !adding,
                onClick = { addSelected() },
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
                title = "No connections yet",
                message = "Connect with people on GLIMPSE before adding them to a group.",
                modifier = Modifier.padding(padding)
            )
            else -> Column(Modifier.padding(padding).fillMaxSize()) {
                GlimpseField(
                    value = query,
                    onValueChange = { query = it },
                    label = "Search people",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                if (addError != null) {
                    InlineBanner(text = addError ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(list.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }, key = { it.senderUid }) { person ->
                        val inGroup = person.senderUid in existing
                        val picked = person.senderUid in selected
                        GlimpseCard(onClick = if (inGroup) null else ({ toggle(person.senderUid) })) {
                            GlimpseListRow(
                                title = person.name.ifEmpty { "GLIMPSE member" },
                                leading = { GlimpseAvatar(name = person.name.ifEmpty { "?" }, photoUrl = person.profilePhotoUrl.ifBlank { null }) },
                                trailing = {
                                    if (inGroup) GlimpseChip("In group", tone = GlimpseTone.Neutral)
                                    else GlimpseSwitch(checked = picked, onCheckedChange = { toggle(person.senderUid) })
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
