package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CardTravel
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.glimpse.Location.LocationNameRepository
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.domain.Freshness
import com.example.glimpse.ui.components.rememberLocationConnectionAvailable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.GroupMember
import com.example.glimpse.model.UserLocation
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val Background: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val GroupListSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White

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

    val locationConnected = rememberLocationConnectionAvailable()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = remember { FirebaseRepository() }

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

    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentUser?.uid, attempt) {
        val uid = currentUser?.uid
        isLoading = true
        errorMessage = null
        groupLocations = emptyMap()
        groupMembers = emptyMap()
        groupList = emptyList()
        val requestedAttempt = attempt
        val requestedUid = uid

        if (uid == null) {
            isLoading = false
            errorMessage = "Please log in to view your groups."
            return@LaunchedEffect
        }

        groupsViewModel.getGroup(
            uid = uid,
            onSuccess = { loadedGroups ->
                if (requestedAttempt != attempt || FirebaseAuth.getInstance().currentUser?.uid != requestedUid) return@getGroup
                groupList = loadedGroups
                isLoading = false
                errorMessage = null

                loadedGroups.forEach { group ->
                    val memberIds = group.members.keys.toList()

                    groupsViewModel.getGroupMembers(
                        memberIds = memberIds,
                        onSuccess = { members ->
                            if (requestedAttempt == attempt && FirebaseAuth.getInstance().currentUser?.uid == requestedUid) {
                                groupMembers = groupMembers + (group.id to members)
                            }
                        },
                        onFailure = {
                            if (requestedAttempt == attempt && FirebaseAuth.getInstance().currentUser?.uid == requestedUid) {
                                groupMembers = groupMembers + (group.id to emptyList())
                            }
                        }
                    )
                }
            },
            onFailure = { exception ->
                if (requestedAttempt == attempt && FirebaseAuth.getInstance().currentUser?.uid == requestedUid) {
                    errorMessage = Diag.friendly(exception)
                    isLoading = false
                }
            }
        )

    }

    // The optional group-area summary must not use stale or group-private positions.
    LaunchedEffect(groupList, currentUser?.uid, locationConnected, lifecycle) {
        groupLocations = emptyMap()
        val uid = currentUser?.uid ?: return@LaunchedEffect
        if (!locationConnected || groupList.isEmpty()) return@LaunchedEffect
        val geocoder = LocationNameRepository()
        // Reuse an in-memory area name for the same authorized members and ~100 m area.
        // Do not call the geocoder on each stationary refresh.
        val nameCache = mutableMapOf<String, Pair<String, String>>()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                groupLocations = emptyMap()
                val summaries = withTimeoutOrNull(20_000L) {
                    val locations = suspendCancellableCoroutine<List<UserLocation>> { continuation ->
                        repository.getUsersLocations { if (continuation.isActive) continuation.resume(it) }
                    }
                    val now = ServerClock.synchronizedNow()
                    val result = mutableMapOf<String, String>()
                    for (group in groupList) {
                        val memberIds = group.members.filterValues { it }.keys
                        val visible = mutableListOf<UserLocation>()
                        for (location in locations) {
                            if (location.uid !in memberIds ||
                                Freshness.of(Freshness.age(now, location.timestamp)) != Freshness.LIVE) continue
                            val allowed = if (location.uid == uid) true else {
                                suspendCancellableCoroutine<Boolean> { continuation ->
                                    repository.getGroupSharingPermissions(group.id, location.uid,
                                        onSuccess = { if (continuation.isActive) continuation.resume(it.location) },
                                        onFailure = { if (continuation.isActive) continuation.resume(false) })
                                }
                            }
                            if (allowed) visible.add(location)
                        }
                        if (visible.isEmpty()) continue
                        val lat = visible.map { it.latitude }.average()
                        val lon = visible.map { it.longitude }.average()
                        val cacheKey = "${visible.map { it.uid }.sorted()}:${kotlin.math.round(lat * 1000)}:${kotlin.math.round(lon * 1000)}"
                        val cached = nameCache[group.id]?.takeIf { it.first == cacheKey }?.second
                        val name = cached ?: suspendCancellableCoroutine<String?> { continuation ->
                            geocoder.getLocationName(latitude = lat, longitude = lon,
                                onResult = { if (continuation.isActive) continuation.resume(it) })
                        }
                        if (!name.isNullOrBlank()) {
                            result[group.id] = name
                            nameCache[group.id] = cacheKey to name
                        }
                    }
                    result.toMap()
                }
                if (FirebaseAuth.getInstance().currentUser?.uid == uid) groupLocations = summaries.orEmpty()
                delay(60_000L)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            GroupsTopBar(
                onBack = onBack,
                onCreateGroup = onCreateGroup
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
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = TextSecondary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = { isLoading = true; errorMessage = null; attempt++ }) {
                            Text("Retry", color = GlimpseBlue)
                        }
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
                            color = TextPrimary,
                            modifier = Modifier.padding(
                                start = 4.dp,
                                bottom = 12.dp
                            )
                        )

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(
                                bottom = 24.dp
                            )
                        ) {
                            items(
                                items = groupList,
                                key = { group -> group.id }
                            ) { group ->
                                GroupCard(
                                    group = group,
                                    members = groupMembers[group.id] ?: emptyList(),
                                    locationName = if (locationConnected) groupLocations[group.id]?.let { "Recent area · $it" } else null,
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
    onBack: () -> Unit,
    onCreateGroup: () -> Unit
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
                .background(GroupListSurface)
                .clickable {
                    onBack()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Back",
                tint = TextPrimary,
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
                color = TextPrimary
            )

            Text(
                text = "Organize your connections\nand see them together on the map.",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = TextSecondary
            )
        }
        IconButton(onClick = onCreateGroup) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Create group",
                tint = GlimpseBlue,
                modifier = Modifier.size(24.dp)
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
                color = GroupListSurface,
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
                            if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFE5F0F5),
                            if (GlimpseTheme.colors.isDark) GroupListSurface else Color(0xFFE8F0E8)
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
                    .background(GroupListSurface),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Spacer(
                    modifier = Modifier.height(2.dp)
                )

                Text(
                    text = "$memberCount ${
                        if (memberCount == 1) "member" else "members"
                    }",
                    fontSize = 14.sp,
                    color = TextSecondary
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
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                    .background(GroupListSurface.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowForwardIos,
                    contentDescription = "Open group",
                    tint = TextPrimary,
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
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val capacity = (maxWidth.value / 38f).toInt().coerceIn(1, 5)
        val visibleCount = if (totalCount > capacity) (capacity - 1).coerceAtLeast(0) else capacity
        val visibleMembers = members.take(minOf(4, visibleCount))
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                            color = GroupListSurface,
                            shape = CircleShape
                        )
                        .background(if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFE8EDF0)),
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
                            tint = TextSecondary,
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
                        .background(GroupListSurface)
                        .border(
                            width = 2.dp,
                            color = GroupListSurface,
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
}

@Composable
private fun EmptyGroupsState(
    onCreateGroup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
                tint = Color.White,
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
            color = TextPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "Organize your GLIMPSE connections\ninto groups.",
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(
            modifier = Modifier.height(28.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(GroupListSurface)
                .border(
                    width = 1.dp,
                    color = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary.copy(alpha = 0.25f) else Color(0xFFE5E9EC),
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
                    color = Color.White,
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
                            Color.White.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowForwardIos,
                        contentDescription = null,
                        tint = Color.White,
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
                .background(if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFE5F1F8)),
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
            color = TextPrimary
        )
    }
}
