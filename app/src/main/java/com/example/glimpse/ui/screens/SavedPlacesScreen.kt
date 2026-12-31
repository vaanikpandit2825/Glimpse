package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.BuildConfig
import com.example.glimpse.ui.designsystem.GlimpseConfirmDialog
import androidx.compose.ui.text.style.TextOverflow
import com.example.glimpse.model.SavedPlace
import com.example.glimpse.places.SavedPlaceViewModel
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GlimpseNavy: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val GlimpseBlueLight: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)
private val GlimpseTextGray: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val GlimpseBackground: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val GlimpseDelete: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.safety else Color(0xFFD94B4B)
private val GlimpseDeleteBackground: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.safetySoft else Color(0xFFFFF1F1)
private val GlimpseBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairlineStrong else Color(0xFFE2EAF1)

private val GlimpseSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White
private val GlimpseOnBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.onAccent else Color.White

private val GlimpseDarkButton: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF101E2B)
private val GlimpseDeleteBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairlineStrong else Color(0xFFF5D4D4)

@Composable
fun SavedPlacesScreen(
    onBack: () -> Unit = {},
    onAddPlace: () -> Unit = {},
    onEditPlace: (SavedPlace) -> Unit = {}
) {
    val viewModel: SavedPlaceViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val cameraState = rememberCameraState()

    var places by remember { mutableStateOf<List<SavedPlace>>(emptyList()) }
    var selectedPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<SavedPlace?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val c = GlimpseTheme.colors
    val selectedMarkerColor = GlimpseBlue
    val unselectedMarkerColor = GlimpseSurface

    fun loadPlaces() {
        isLoading = true
        errorMessage = null

        viewModel.getSavedPlaces(
            onResult = { result ->
                places = result
                selectedPlace = result.firstOrNull()
                isLoading = false
            },
            onFailure = { exception ->
                Log.e("GLIMPSE_SAVED_PLACES", "Failed to load saved places", exception)
                errorMessage = exception.message ?: "Couldn't load your places"
                isLoading = false
            }
        )
    }

    fun deletePlace(place: SavedPlace) {
        if (deleting) return
        deleting = true
        errorMessage = null
        viewModel.deleteSavedPlace(
            placeId = place.id,
            onSuccess = {
                deleting = false
                val updated = places.filterNot { it.id == place.id }
                places = updated

                selectedPlace = if (selectedPlace?.id == place.id) {
                    updated.firstOrNull()
                } else {
                    selectedPlace
                }
            },
            onFailure = { exception ->
                deleting = false
                Log.e("GLIMPSE_SAVED_PLACES", "Failed to delete place", exception)
                errorMessage = exception.message ?: "Couldn't delete that place"
            }
        )
    }

    LaunchedEffect(Unit) {
        loadPlaces()
    }

    LaunchedEffect(selectedPlace) {
        val place = selectedPlace ?: return@LaunchedEffect

        cameraState.animateTo(
            CameraPosition(
                target = Position(
                    longitude = place.longtitude,
                    latitude = place.latitude
                ),
                zoom = 15.5
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
    ) {

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        ) {

            places.forEach { place ->
                val isSelected = place.id == selectedPlace?.id

                val placeSource = rememberGeoJsonSource(
                    data = GeoJsonData.Features(
                        Point(
                            Position(
                                longitude = place.longtitude,
                                latitude = place.latitude
                            )
                        )
                    )
                )

                CircleLayer(
                    id = "saved-place-${place.id}",
                    source = placeSource,
                    color = const(if (isSelected) selectedMarkerColor else unselectedMarkerColor)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .then(
                    if (c.isDark) Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surface.copy(alpha = 0.96f))
                    else Modifier
                )
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 6.dp
                )
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "GLIMPSE",
                        color = GlimpseNavy,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "Your Places",
                        color = GlimpseNavy,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.2).sp
                    )

                    Spacer(modifier = Modifier.height(5.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isLoading) "Loading…" else if (errorMessage != null) "Unavailable" else "${places.size} saved",
                            color = GlimpseTextGray,
                            fontSize = 15.sp
                        )

                        val selected = selectedPlace
                        if (selected != null) {
                            Text(
                                text = "  •  ",
                                color = GlimpseTextGray,
                                fontSize = 14.sp
                            )

                            Text(
                                text = "${selected.name} selected",
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = GlimpseBlue,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(GlimpseSurface)
                        .border(width = 1.dp, color = GlimpseSurface, shape = CircleShape)
                        .shadow(elevation = 5.dp, shape = CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Back",
                        tint = GlimpseNavy
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(50.dp))
                    .background(GlimpseSurface)
                    .border(width = 1.dp, color = GlimpseBorder, shape = RoundedCornerShape(50.dp))
                    .clickable(onClick = onAddPlace)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(GlimpseBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = GlimpseOnBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(9.dp))

                Text(
                    text = "Save a place",
                    color = GlimpseNavy,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (places.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(places, key = { it.id }) { place ->
                        PlaceChip(
                            place = place,
                            selected = place.id == selectedPlace?.id,
                            onClick = { selectedPlace = place }
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = {
                val place = selectedPlace
                if (place != null) {
                    scope.launch {
                        cameraState.animateTo(
                            CameraPosition(
                                target = Position(
                                    longitude = place.longtitude,
                                    latitude = place.latitude
                                ),
                                zoom = 16.0
                            )
                        )
                    }
                }
            },
            enabled = selectedPlace != null && !isLoading,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp, bottom = 260.dp)
                .size(46.dp)
                .clip(CircleShape)
                .background(GlimpseSurface)
                .shadow(elevation = 4.dp, shape = CircleShape)
        ) {
            Icon(
                imageVector = Icons.Outlined.MyLocation,
                contentDescription = "Recenter",
                tint = GlimpseNavy,
                modifier = Modifier.size(20.dp)
            )
        }

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = GlimpseBlue)
                }
            }

            errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(GlimpseSurface)
                        .shadow(elevation = 14.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Something went wrong",
                        color = GlimpseNavy,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = errorMessage ?: "",
                        color = GlimpseTextGray,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(GlimpseDarkButton)
                            .clickable { loadPlaces() }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Try again",
                            color = GlimpseOnBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            places.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(GlimpseSurface)
                        .shadow(elevation = 14.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No saved places yet",
                        color = GlimpseNavy,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Save Home, College or Work to use arrival alerts, Safe Journey and meet-ups.",
                        color = GlimpseTextGray,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(GlimpseBlue)
                            .clickable(onClick = onAddPlace)
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Save a place",
                            color = GlimpseOnBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            else -> {
                val selected = selectedPlace
                if (selected != null) {
                    SavedPlaceBottomSheet(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        place = selected,
                        onEdit = { onEditPlace(selected) },
                        onDelete = { confirmDelete = selected },
                        deleting = deleting
                    )
                }
            }
        }

        confirmDelete?.let { place ->
            GlimpseConfirmDialog(
                title = "Delete ${place.name.ifBlank { "this place" }}?",
                message = "Alerts, journeys and meet-ups that use it will stop working until you save it again.",
                confirmText = "Delete",
                destructive = true,
                onDismiss = { confirmDelete = null },
                onConfirm = {
                    confirmDelete = null
                    deletePlace(place)
                }
            )
        }
    }
}

@Composable
private fun PlaceChip(
    place: SavedPlace,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (selected) GlimpseBlue else GlimpseSurface)
            .border(
                width = 1.dp,
                color = if (selected) GlimpseBlue else GlimpseBorder,
                shape = RoundedCornerShape(50.dp)
            )
            .shadow(elevation = if (selected) 4.dp else 2.dp, shape = RoundedCornerShape(50.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = iconForType(place.type),
            contentDescription = null,
            tint = if (selected) GlimpseOnBlue else GlimpseNavy,
            modifier = Modifier.size(16.dp)
        )

        Spacer(modifier = Modifier.width(7.dp))

        Text(
            text = place.name,
            color = if (selected) GlimpseOnBlue else GlimpseNavy,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SavedPlaceBottomSheet(
    modifier: Modifier = Modifier,
    place: SavedPlace,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    deleting: Boolean
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(GlimpseSurface)
            .shadow(elevation = 14.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 20.dp)
    ) {

        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(42.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(GlimpseBorder)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(GlimpseBlueLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForType(place.type),
                    contentDescription = null,
                    tint = GlimpseBlue,
                    modifier = Modifier.size(27.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    color = GlimpseNavy,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                )

                Text(
                    text = place.type.replaceFirstChar { it.uppercase() },
                    color = GlimpseTextGray,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PlaceInfo(title = "Radius", value = "${place.radius.toInt()} m")
            PlaceInfo(title = "Type", value = place.type.replaceFirstChar { it.uppercase() })
            PlaceInfo(title = "Saved", value = formatSavedDate(place.createdAt))
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(GlimpseDarkButton)
                    .clickable(enabled = !deleting, onClick = onEdit),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = GlimpseOnBlue,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "Edit place",
                    color = GlimpseOnBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier
                    .weight(0.75f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(GlimpseDeleteBackground)
                    .border(width = 1.dp, color = GlimpseDeleteBorder, shape = RoundedCornerShape(13.dp))
                    .clickable(enabled = !deleting, onClick = onDelete),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = GlimpseDelete,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(7.dp))

                Text(
                    text = if (deleting) "Deleting…" else "Delete",
                    color = GlimpseDelete,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun PlaceInfo(title: String, value: String) {
    Column {
        Text(text = title, color = GlimpseTextGray, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = value, color = GlimpseNavy, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

private fun iconForType(type: String): ImageVector {
    return when (type.lowercase(Locale.ROOT)) {
        "home" -> Icons.Outlined.Home
        "work" -> Icons.Outlined.Work
        "college", "school", "university" -> Icons.Outlined.School
        "gym" -> Icons.Outlined.People
        else -> Icons.Outlined.Place
    }
}

private fun formatSavedDate(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    val formatter = SimpleDateFormat("MMM d", Locale.getDefault())
    return formatter.format(Date(timestamp))
}
