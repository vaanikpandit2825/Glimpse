package com.example.glimpse.ui.screens

import com.example.glimpse.domain.Freshness
import com.example.glimpse.firebase.Diag
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.FreshnessDot
import com.example.glimpse.ui.designsystem.dotColor
import androidx.compose.foundation.layout.statusBarsPadding
import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.ReadOnlyComposable
import com.example.glimpse.firebase.ServerClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.BuildConfig
import com.example.glimpse.Location.LocationRepository
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.model.GroupMember
import com.example.glimpse.model.UserLocation
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.spatialk.geojson.Position
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Point
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.util.LocationPlaceUtils
private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.accent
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

    val nowMs = remember(freshnessTick) { ServerClock.now() }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var selectedMember by remember {
        mutableStateOf<GroupMapLocation?>(null)
    }

    var selectedMemberPermission by remember{
        mutableStateOf<SharingPermissions?>(null)
    }

    var groupSharingPermissions by remember {
        mutableStateOf<Map<String, SharingPermissions>>(emptyMap())
    }

    var selectedMemberPlaceName by remember {
        mutableStateOf<String?>(null)
    }

    if (currentUid == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("User is not logged in")
        }
        return
    }

    LaunchedEffect(groupId, attempt) {
        loadError = null
        groupLoaded = false
        membersLoaded = false
        locationsLoaded = false
        groupsViewModel.getGroup(
            uid = currentUid,
            onSuccess = { groups ->

                val selectedGroup =
                    groups.firstOrNull { it.id == groupId }

                group = selectedGroup
                groupLoaded = true

                if (selectedGroup != null) {

                    groupsViewModel.getGroupMembers(
                        memberIds = selectedGroup.members.keys.toList(),
                        onSuccess = {
                            members = it
                            membersLoaded = true
                        },
                        onFailure = {
                            Diag.fail("group.map.members", it)
                            loadError = Diag.friendly(it)
                            membersLoaded = true
                        }
                    )

                    selectedGroup.members.keys.forEach { memberUid ->
                        groupsViewModel.getGroupSharingPermissions(
                            groupId = selectedGroup.id,
                            uid = memberUid,
                            onSuccess = { permissions ->
                                groupSharingPermissions =
                                    groupSharingPermissions + (
                                            memberUid to permissions
                                            )
                            },
                            onFailure = {
                                groupSharingPermissions =
                                    groupSharingPermissions + (
                                            memberUid to SharingPermissions(
                                                location = false,
                                                profile = true,
                                                locationHistory = false
                                            )
                                            )
                            }
                        )
                    }


                } else {
                    membersLoaded = true
                }
            },
            onFailure = {
                Diag.fail("group.map.load", it)
                loadError = Diag.friendly(it)
                groupLoaded = true
                membersLoaded = true
            }
        )

        repository.getUsersLocations { result ->
            locations = result
            locationsLoaded = true
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            freshnessTick++
        }
    }

    val isLoading =
        !groupLoaded ||
                !membersLoaded ||
                !locationsLoaded

    val visibleLocations = remember(
        group,
        members,
        locations,
        groupSharingPermissions,
        currentUid
    ){
        val currentGroup = group
            ?: return@remember emptyList()

        val groupMemberIds =
            currentGroup.members.keys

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

            if (!canShowLocation) {
                return@mapNotNull null
            }

            GroupMapLocation(
                member = member,
                location = location
            )
        }
    }

    val cameraState = rememberCameraState()

    LaunchedEffect(visibleLocations) {

        if (visibleLocations.isNotEmpty()) {

            val latitude =
                visibleLocations
                    .map { it.location.latitude }
                    .average()

            val longitude =
                visibleLocations
                    .map { it.location.longitude }
                    .average()

            cameraState.animateTo(
                CameraPosition(
                    target = Position(
                        longitude,
                        latitude
                    ),
                    zoom = if (visibleLocations.size == 1) {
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
            .background(GlimpseTheme.colors.surface)
    ) {

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        ) {

            for (item in visibleLocations) {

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

                val dot = Freshness.of(nowMs - item.location.timestamp).dotColor()
                val ring = GlimpseTheme.colors.surface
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
                    .background(GlimpseTheme.colors.surface),
                contentAlignment = Alignment.Center
            ) {

                IconButton(
                    onClick = onBack
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = GlimpseTheme.colors.textPrimary
                    )
                }
            }

            Spacer(
                modifier = Modifier.size(12.dp)
            )

            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(16.dp)
                    )
                    .background(GlimpseTheme.colors.surface)
                    .padding(
                        horizontal = 16.dp,
                        vertical = 10.dp
                    )
            ) {

                Text(
                    text = group?.name ?: "Group Map",
                    style = MaterialTheme.typography.titleMedium,
                    color = GlimpseTheme.colors.textPrimary
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 16.dp,
                    bottom = 180.dp
                )
                .size(50.dp)
                .clip(CircleShape)
                .background(GlimpseTheme.colors.surface),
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

        if (isLoading) {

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
                    .background(GlimpseTheme.colors.surface)
            ) {
                ErrorState(message = err, onRetry = { attempt++ })
            }
        }
        if (!isLoading && loadError == null && visibleLocations.isEmpty()) {

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(
                        RoundedCornerShape(24.dp)
                    )
                    .background(GlimpseTheme.colors.surface)
                    .padding(20.dp)
            ) {

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Icon(
                        imageVector = Icons.Rounded.LocationOff,
                        contentDescription = null,
                        tint = GlimpseTheme.colors.textSecondary,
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
                        color = GlimpseTheme.colors.textSecondary
                    )
                }
            }
        }

        if (selectedMember != null) {
            MemberLocationSheet(
                member = selectedMember!!.member,
                location = selectedMember!!.location,
                permissions = selectedMemberPermission ?: SharingPermissions(
                    location = false,
                    profile=true,
                    locationHistory = false
                ),
                placeName = selectedMemberPlaceName,
                onDismiss = {
                    selectedMember = null
                },
                onViewProfile = {
                    onViewMemberProfile(selectedMember!!.member)
                },
            )
        }

        if (!isLoading && loadError == null && visibleLocations.isNotEmpty()) {

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clip(
                        RoundedCornerShape(24.dp)
                    )
                    .background(GlimpseTheme.colors.surface)
                    .padding(16.dp)
            ) {

                Text(
                    text = "${visibleLocations.size} sharing location",
                    style = MaterialTheme.typography.titleMedium,
                    color = GlimpseTheme.colors.textPrimary
                )

                Spacer(
                    modifier = Modifier.height(10.dp)
                )

                visibleLocations.forEach { item ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clickable {
                                selectedMember = item
                                selectedMemberPermission =
                                    groupSharingPermissions[item.member.uid]

                                selectedMemberPlaceName = null

                                LocationPlaceUtils.getPlaceName(
                                    context = context,
                                    latitude = item.location.latitude,
                                    longitude = item.location.longitude
                                ) { placeName ->
                                    selectedMemberPlaceName = placeName
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        FreshnessDot(
                            Freshness.of(nowMs - item.location.timestamp)
                        )

                        Spacer(
                            modifier = Modifier.size(10.dp)
                        )

                        Column {
                            Text(
                                text = item.member.name.ifBlank {
                                    "Unknown"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )

                            Text(
                                text = Freshness.label(nowMs - item.location.timestamp),
                                style = MaterialTheme.typography.bodySmall,
                                color = GlimpseTheme.colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}