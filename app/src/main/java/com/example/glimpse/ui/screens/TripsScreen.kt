package com.example.glimpse.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import com.example.glimpse.domain.TripStats
import com.example.glimpse.trips.SavedTrip
import com.example.glimpse.trips.TripsViewModel

private fun km(meters: Double) = String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)
private fun kmh(mps: Double) = String.format(Locale.getDefault(), "%.0f km/h", mps * 3.6)
private fun duration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** Private trip recorder. Nothing here is shared with anyone. */
@Composable
fun TripsScreen(navController: NavController) {
    val viewModel: TripsViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val active by viewModel.active.collectAsState()
    val context = LocalContext.current
    val c = GlimpseTheme.colors
    var deleting by remember { mutableStateOf<SavedTrip?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    GlimpseScaffold(title = "My trips", onBack = { navController.popBackStack() }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                val a: TripStats? = active
                GlimpseCard {
                    if (a == null) {
                        Text("No trip in progress", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Trip stats stay private on your account. Starting a trip does not share your location with anyone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        GlimpseButton(
                            text = "Start trip",
                            leadingIcon = Icons.Rounded.Route,
                            onClick = { viewModel.start(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        GlimpseChip("Recording", tone = GlimpseTone.Success)
                        Spacer(Modifier.height(8.dp))
                        Text("${km(a.distanceMeters)}  ·  ${duration(a.durationMs)}", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                        Text(
                            "Average ${kmh(a.averageSpeedMps)}  ·  Top ${kmh(a.topSpeedMps)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        GlimpseButton(
                            text = "Stop and save",
                            onClick = { viewModel.stop(context) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (state.history.isNotEmpty()) {
                item {
                    val recent = state.history.take(7).reversed()
                    val maxDistance = recent.maxOf { it.distanceMeters }.coerceAtLeast(1.0)
                    GlimpseCard {
                        Text("Trip statistics", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text("Recorded trips", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text(km(state.history.sumOf { it.distanceMeters }), style = MaterialTheme.typography.headlineLarge, color = c.accent)
                        Text("Total saved distance", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            recent.forEach { trip ->
                                Box(Modifier.weight(1f).height((8 + 80 * (trip.distanceMeters / maxDistance).coerceIn(0.0, 1.0)).dp)
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(c.accent))
                            }
                        }
                        Text("Distance of last " + recent.size + " saved trips", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text("${state.history.size} trips · ${duration(state.history.sumOf { it.durationMs })}", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    }
                }
            }
            item { SectionHeader("History") }
            when {
                state.loading && state.history.isEmpty() -> item { SkeletonList(count = 3) }
                state.history.isEmpty() -> item {
                    Text(
                        "Saved trips will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
            items(state.history, key = { it.id }) { trip ->
                GlimpseCard {
                    GlimpseListRow(
                        title = "${km(trip.distanceMeters)}  ·  ${duration(trip.durationMs)}",
                        subtitle = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(trip.startedAt)) +
                            "\nAvg ${kmh(trip.averageSpeedMps)}  ·  Top ${kmh(trip.topSpeedMps)}",
                        leading = { GlimpseIconBadge(Icons.Rounded.Route) },
                        trailing = {
                            GlimpseButton(text = "Delete", style = GlimpseButtonStyle.Text, onClick = { deleting = trip })
                        }
                    )
                }
            }
        }
    }

    deleting?.let { trip ->
        GlimpseConfirmDialog(
            title = "Delete this trip?",
            message = "It is removed from your account and cannot be restored.",
            confirmText = "Delete",
            destructive = true,
            onDismiss = { deleting = null },
            onConfirm = { viewModel.delete(trip.id); deleting = null }
        )
    }
}
