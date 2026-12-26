package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.GroupMember

private enum class GroupAction { Leave, Delete }

/** One group: its people, quick actions, and leave or delete. Only the creator can remove people or delete. */
@Composable
fun GroupDetailScreen(
    groupId: String,
    onBack: () -> Unit,
    onAddPeople: () -> Unit,
    onViewMap: () -> Unit,
    onSharingPermissions: () -> Unit,
    groupsViewModel: GroupsViewModel = viewModel()
) {
    val c = GlimpseTheme.colors
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
    var group by remember { mutableStateOf<GlimpseGroup?>(null) }
    var members by remember { mutableStateOf<List<GroupMember>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<GroupAction?>(null) }
    var memberToRemove by remember { mutableStateOf<GroupMember?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    val isCreator = currentUid != null && currentUid == group?.createdBy

    LaunchedEffect(groupId, attempt) {
        loadError = null
        if (currentUid == null) {
            loadError = "You are logged out. Please log in again."
            return@LaunchedEffect
        }
        groupsViewModel.getGroup(
            uid = currentUid,
            onSuccess = { groups ->
                val found = groups.firstOrNull { it.id == groupId }
                if (found == null) {
                    loadError = "This group no longer exists, or you are not in it."
                    loaded = true
                } else {
                    group = found
                    groupsViewModel.getGroupMembers(
                        memberIds = found.members.keys.toList(),
                        onSuccess = { members = it; loaded = true },
                        onFailure = { loadError = Diag.friendly(it); loaded = true }
                    )
                }
            },
            onFailure = { loadError = Diag.friendly(it); loaded = true }
        )
    }

    GlimpseScaffold(title = group?.name ?: "Group", onBack = onBack) { padding ->
        val g = group
        when {
            loadError != null && g == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { loaded = false; attempt++ },
                modifier = Modifier.padding(padding)
            )
            g == null -> SkeletonList(modifier = Modifier.padding(padding))
            else -> Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                Row(
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlimpseChip(g.type.ifBlank { "Group" }, tone = GlimpseTone.Accent)
                    Text(
                        if (members.size == 1) "1 person" else "${members.size} people",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                }
                if (actionError != null) {
                    InlineBanner(text = actionError ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }

                GroupedCard {
                    HubRow(Icons.Rounded.LocationOn, "View on map", "See who in this group is sharing", onClick = onViewMap)
                    HubRow(Icons.Rounded.PersonAdd, "Add people", "Invite people you are connected to", onClick = onAddPeople)
                    HubRow(Icons.Rounded.Tune, "What I share here", "Choose what this group can see", onClick = onSharingPermissions, showDivider = false)
                }

                SectionHeader("Members")
                GroupedCard {
                    members.forEachIndexed { index, member ->
                        val isOwner = member.uid == g.createdBy
                        val isMe = member.uid == currentUid
                        GlimpseListRow(
                            title = member.name.ifBlank { "GLIMPSE member" } + if (isMe) " (you)" else "",
                            leading = { GlimpseAvatar(name = member.name.ifBlank { "?" }, photoUrl = member.profilePhotoUrl.ifBlank { null }, size = 40.dp) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (isOwner) GlimpseChip("Creator", tone = GlimpseTone.Accent)
                                    if (isCreator && !isOwner) {
                                        GlimpseButton(text = "Remove", style = GlimpseButtonStyle.Text, onClick = { memberToRemove = member })
                                    }
                                }
                            }
                        )
                        if (index < members.lastIndex) GlimpseDivider()
                    }
                }

                SectionHeader("Group")
                GroupedCard {
                    if (isCreator) {
                        HubRow(Icons.Rounded.Delete, "Delete group", "Removes it for everyone", onClick = { pendingAction = GroupAction.Delete }, tone = GlimpseTone.Safety, showDivider = false)
                    } else {
                        HubRow(Icons.AutoMirrored.Rounded.ExitToApp, "Leave group", "You stop seeing each other here", onClick = { pendingAction = GroupAction.Leave }, tone = GlimpseTone.Safety, showDivider = false)
                    }
                }
            }
        }
    }

    memberToRemove?.let { m ->
        GlimpseConfirmDialog(
            title = "Remove ${m.name.ifBlank { "this person" }}?",
            message = "They will no longer see or be seen in this group. They stay in your connections.",
            confirmText = "Remove",
            destructive = true,
            onDismiss = { memberToRemove = null },
            onConfirm = {
                memberToRemove = null
                busy = true
                actionError = null
                groupsViewModel.removeMemberFromGroup(
                    uid = m.uid,
                    groupId = groupId,
                    onSuccess = { busy = false; members = members.filterNot { it.uid == m.uid } },
                    onFailure = { busy = false; actionError = Diag.friendly(it) }
                )
            }
        )
    }

    pendingAction?.let { action ->
        val leaving = action == GroupAction.Leave
        GlimpseConfirmDialog(
            title = if (leaving) "Leave this group?" else "Delete this group?",
            message = if (leaving) "You will stop sharing with this group and no longer see its members."
            else "The group is deleted for everyone. This cannot be undone.",
            confirmText = if (leaving) "Leave" else "Delete",
            destructive = true,
            onDismiss = { pendingAction = null },
            onConfirm = {
                pendingAction = null
                busy = true
                actionError = null
                if (leaving) {
                    groupsViewModel.removeMemberFromGroup(
                        uid = currentUid ?: "",
                        groupId = groupId,
                        onSuccess = { busy = false; onBack() },
                        onFailure = { busy = false; actionError = Diag.friendly(it) }
                    )
                } else {
                    groupsViewModel.deleteGroup(
                        groupId = groupId,
                        onSuccess = { busy = false; onBack() },
                        onFailure = { busy = false; actionError = Diag.friendly(it) }
                    )
                }
            }
        )
    }
}
