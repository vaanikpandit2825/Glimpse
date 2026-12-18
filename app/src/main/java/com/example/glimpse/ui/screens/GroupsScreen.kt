package com.example.glimpse.ui.screens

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
private val GlimpseTheme.colors.textPrimary: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.textPrimary
private val GlimpseTheme.colors.textSecondary: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.textSecondary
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

    LaunchedEffect(currentUser?.uid) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            GroupsTopBar(
                onBack = onBack
            )

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = GlimpseBlue
                        )
                    }
                }

                errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = 32.dp,
                                end = 32.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = errorMessage ?: "Something went wrong.",
                            color = GlimpseTheme.colors.textSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                groupList.isEmpty() -> {
                    EmptyGroupsState(
                        onCreateGroup = onCreateGroup
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = 16.dp,
                                end = 16.dp
                            )
                    ) {
                        Text(
                            text = "Your groups",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlimpseTheme.colors.textPrimary,
                            modifier = Modifier.padding(
                                start = 4.dp,
                                bottom = 12.dp
                            )
                        )

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(
                                bottom = 100.dp
                            )
                        ) {
                            items(
                                items = groupList,
                                key = { group -> group.id }
                            ) { group ->
                                GroupCard(
                                    group = group,
                                    members = groupMembers[group.id] ?: emptyList(),
                                    locationName = groupLocations[group.id],
                                    onClick = {
                                        onGroupClick(group)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }


    }
}

@Composable
private fun GroupsTopBar(
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(GlimpseTheme.colors.surface)
                .clickable {
                    onBack()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Back",
                tint = GlimpseTheme.colors.textPrimary,
                modifier = Modifier.size(21.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(
                text = "Groups",
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = GlimpseTheme.colors.textPrimary
            )

            Text(
                text = "Organize your connections\nand see them together on the map.",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = GlimpseTheme.colors.textSecondary
            )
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
    val groupIcon = when (group.type.lowercase()) {
        "family" -> Icons.Default.FamilyRestroom
        "friends" -> Icons.Default.People
        "college" -> Icons.Default.School
        "work" -> Icons.Default.BusinessCenter
        "trips" -> Icons.Default.CardTravel
        else -> Icons.Default.Groups
    }

    val memberCount = group.members.size

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(
                width = 1.dp,
                color = GlimpseTheme.colors.surface,
                shape = RoundedCornerShape(22.dp)
            )
            .clickable {
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            GlimpseTheme.colors.surfaceSunken,
                            GlimpseTheme.colors.surfaceSunken
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(GlimpseTheme.colors.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = groupIcon,
                    contentDescription = null,
                    tint = GlimpseBlue,
                    modifier = Modifier.size(25.dp)
                )
            }

            Spacer(
                modifier = Modifier.width(12.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = group.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = GlimpseTheme.colors.textPrimary
                )

                Spacer(
                    modifier = Modifier.height(2.dp)
                )

                Text(
                    text = "$memberCount ${
                        if (memberCount == 1) "member" else "members"
                    }",
                    fontSize = 14.sp,
                    color = GlimpseTheme.colors.textSecondary
                )

                if (!locationName.isNullOrBlank()) {
                    Spacer(
                        modifier = Modifier.height(5.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = GlimpseBlue,
                            modifier = Modifier.size(15.dp)
                        )

                        Spacer(
                            modifier = Modifier.width(4.dp)
                        )

                        Text(
                            text = locationName,
                            fontSize = 13.sp,
                            color = GlimpseTheme.colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                MemberAvatarPreview(
                    members = members,
                    totalCount = memberCount
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(GlimpseTheme.colors.surface.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowForwardIos,
                    contentDescription = "Open group",
                    tint = GlimpseTheme.colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MemberAvatarPreview(
    members: List<GroupMember>,
    totalCount: Int
) {
    val visibleMembers = members.take(4)

    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        visibleMembers.forEachIndexed { index, member ->
            Box(
                modifier = Modifier
                    .padding(
                        start = if (index == 0) 0.dp else 4.dp
                    )
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = GlimpseTheme.colors.surface,
                        shape = CircleShape
                    )
                    .background(GlimpseTheme.colors.surfaceSunken),
                contentAlignment = Alignment.Center
            ) {
                if (member.profilePhotoUrl.isNotBlank()) {
                    AsyncImage(
                        model = member.profilePhotoUrl,
                        contentDescription = member.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = member.name,
                        tint = GlimpseTheme.colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val remainingCount = totalCount - visibleMembers.size

        if (remainingCount > 0) {
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(GlimpseTheme.colors.surface)
                    .border(
                        width = 2.dp,
                        color = GlimpseTheme.colors.surface,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$remainingCount",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = GlimpseBlue
                )
            }
        }
    }
}

@Composable
private fun EmptyGroupsState(
    onCreateGroup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                end = 24.dp,
                bottom = 24.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(GlimpseBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = null,
                tint = GlimpseTheme.colors.onAccent,
                modifier = Modifier.size(42.dp)
            )
        }

        Spacer(
            modifier = Modifier.height(28.dp)
        )

        Text(
            text = "Create your first group",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = GlimpseTheme.colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "Organize your GLIMPSE connections\ninto groups.",
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = GlimpseTheme.colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(
            modifier = Modifier.height(28.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(GlimpseTheme.colors.surface)
                .border(
                    width = 1.dp,
                    color = GlimpseTheme.colors.surfaceSunken,
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            FeatureRow(
                icon = Icons.Default.People,
                text = "Keep your people organized"
            )

            FeatureRow(
                icon = Icons.Default.Groups,
                text = "See groups together on the map"
            )

            FeatureRow(
                icon = Icons.Default.CardTravel,
                text = "Perfect for family, friends, trips and more"
            )
        }

        Spacer(
            modifier = Modifier.height(28.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(GlimpseBlue)
                .clickable {
                    onCreateGroup()
                },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Create group",
                    color = GlimpseTheme.colors.onAccent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(
                    modifier = Modifier.width(12.dp)
                )

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            GlimpseTheme.colors.surface.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowForwardIos,
                        contentDescription = null,
                        tint = GlimpseTheme.colors.onAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(GlimpseTheme.colors.surfaceSunken),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GlimpseBlue,
                modifier = Modifier.size(21.dp)
            )
        }

        Spacer(
            modifier = Modifier.width(13.dp)
        )

        Text(
            text = text,
            fontSize = 14.sp,
            color = GlimpseTheme.colors.textPrimary
        )
    }
}