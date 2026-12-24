package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.BuildConfig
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

// GLIMPSE brand colors (see project design spec)
private val GlimpseNavy: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.textPrimary
private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.accent
private val GlimpseBlueLight: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.surfaceSunken
private val GlimpseTextGray: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.accent
private val GlimpseBackground: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.canvas
private val GlimpseDelete: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.safety
private val GlimpseDeleteBackground: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.canvas
private val GlimpseBorder: Color
    @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.hairline
/**
 * Saved Places screen.
 *
 * All data shown here (markers, counts, selected place details) comes from
 * Firebase via [SavedPlaceViewModel]. Nothing is hardcoded — an account
 * with zero saved places renders the empty state, one place renders one
 * marker/chip, N places render N of them.
 *
 * [onEditPlace] and [onAddPlace] are clean navigation hooks. Neither
 * AddSavedPlaceScreen nor an edit flow exist yet in the project, so this
 * screen does not fake saving/editing — it just calls back out so those
 * flows can be wired up next.
 */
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
        viewModel.deleteSavedPlace(
            placeId = place.id,
            onSuccess = {
                val updated = places.filterNot { it.id == place.id }
                places = updated

                selectedPlace = if (selectedPlace?.id == place.id) {
                    updated.firstOrNull()
                } else {
                    selectedPlace
                }
            },
            onFailure = { exception ->
                Log.e("GLIMPSE_SAVED_PLACES", "Failed to delete place", exception)
                errorMessage = exception.message ?: "Couldn't delete that place"
            }
        )
    }

    LaunchedEffect(Unit) {
        loadPlaces()
    }

    // Keep the camera centered on whichever place is selected.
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
            .background(GlimpseBackground)
    ) {

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        ) {
            // One real marker per saved place, at its actual coordinates.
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
                    color = const(if (isSelected) GlimpseBlue else GlimpseTheme.colors.surface)
                )
            }
        }

        val c = GlimpseTheme.colors
        var confirmDelete by remember { mutableStateOf<SavedPlace?>(null) }

        // Floating header over the map.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = c.surface,
                shadowElevation = 4.dp
            ) {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                }
            }
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                color = c.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.weight(1f)
            ) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    androidx.compose.material3.Text("Your places", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    if (!isLoading && errorMessage == null) {
                        androidx.compose.material3.Text(
                            if (places.size == 1) "1 saved place" else "${places.size} saved places",
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
            }
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = c.accent,
                shadowElevation = 4.dp
            ) {
                androidx.compose.material3.IconButton(onClick = onAddPlace) {
                    androidx.compose.material3.Icon(Icons.Rounded.Add, contentDescription = "Save a place", tint = c.onAccent)
                }
            }
        }

        // Bottom panel: state, place picker and the selected place.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val current = selectedPlace
            when {
                isLoading -> GlimpseCard {
                    SkeletonBox(width = 160.dp, height = 18.dp)
                    Spacer(Modifier.height(10.dp))
                    SkeletonBox(height = 14.dp)
                }
                errorMessage != null -> GlimpseCard {
                    androidx.compose.material3.Text(
                        errorMessage ?: "Couldn't load your places",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary
                    )
                    Spacer(Modifier.height(12.dp))
                    GlimpseButton(text = "Try again", onClick = { loadPlaces() }, modifier = Modifier.fillMaxWidth())
                }
                places.isEmpty() -> GlimpseCard {
                    androidx.compose.material3.Text("No saved places yet", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    androidx.compose.material3.Text(
                        "Save Home, College or Work to use arrival alerts, Safe Journey and meet-ups.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    GlimpseButton(text = "Save a place", leadingIcon = Icons.Rounded.Add, onClick = onAddPlace, modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(places, key = { it.id }) { place ->
                            GlimpseChoicePill(text = place.name.ifBlank { "Place" }, selected = place.id == current?.id) {
                                selectedPlace = place
                            }
                        }
                    }
                    if (current != null) {
                        GlimpseCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GlimpseIconBadge(Icons.Rounded.LocationOn)
                                Column(Modifier.weight(1f)) {
                                    androidx.compose.material3.Text(current.name.ifBlank { "Place" }, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                    androidx.compose.material3.Text(
                                        "Alerts within ${current.radius.toInt()} m",
                                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                }
                                if (current.type.isNotBlank()) GlimpseChip(current.type.replaceFirstChar { it.uppercase() }, tone = GlimpseTone.Accent)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlimpseButton(text = "Edit", style = GlimpseButtonStyle.Tonal, onClick = { onEditPlace(current) }, modifier = Modifier.weight(1f))
                                GlimpseButton(text = "Delete", style = GlimpseButtonStyle.Secondary, onClick = { confirmDelete = current }, modifier = Modifier.weight(1f))
                            }
                        }
                    }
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
                onConfirm = { confirmDelete = null; deletePlace(place) }
            )
        }
    }
}
