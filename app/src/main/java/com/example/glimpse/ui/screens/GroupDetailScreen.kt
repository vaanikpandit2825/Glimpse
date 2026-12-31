package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.glimpse.firebase.Diag
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.GroupMember
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private val GlimpseBlue: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlimpseTheme.colors.accent
private val Background: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlimpseTheme.colors.canvas
private val TextPrimary: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlimpseTheme.colors.textPrimary
private val TextSecondary: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlimpseTheme.colors.textSecondary
private val CardBorder: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlimpseTheme.colors.hairline

private enum class GroupAction { Leave, Delete }

/** One group: its people, quick actions, and leave or delete. Only the creator can remove people or delete. */
@OptIn(ExperimentalMaterial3Api::class)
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

    var showOptions by remember { mutableStateOf(false) }
    var showRemoveMemberSheet by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
    ) {
        GroupTopBar(
            group = group,
            onBack = onBack,
            onOptions = {
                if (!busy && group != null) showOptions = true
            }
        )

        when {
            loadError != null && group == null -> ErrorState(message = loadError ?: "", onRetry = { loaded = false; attempt++ })
            !loaded && group == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = GlimpseBlue
                    )
                }
            }

            group != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 12.dp,
                        bottom = 30.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        if (loadError != null || actionError != null) {
                            InlineBanner(text = actionError ?: loadError ?: "", tone = GlimpseTone.Safety)
                            TextButton(onClick = { attempt++ }) { Text("Retry") }
                        }
                        GroupOverview(
                            group = group!!,
                            members = members
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlimpseButton(text = "View map", onClick = onViewMap, modifier = Modifier.weight(1f))
                            GlimpseButton(text = "Add people", onClick = onAddPeople, modifier = Modifier.weight(1f), style = GlimpseButtonStyle.Secondary)
                        }
                        TextButton(onClick = onSharingPermissions) { Text("Sharing permissions") }
                    }

                    item {
                        Column {
                            Text(
                                text = "Members",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )

                            Spacer(
                                modifier = Modifier.height(3.dp)
                            )

                            Text(
                                text = "${members.size} people in this group",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    items(
                        items = members,
                        key = { it.uid }
                    ) { member ->
                        GroupMemberItem(
                            member = member,
                            isCreator = member.uid == group!!.createdBy
                        )
                    }
                }
            }
        }
    }

    if (showOptions && group != null) {
        GroupOptionsSheet(
            isCreator = isCreator,
            onDismiss = {
                showOptions = false
            },
            onAddPeople = {
                showOptions = false
                onAddPeople()
            },
            onViewMap = {
                showOptions = false
                onViewMap()
            },
            onRemoveMember = {
                showOptions = false
                showRemoveMemberSheet = true
            },
            onLeaveGroup = {
                showOptions = false
                pendingAction = GroupAction.Leave
            },
            onDeleteGroup = {
                showOptions = false
                pendingAction = GroupAction.Delete
            },
            onSharingPermissions = {
                showOptions = false
                onSharingPermissions()
            },
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true
            )
        )
    }

    if (showRemoveMemberSheet && isCreator) {
        RemoveMemberSheet(
            members = members.filter {
                it.uid != currentUid && it.uid != group?.createdBy
            },
            onDismiss = {
                showRemoveMemberSheet = false
            },
            onMemberSelected = { member ->
                showRemoveMemberSheet = false
                memberToRemove = member
            }
        )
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoveMemberSheet(
    members: List<GroupMember>,
    onDismiss: () -> Unit,
    onMemberSelected: (GroupMember) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlimpseTheme.colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 28.dp
                )
        ) {
            Text(
                text = "Remove member",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Spacer(
                modifier = Modifier.height(6.dp)
            )

            Text(
                text = "Choose someone to remove from this group.",
                fontSize = 13.sp,
                color = TextSecondary
            )

            Spacer(
                modifier = Modifier.height(18.dp)
            )

            if (members.isEmpty()) {
                Text(
                    text = "There are no other members to remove.",
                    fontSize = 14.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(
                        vertical = 20.dp
                    )
                )
            } else {
                members.forEach { member ->
                    RemoveMemberItem(
                        member = member,
                        onClick = {
                            onMemberSelected(member)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoveMemberItem(
    member: GroupMember,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF5F8FC))
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(50.dp)
        ) {
            if (member.profilePhotoUrl.isNotEmpty()) {
                AsyncImage(
                    model = member.profilePhotoUrl,
                    contentDescription = "Profile photo",
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(GlimpseTheme.colors.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        tint = GlimpseBlue
                    )
                }
            }
        }

        Spacer(
            modifier = Modifier.width(12.dp)
        )

        Text(
            text = member.name.ifEmpty {
                "Unknown user"
            },
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
    }

    Spacer(
        modifier = Modifier.height(8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupOptionsSheet(
    isCreator: Boolean,
    onDismiss: () -> Unit,
    onAddPeople: () -> Unit,
    onViewMap: () -> Unit,
    onRemoveMember: () -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onSharingPermissions:()->Unit,
    sheetState: SheetState
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlimpseTheme.colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 28.dp
                )
        ) {
            Text(
                text = "Group options",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Spacer(
                modifier = Modifier.height(18.dp)
            )

            GroupOptionItem(
                icon = Icons.Rounded.GroupAdd,
                title = "Add people",
                onClick = onAddPeople
            )

            GroupOptionItem(
                icon = Icons.Rounded.LocationOn,
                title = "View group on map",
                onClick = onViewMap
            )

            GroupOptionItem(
                icon=Icons.Rounded.Security,
                title="Sharing Permissions",
                onClick = onSharingPermissions
            )

            if (isCreator) {
                GroupOptionItem(
                    icon = Icons.Rounded.RemoveCircleOutline,
                    title = "Remove member",
                    onClick = onRemoveMember
                )

                GroupOptionItem(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Delete group",
                    destructive = true,
                    onClick = onDeleteGroup
                )
            } else {
                GroupOptionItem(
                    icon = Icons.Rounded.ExitToApp,
                    title = "Leave group",
                    destructive = true,
                    onClick = onLeaveGroup
                )
            }
        }
    }
}

@Composable
private fun GroupOptionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (destructive) {
                    Color(0xFFFFF5F5)
                } else {
                    Color(0xFFF5F8FC)
                }
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = 16.dp,
                vertical = 15.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (destructive) {
                    Color(0xFFD32F2F)
                } else {
                    GlimpseBlue
                }
            )
        }

        Spacer(
            modifier = Modifier.width(10.dp)
        )

        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = if (destructive) {
                Color(0xFFD32F2F)
            } else {
                TextPrimary
            }
        )
    }
}

