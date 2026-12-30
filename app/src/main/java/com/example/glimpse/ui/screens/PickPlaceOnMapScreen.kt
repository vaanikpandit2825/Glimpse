package com.example.glimpse.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.BuildConfig
import com.example.glimpse.ui.theme.GlimpseTheme
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.rememberCameraState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position
import java.util.Locale

@Composable
fun PickPlaceOnMapScreen(
    latitude: Double?,
    longitude: Double?,
    onBack: () -> Unit = {},
    onLocationSelected: (latitude: Double, longtitude: Double) -> Unit = { _, _ -> }
) {
    val c = GlimpseTheme.colors
    val primary = if (c.isDark) c.accent else Color(0xFF0077BE)
    val surface = if (c.isDark) c.surface else Color.White
    val textColor = if (c.isDark) c.textPrimary else Color(0xFF14202B)
    val cameraState = rememberCameraState()
    var selectedLatitude by remember { mutableStateOf<Double?>(null) }
    var selectedLongitude by remember { mutableStateOf<Double?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var movedManually by remember { mutableStateOf(false) }
    val hasInitialLocation = latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

    LaunchedEffect(cameraState, latitude, longitude) {
        cameraReady = false

        if (!movedManually) {
            val start = if (hasInitialLocation && latitude != null && longitude != null) {
                CameraPosition(
                    target = Position(longitude = longitude, latitude = latitude),
                    zoom = 15.0
                )
            } else {
                CameraPosition(
                    target = Position(longitude = 0.0, latitude = 0.0),
                    zoom = 2.0
                )
            }
            cameraState.animateTo(start)
        }

        val startTarget = cameraState.position.target
        cameraReady = true

        if (hasInitialLocation || movedManually) {
            selectedLatitude = startTarget.latitude
            selectedLongitude = startTarget.longitude
        } else {
            selectedLatitude = null
            selectedLongitude = null
        }

        snapshotFlow { cameraState.position.target }.collect { target ->
            if (target.latitude != startTarget.latitude || target.longitude != startTarget.longitude) {
                movedManually = true
            }

            if (hasInitialLocation || movedManually) {
                selectedLatitude = target.latitude
                selectedLongitude = target.longitude
            }
        }
    }

    val canSelect = cameraReady &&
            selectedLatitude?.let { it.isFinite() && it in -90.0..90.0 } == true &&
            selectedLongitude?.let { it.isFinite() && it in -180.0..180.0 } == true

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (c.isDark) c.canvas else Color(0xFFFAFBFD))
    ) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            baseStyle = BaseStyle.Uri(
                "https://api.maptiler.com/maps/01a06f93-3199-72ed-900a-c45024b0e205/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
            ),
            cameraState = cameraState
        )

        Surface(
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 18.dp, start = 16.dp, end = 16.dp)
                .size(48.dp),
            shape = CircleShape,
            color = surface,
            shadowElevation = 5.dp
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = textColor
                )
            }
        }

        if (cameraReady) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = CircleShape,
                color = surface,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier.size(52.dp).clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = "Selected location",
                        tint = primary,
                        modifier = Modifier.offset(y = (-10).dp).size(28.dp)
                    )

                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(primary)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = surface,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = when {
                        !cameraReady -> "Preparing map..."
                        canSelect -> String.format(Locale.US, "%.5f, %.5f", selectedLatitude, selectedLongitude)
                        else -> "Move the map to choose your location"
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    color = if (c.isDark) c.textSecondary else Color(0xFF718096)
                )

                Button(
                    onClick = {
                        if (canSelect) {
                            val target = cameraState.position.target
                            if (
                                target.latitude.isFinite() && target.longitude.isFinite() &&
                                target.latitude in -90.0..90.0 && target.longitude in -180.0..180.0
                            ) {
                                onLocationSelected(target.latitude, target.longitude)
                            }
                        }
                    },
                    enabled = canSelect,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = if (c.isDark) c.onAccent else Color.White
                    )
                ) {
                    Text("Use this location")
                }
            }
        }
    }
}
