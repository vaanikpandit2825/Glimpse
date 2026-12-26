package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.BuildConfig
import com.example.glimpse.places.PlaceSearchResult
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseIconBadge
import com.example.glimpse.ui.theme.GlimpseTheme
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

@Composable
fun ConfirmPlaceScreen(
    place: PlaceSearchResult,
    onBack: () -> Unit = {},
    onUseLocation: (PlaceSearchResult) -> Unit = {},
    onAdjustPin: () -> Unit = {}
) {
    val c = GlimpseTheme.colors
    val scope = rememberCoroutineScope()
    val cameraState = rememberCameraState()
    val placeSource = rememberGeoJsonSource(
        data = GeoJsonData.Features(Point(Position(longitude = place.longitude, latitude = place.latitude)))
    )
    val accent = c.accent
    val surface = c.surface

    LaunchedEffect(place) {
        cameraState.animateTo(
            CameraPosition(target = Position(longitude = place.longitude, latitude = place.latitude), zoom = 15.5)
        )
    }

    Box(Modifier.fillMaxSize()) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        ) {
            CircleLayer(
                id = "selected-place-halo",
                source = placeSource,
                radius = const(16.dp),
                color = const(accent),
                opacity = const(0.22f)
            )
            CircleLayer(
                id = "selected-place",
                source = placeSource,
                radius = const(7.dp),
                color = const(accent),
                strokeColor = const(surface),
                strokeWidth = const(2.dp)
            )
        }

        Surface(
            modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 12.dp).size(48.dp),
            shape = CircleShape,
            color = c.surface,
            shadowElevation = 4.dp
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(48.dp),
            shape = CircleShape,
            color = c.surface,
            shadowElevation = 4.dp
        ) {
            IconButton(onClick = {
                scope.launch {
                    cameraState.animateTo(
                        CameraPosition(target = Position(longitude = place.longitude, latitude = place.latitude), zoom = 16.0)
                    )
                }
            }) {
                Icon(Icons.Rounded.GpsFixed, contentDescription = "Re-centre on this place", tint = c.textPrimary)
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp), bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp)),
            color = c.canvas,
            shadowElevation = 12.dp
        ) {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlimpseIconBadge(icon = Icons.Rounded.LocationOn)
                    Column(Modifier.weight(1f)) {
                        Text(place.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, maxLines = 2)
                        if (place.address.isNotBlank()) {
                            Text(place.address, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2)
                        }
                    }
                }
                GlimpseButton(
                    text = "Use this location",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onUseLocation(place) }
                )
                GlimpseButton(
                    text = "Adjust pin on map",
                    modifier = Modifier.fillMaxWidth(),
                    style = GlimpseButtonStyle.Secondary,
                    onClick = onAdjustPin
                )
            }
        }
    }
}
