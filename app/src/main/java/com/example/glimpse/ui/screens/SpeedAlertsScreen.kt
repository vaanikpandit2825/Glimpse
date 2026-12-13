package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.alerts.SpeedAlertsViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun SpeedAlertsScreen(navController: NavController) {
    val vm: SpeedAlertsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var enabled by remember { mutableStateOf(SharingPreferences.isSpeedAlertsEnabled(context)) }
    var limit by remember { mutableIntStateOf(SharingPreferences.speedLimitKmh(context)) }
    var notifyContacts by remember { mutableStateOf(SharingPreferences.isSpeedNotifyContacts(context)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Speed alerts", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Alert me when I go too fast", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Off by default.", fontSize = 12.sp)
                    }
                    Switch(checked = enabled, onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            android.widget.Toast.makeText(context, "Allow location access first", android.widget.Toast.LENGTH_LONG).show()
                        } else {
                            enabled = on
                            SharingPreferences.setSpeedAlertsEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    })
                }
                Spacer(Modifier.height(10.dp))
                Text("Limit", fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 80, 100, 120).forEach { kmh ->
                        FilterChip(
                            selected = limit == kmh,
                            onClick = { limit = kmh; SharingPreferences.setSpeedLimitKmh(context, kmh) },
                            label = { Text("$kmh") }
                        )
                    }
                }
                Text("km/h. The alert needs about 10 seconds above the limit with a good GPS signal, so a single bad reading does not trigger it.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Also tell my connections", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Only people who can already see your location.", fontSize = 12.sp)
                    }
                    Switch(checked = notifyContacts, onCheckedChange = {
                        notifyContacts = it
                        SharingPreferences.setSpeedNotifyContacts(context, it)
                    })
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Off by default. Never sent to blocked people, and nothing is sent while Invisible Mode is on. At most one alert every 5 minutes.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("History", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        when {
            state.failed -> Text("Could not load your alerts. Check your connection.", fontSize = 13.sp)
            !state.loading && state.items.isEmpty() -> Text("No speed alerts yet.", fontSize = 13.sp)
        }
        state.items.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("${Math.round(item.speedKmh)} km/h (limit ${item.limitKmh})", fontSize = 15.sp)
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.timestamp)),
                        fontSize = 12.sp
                    )
                }
            }
        }
        if (state.canLoadMore) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { vm.loadMore() }, modifier = Modifier.fillMaxWidth()) { Text("Load older") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
