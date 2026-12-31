package com.example.glimpse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.BuildConfig
import com.example.glimpse.Location.LocationRepository
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.domain.Freshness
import com.example.glimpse.ui.components.rememberLocationConnectionAvailable
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.GroupMember
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.model.UserLocation
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.FreshnessDot
import com.example.glimpse.ui.designsystem.dotColor
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.util.LocationPlaceUtils
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val MapPanel: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White
private val MapText: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color.Black
private val MapSecondary: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color.Gray

data class GroupMapLocation(
    val member: GroupMember,
    val location: UserLocation
)

@Composable
fun GroupMapScreen(
    groupId: String,
    onBack: () -> Unit,
    groupsViewModel: GroupsViewModel = viewModel(),
    connectionViewModel: ConnectionRequestViewModel = viewModel(),
    onViewMemberProfile: (GroupMember) -> Unit
) {
    val repository = remember {
        FirebaseRepository()
    }

    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val locationRepository = remember {
        LocationRepository(context)
    }

    val scope = rememberCoroutineScope()

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid

    var group by remember {
        mutableStateOf<GlimpseGroup?>(null)
    }

    var members by remember {
        mutableStateOf(emptyList<GroupMember>())
    }

    var locations by remember {
        mutableStateOf(emptyList<UserLocation>())
    }

    var groupLoaded by remember {
        mutableStateOf(false)
    }

    var membersLoaded by remember {
        mutableStateOf(false)
    }

    var locationsLoaded by remember {
        mutableStateOf(false)
    }

    var freshnessTick by remember {
        mutableStateOf(0)
    }

    val locationConnected = rememberLocationConnectionAvailable()
    var nowMs by remember { mutableStateOf(ServerClock.synchronizedNow()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                nowMs = ServerClock.synchronizedNow()
                delay(10_000L)
            }
        }
    }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var selectedMemberUid by remember { mutableStateOf<String?>(null) }
    var initialCameraSet by remember(groupId) { mutableStateOf(false) }
    var requestGeneration by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        active = true
        onDispose { active = false }
    }

    var groupSharingPermissions by remember {
        mutableStateOf<Map<String, SharingPermissions>>(emptyMap())
    }

    var selectedMemberPlaceName by remember {
        mutableStateOf<String?>(null)
    }

    if (currentUid == null) {
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("You're signed out. Log in again.")
            TextButton(onClick = onBack) { Text("Back", color = GlimpseBlue) }
        }
        return
    }

    LaunchedEffect(groupId, currentUid, attempt, freshnessTick, locationConnected) {
        requestGeneration++
        val generation = requestGeneration
        loadError = null
        groupLoaded = false
        membersLoaded = false
        locationsLoaded = false
        group = null
        members = emptyList()
        locations = emptyList()
        groupSharingPermissions = emptyMap()
        selectedMemberPlaceName = null
        if (!locationConnected) {
            selectedMemberUid = null
            loadError = "Offline. Shared locations are hidden until you reconnect."
            groupLoaded = true
            membersLoaded = true
            locationsLoaded = true
            return@LaunchedEffect
        }

        selectedMemberUid = null
        selectedMemberPlaceName = null

        groupsViewModel.getGroup(
            uid = currentUid,
            onSuccess = { groups ->
                if (!active || generation != requestGeneration) return@getGroup
                val selectedGroup = groups.firstOrNull { it.id == groupId }
                group = selectedGroup
                groupLoaded = true

                if (selectedGroup == null) {
                    loadError = "This group no longer exists, or you are not in it."
                    membersLoaded = true
                    locationsLoaded = true
                    return@getGroup
                }

                val memberIds = selectedGroup.members.filterValues { it }.keys.toList()
                groupsViewModel.getGroupMembers(
                    memberIds = memberIds,
                    onSuccess = {
                        if (active && generation == requestGeneration) {
                            members = it
                            membersLoaded = true
                        }
                    },
                    onFailure = {
                        if (active && generation == requestGeneration) {
                            Diag.fail("group.map.members", it)
                            loadError = Diag.friendly(it)
                            membersLoaded = true
                        }
                    }
                )

                memberIds.forEach { memberUid ->
                    groupsViewModel.getGroupSharingPermissions(
                        groupId = selectedGroup.id,
                        uid = memberUid,
                        onSuccess = { permissions ->
                            if (active && generation == requestGeneration) {
                                groupSharingPermissions = groupSharingPermissions + (memberUid to permissions)
                            }
                        },
                        onFailure = {
                            if (active && generation == requestGeneration) {
                                groupSharingPermissions = groupSharingPermissions + (
                                        memberUid to SharingPermissions(
                                            location = false,
                                            profile = false,
                                            locationHistory = false
                                        )
                                        )
                            }
                        }
                    )
                }

                repository.getUsersLocations { result ->
                    if (active && generation == requestGeneration) {
                        locations = result
                        locationsLoaded = true
                    }
                }
            },
            onFailure = {
                if (active && generation == requestGeneration) {
                    Diag.fail("group.map.load", it)
                    loadError = Diag.friendly(it)
                    groupLoaded = true
                    membersLoaded = true
                    locationsLoaded = true
                }
            }
        )
        delay(20_000)
        val permissionsPending = group?.members?.filterValues { it }?.keys.orEmpty().any {
            it != currentUid && it !in groupSharingPermissions
        }
        if (active && generation == requestGeneration && loadError == null &&
            (!groupLoaded || !membersLoaded || !locationsLoaded || permissionsPending)
        ) {
            loadError = "Map data is taking too long to load. Check your connection and try again."
        }
    }

    LaunchedEffect(lifecycle) {
        var resumedBefore = false
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (resumedBefore) freshnessTick++
            resumedBefore = true
            while (true) {
                delay(60_000)
                freshnessTick++
            }
        }
    }

    val isLoading = !groupLoaded || !membersLoaded || !locationsLoaded ||
            group?.members?.filterValues { it }?.keys.orEmpty().any {
                it != currentUid && it !in groupSharingPermissions
            }

    val visibleLocations = remember(
        group,
        members,
        locations,
        groupSharingPermissions,
        currentUid,
        nowMs
    ){
        val currentGroup = group
            ?: return@remember emptyList()

        val groupMemberIds =
            currentGroup.members.filterValues { it }.keys

        members.mapNotNull { member ->

            if (member.uid !in groupMemberIds) {
                return@mapNotNull null
            }

            val location =
                locations.firstOrNull {
                    it.uid == member.uid
                }
                    ?: return@mapNotNull null

            val canShowLocation =
                member.uid == currentUid ||
                        groupSharingPermissions[member.uid]?.location == true

            if (!canShowLocation || Freshness.age(nowMs, location.timestamp) == null || !location.latitude.isFinite() || !location.longitude.isFinite() ||
                location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0
            ) {
                return@mapNotNull null
            }

            val displayMember = if (member.uid == currentUid || groupSharingPermissions[member.uid]?.profile == true) {
                member
            } else {
                member.copy(name = "Group member", profilePhotoUrl = "")
            }
            GroupMapLocation(
                member = displayMember,
                location = location
            )
        }
    }

    val shownLocations = if (!locationConnected || isLoading || loadError != null) emptyList() else visibleLocations
    val selectedMember = shownLocations.firstOrNull { it.member.uid == selectedMemberUid }
    val cameraState = rememberCameraState()

    LaunchedEffect(shownLocations) {

        if (shownLocations.isNotEmpty() && !initialCameraSet) {
            initialCameraSet = true

            val latitude =
                shownLocations
                    .map { it.location.latitude }
                    .average()

            val longitude =
                shownLocations
                    .map { it.location.longitude }
                    .average()

            cameraState.animateTo(
                CameraPosition(
                    target = Position(
                        longitude,
                        latitude
                    ),
                    zoom = if (shownLocations.size == 1) {
                        15.0
                    } else {
                        12.5
                    }
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MapPanel)
    ) {

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        ) {

            for (item in shownLocations) {
                key(item.member.uid) {
                    val source = rememberGeoJsonSource(
                        data = GeoJsonData.Features(
                            Point(
                                Position(
                                    longitude = item.location.longitude,
                                    latitude = item.location.latitude
                                )
                            )
                        )
                    )

                    val dot = Freshness.of(Freshness.age(nowMs, item.location.timestamp)).dotColor()
                    val ring = MapPanel
                    CircleLayer(
                        id = "group-location-${item.member.uid}",
                        source = source,
                        radius = const(9.dp),
                        color = const(dot),
                        strokeColor = const(ring),
                        strokeWidth = const(3.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    top = 12.dp,
                    start = 16.dp,
                    end = 16.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MapPanel),
                contentAlignment = Alignment.Center
            ) {

                IconButton(
                    onClick = onBack
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MapText
                    )
                }
            }

            Spacer(
                modifier = Modifier.size(12.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(
                        RoundedCornerShape(16.dp)
                    )
                    .background(MapPanel)
                    .padding(
                        horizontal = 16.dp,
                        vertical = 10.dp
                    )
            ) {

                Text(
                    text = group?.name ?: "Group Map",
                    style = MaterialTheme.typography.titleMedium,
                    color = MapText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = 222.dp
                )
                .size(50.dp)
                .clip(CircleShape)
                .background(MapPanel),
            contentAlignment = Alignment.Center
        ) {

            IconButton(
                onClick = {

                    locationRepository.getCurrentLocation { location ->

                        if (location != null) {

                            scope.launch {

                                cameraState.animateTo(
                                    CameraPosition(
                                        target = Position(
                                            location.longitude,
                                            location.latitude
                                        ),
                                        zoom = 15.5
                                    )
                                )
                            }
                        } else {
                            Toast.makeText(context, "Current location unavailable", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            ) {

                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "My location",
                    tint = GlimpseBlue
                )
            }
        }

        if (isLoading && loadError == null) {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {

                CircularProgressIndicator(
                    color = GlimpseBlue
                )
            }
        }

        loadError?.let { err ->
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MapPanel)
            ) {
                ErrorState(message = err, onRetry = { attempt++ })
            }
        }
        if (locationConnected && !isLoading && loadError == null && visibleLocations.isEmpty()) {

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(
                        RoundedCornerShape(24.dp)
                    )
                    .background(MapPanel)
                    .padding(20.dp)
            ) {

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Icon(
                        imageVector = Icons.Rounded.LocationOff,
                        contentDescription = null,
                        tint = MapSecondary,
                        modifier = Modifier.size(28.dp)
                    )

                    Spacer(
                        modifier = Modifier.height(8.dp)
                    )

                    Text(
                        text = "No shared locations",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(
                        modifier = Modifier.height(4.dp)
                    )

                    Text(
                        text = "No group member is currently sharing their location with you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MapSecondary
                    )
                }
            }
        }

        if (selectedMember != null) {
            val item = selectedMember
            val isMe = item.member.uid == currentUid
            val permissions = groupSharingPermissions[item.member.uid] ?: SharingPermissions(
                location = isMe,
                profile = isMe,
                locationHistory = false
            )
            if (isMe || permissions.profile) {
                MemberLocationSheet(
                    member = item.member,
                    location = item.location,
                    permissions = permissions,
                    placeName = selectedMemberPlaceName,
                    onDismiss = { selectedMemberUid = null },
                    onViewProfile = {
                        if (isMe || groupSharingPermissions[item.member.uid]?.profile == true) {
                            onViewMemberProfile(item.member)
                        }
                    }
                )
            } else {
                AlertDialog(
                    onDismissRequest = { selectedMemberUid = null },
                    title = { Text("Shared location") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(selectedMemberPlaceName ?: if (Freshness.of(Freshness.age(nowMs, item.location.timestamp)) == Freshness.LIVE) "Recent location" else "Last known location")
                            Text(Freshness.detail(Freshness.age(nowMs, item.location.timestamp)), color = MapSecondary)
                            Text("This member has not shared their profile.", color = MapSecondary)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { selectedMemberUid = null }) { Text("Close") }
                    }
                )
            }
        }

        if (locationConnected && !isLoading && loadError == null && visibleLocations.isNotEmpty()) {

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(
                        RoundedCornerShape(24.dp)
                    )
                    .background(MapPanel)
                    .padding(16.dp)
            ) {

                Text(
                    text = "${shownLocations.size} visible locations",
                    style = MaterialTheme.typography.titleMedium,
                    color = MapText
                )

                Spacer(
                    modifier = Modifier.height(10.dp)
                )

                Column(
                    modifier = Modifier.heightIn(max = 130.dp).verticalScroll(rememberScrollState())
                ) {
                    shownLocations.forEach { item ->

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clickable {
                                    selectedMemberUid = item.member.uid
                                    selectedMemberPlaceName = null
                                    val generation = requestGeneration

                                    LocationPlaceUtils.getPlaceName(
                                        context = context,
                                        latitude = item.location.latitude,
                                        longitude = item.location.longitude
                                    ) { placeName ->
                                        if (active && generation == requestGeneration && selectedMemberUid == item.member.uid) {
                                            selectedMemberPlaceName = placeName
                                        }
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            FreshnessDot(
                                Freshness.of(Freshness.age(nowMs, item.location.timestamp))
                            )

                            Spacer(
                                modifier = Modifier.size(10.dp)
                            )

                            Column {
                                Text(
                                    text = if (item.member.uid == currentUid) "You" else item.member.name.ifBlank { "Group member" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MapText
                                )

                                Text(
                                    text = Freshness.detail(Freshness.age(nowMs, item.location.timestamp)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MapSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
