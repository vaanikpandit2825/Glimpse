package com.example.glimpse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.domain.TripStats
import com.example.glimpse.trips.SavedTrip
import com.example.glimpse.trips.TripsViewModel
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun km(meters: Double) = String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)
private fun kmh(mps: Double) = String.format(Locale.getDefault(), "%.0f km/h", mps * 3.6)
private fun duration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

@Composable
fun TripsScreen(navController: NavController) {
    val viewModel: TripsViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val active by viewModel.active.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("My trips", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                val a: TripStats? = active
                if (a == null) {
                    Text("No trip in progress", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "Trip stats stay private on your account. Starting a trip does not share your location with anyone.",
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { viewModel.start(context) }) { Text("Start trip") }
                } else {
                    Text("Trip in progress", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text("${km(a.distanceMeters)}  ·  ${duration(a.durationMs)}", fontSize = 20.sp)
                    Text("Average ${kmh(a.averageSpeedMps)}  ·  Top ${kmh(a.topSpeedMps)}", fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { viewModel.stop(context) }) { Text("Stop and save") }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("History", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))

        if (!state.loading && state.history.isEmpty()) {
            Text("Saved trips will appear here.", fontSize = 13.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.history, key = { it.id }) { trip -> TripRow(trip) { viewModel.delete(trip.id) } }
        }
    }
}

@Composable
private fun TripRow(trip: SavedTrip, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(trip.startedAt)),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("${km(trip.distanceMeters)}  ·  ${duration(trip.durationMs)}", fontSize = 16.sp)
                Text("Avg ${kmh(trip.averageSpeedMps)}  ·  Top ${kmh(trip.topSpeedMps)}", fontSize = 12.sp)
            }
            TextButton(onClick = onDelete) { Text("Delete") }
        }
    }
}
