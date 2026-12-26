package com.example.glimpse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.glimpse.BuildConfig
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.SkeletonBox
import com.example.glimpse.ui.theme.GlimpseTheme
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position
import java.util.Locale

/**
 * Choose a point by dragging the map under a fixed pin. The pin's tip sits exactly on the map
 * centre, which is the coordinate that is returned.
 */
@Composable
fun PickPlaceOnMapScreen(
    latitude: Double?,
    longitude: Double?,
    onBack: () -> Unit = {},
    onLocationSelected: (latitude: Double, longtitude: Double) -> Unit = { _, _ -> }
) {
    val c = GlimpseTheme.colors
    val cameraState = rememberCameraState()
    var selectedLatitude by remember { mutableStateOf(latitude) }
    var selectedLongitude by remember { mutableStateOf(longitude) }

    LaunchedEffect(cameraState) {
        snapshotFlow { cameraState.position }
            .collect { position ->
                selectedLatitude = position.target.latitude
                selectedLongitude = position.target.longitude
            }
    }

    LaunchedEffect(latitude, longitude) {
        if (latitude != null && longitude != null) {
            cameraState.animateTo(
                CameraPosition(target = Position(longitude = longitude, latitude = latitude), zoom = 16.0)
            )
        }
    }

    val ready = latitude != null && longitude != null

    Box(Modifier.fillMaxSize().background(c.canvas)) {
        if (ready) {
            MaplibreMap(
                modifier = Modifier.fillMaxSize(),
                baseStyle = BaseStyle.Uri(
                    "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
                ),
                cameraState = cameraState
            )
            // Pin: the icon's tip is lifted by half its height so the tip lands on the centre.
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = "Selected location",
                tint = c.accent,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-22).dp)
                    .size(44.dp)
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(c.accent.copy(alpha = 0.35f))
            )
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SkeletonBox(width = 160.dp, height = 14.dp)
                Text(
                    "Getting your location…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
            }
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
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = c.surface,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Move the map to place the pin", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    text = if (selectedLatitude != null && selectedLongitude != null)
                        String.format(Locale.US, "%.5f, %.5f", selectedLatitude, selectedLongitude)
                    else "Waiting for a location fix",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                GlimpseButton(
                    text = "Use this location",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = ready && selectedLatitude != null && selectedLongitude != null,
                    onClick = {
                        val la = selectedLatitude
                        val lo = selectedLongitude
                        if (la != null && lo != null) onLocationSelected(la, lo)
                    }
                )
            }
        }
    }
}