@Composable
private fun GroupTopBar(
    group: GlimpseGroup?,
    onBack: () -> Unit,
    onOptions: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = TextPrimary
            )
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = group?.name ?: "Group",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1
            )

            if (!group?.type.isNullOrEmpty()) {
                Text(
                    text = group?.type ?: "",
                    fontSize = 11.sp,
                    color = GlimpseBlue
                )
            }
        }

        IconButton(
            onClick = onOptions,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Group options",
                tint = TextPrimary
            )
        }
    }
}

@Composable
private fun GroupOverview(
    group: GlimpseGroup,
    members: List<GroupMember>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(GlimpseTheme.colors.surface)
            .border(
                width = 1.dp,
                color = CardBorder,
                shape = RoundedCornerShape(26.dp)
            )
            .padding(22.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(RoundedCornerShape(21.dp))
                    .background(GlimpseTheme.colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.People,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = GlimpseBlue
                )
            }

            Spacer(
                modifier = Modifier.width(16.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = group.name,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Spacer(
                    modifier = Modifier.height(4.dp)
                )

                Text(
                    text = group.type,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = GlimpseBlue
                )
            }
        }

        Spacer(
            modifier = Modifier.height(22.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MemberAvatarStack(
                members = members
            )

            Spacer(
                modifier = Modifier.width(12.dp)
            )

            Column {
                Text(
                    text = "${members.size} members",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                Text(
                    text = "Your GLIMPSE circle",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun MemberAvatarStack(
    members: List<GroupMember>
) {
    val visibleMembers = members.take(4)

    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        visibleMembers.forEachIndexed { index, member ->
            Box(
                modifier = Modifier
                    .offset(
                        x = if (index == 0) {
                            0.dp
                        } else {
                            (-8).dp
                        }
                    )
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(GlimpseTheme.colors.surface)
                    .border(
                        width = 2.dp,
                        color = Color.White,
                        shape = CircleShape
                    )
            ) {
                    if (member.profilePhotoUrl.isNotEmpty()) {
                        AsyncImage(
                            model = member.profilePhotoUrl,
                            contentDescription = "Profile photo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(GlimpseTheme.colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = GlimpseBlue
                            )
                        }
                    }
                }
            }

            if (members.size > 4) {
                Box(
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEAF3F8)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+${members.size - 4}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlimpseBlue
                    )
                }
            }
        }
    }

    @Composable
    private fun GroupMemberItem(
        member: GroupMember,
        isCreator: Boolean
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(17.dp))
                .background(GlimpseTheme.colors.surface)
                .border(
                    width = 1.dp,
                    color = CardBorder,
                    shape = RoundedCornerShape(17.dp)
                )
                .padding(
                    horizontal = 14.dp,
                    vertical = 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (member.profilePhotoUrl.isNotEmpty()) {
                AsyncImage(
                    model = member.profilePhotoUrl,
                    contentDescription = "Profile photo",
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(GlimpseTheme.colors.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(27.dp),
                        tint = GlimpseBlue
                    )
                }
            }

            Spacer(
                modifier = Modifier.width(12.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = member.name.ifEmpty {
                        "Unknown user"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                Spacer(
                    modifier = Modifier.height(3.dp)
                )

                Text(
                    text = if (isCreator) {
                        "Group creator"
                    } else {
                        "Member"
                    },
                    fontSize = 11.sp,
                    color = if (isCreator) {
                        GlimpseBlue
                    } else {
                        TextSecondary
                    }
                )
            }

            if (isCreator) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GlimpseTheme.colors.accentSoft)
                        .padding(
                            horizontal = 8.dp,
                            vertical = 5.dp
                        )
                ) {
                    Text(
                        text = "Creator",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlimpseBlue
                    )
                }
            }
        }
    }
