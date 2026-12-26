package com.example.glimpse.ui.screens

import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocationOn
import com.example.glimpse.ui.designsystem.EmptyState
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseIconBadge
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.SkeletonList
import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CardTravel
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.glimpse.model.GroupMember
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.runtime.LaunchedEffect
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.Location.LocationNameRepository
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.UserLocation

private val GlimpseBlue: Color

    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.accent
private val Background: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.canvas
@Composable
fun GroupsScreen(
    onBack: () -> Unit = {},
    onCreateGroup: () -> Unit = {},
    onGroupClick: (GlimpseGroup) -> Unit = {},
    groupsViewModel: GroupsViewModel = viewModel(),
    connectionViewModel: ConnectionRequestViewModel = viewModel()
) {
    val currentUser = FirebaseAuth.getInstance().currentUser

    var groupList by remember {
        mutableStateOf<List<GlimpseGroup>>(emptyList())
    }

    var locations by remember {
        mutableStateOf<List<UserLocation>>(emptyList())
    }

    var connections by remember {
        mutableStateOf<List<ConnectionRequest>>(emptyList())
    }

    var groupLocations by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var groupMembers by remember {
        mutableStateOf<Map<String, List<GroupMember>>>(emptyMap())
    }

    var attempt by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    LaunchedEffect(currentUser?.uid, attempt) {
        val uid = currentUser?.uid

        if (uid == null) {
            isLoading = false
            errorMessage = "Please log in to view your groups."
            return@LaunchedEffect
        }

        groupsViewModel.getGroup(
            uid = uid,
            onSuccess = { loadedGroups ->
                groupList = loadedGroups
                isLoading = false
                errorMessage = null

                loadedGroups.forEach { group ->
                    val memberIds = group.members.keys.toList()

                    groupsViewModel.getGroupMembers(
                        memberIds = memberIds,
                        onSuccess = { members ->
                            groupMembers = groupMembers + (group.id to members)
                        },
                        onFailure = {
                            groupMembers = groupMembers + (group.id to emptyList())
                        }
                    )
                }
            },
            onFailure = { exception ->
                errorMessage =
                    exception.message ?: "Unable to load groups."
                isLoading = false
            }
        )

        connectionViewModel.getConnections(
            onResult = {
                connections = it
            },
            onFailure = {}
        )

        FirebaseRepository().getUsersLocations {
            locations = it
        }
    }

    LaunchedEffect(
        groupList,
        groupMembers,
        locations,
        connections
    ) {
        val locationRepository = LocationNameRepository()
        val result = mutableMapOf<String, String>()

        groupList.forEach { group ->

            val sharingMemberIds = connections
                .filter { it.senderSharing.location }
                .map { it.senderUid }
                .toSet()

            val visibleLocations = groupMembers[group.id]
                .orEmpty()
                .filter { member ->
                    member.uid == currentUser?.uid ||
                            member.uid in sharingMemberIds
                }
                .mapNotNull { member ->
                    locations.firstOrNull {
                        it.uid == member.uid
                    }
                }

            if (visibleLocations.isEmpty()) {
                return@forEach
            }

            val averageLatitude =
                visibleLocations.map { it.latitude }.average()

            val averageLongitude =
                visibleLocations.map { it.longitude }.average()

            locationRepository.getLocationName(
                latitude = averageLatitude,
                longitude = averageLongitude
            ) { name ->

                if (!name.isNullOrBlank()) {
                    groupLocations =
                        groupLocations + (group.id to name)
                }
            }
        }
    }

    GlimpseScaffold(
        title = "Groups",
        onBack = onBack,
        actions = {
            androidx.compose.material3.IconButton(onClick = onCreateGroup) {
                androidx.compose.material3.Icon(Icons.Rounded.Add, contentDescription = "Create group", tint = GlimpseTheme.colors.accent)
            }
        }
    ) { padding ->
        when {
            isLoading -> SkeletonList(modifier = Modifier.padding(padding))
            errorMessage != null -> ErrorState(
                message = errorMessage ?: "Something went wrong.",
                onRetry = { isLoading = true; errorMessage = null; attempt++ },
                modifier = Modifier.padding(padding)
            )
            groupList.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Groups,
                title = "No groups yet",
                message = "Make a group for family, friends or a trip. Everyone chooses what they share with it.",
                modifier = Modifier.padding(padding),
                actionLabel = "Create a group",
                onAction = onCreateGroup
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                items(items = groupList, key = { it.id }) { group ->
                    GroupCard(
                        group = group,
                        members = groupMembers[group.id] ?: emptyList(),
                        locationName = groupLocations[group.id],
                        onClick = { onGroupClick(group) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: GlimpseGroup,
    members: List<GroupMember>,
    locationName: String?,
    onClick: () -> Unit
) {
    val c = GlimpseTheme.colors
    val icon = when (group.type.lowercase()) {
        "family" -> Icons.Default.FamilyRestroom
        "friends" -> Icons.Default.People
        "college" -> Icons.Default.School
        "work" -> Icons.Default.BusinessCenter
        "trips" -> Icons.Default.CardTravel
        else -> Icons.Default.Groups
    }
    val count = group.members.size
    GlimpseCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlimpseIconBadge(icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(group.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, maxLines = 1)
                Text(
                    if (count == 1) "1 member" else "$count members",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
            }
            androidx.compose.material3.Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textDisabled)
        }
        if (members.isNotEmpty() || !locationName.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    members.take(4).forEach { m ->
                        GlimpseAvatar(name = m.name.ifEmpty { "?" }, photoUrl = m.profilePhotoUrl.ifBlank { null }, size = 28.dp)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!locationName.isNullOrBlank()) GlimpseChip(locationName, tone = GlimpseTone.Accent)
            }
        }
    }
}
