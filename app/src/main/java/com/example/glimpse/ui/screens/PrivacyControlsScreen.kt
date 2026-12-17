package com.example.glimpse.ui.screens

import com.example.glimpse.firebase.ServerClock
import android.widget.Toast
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.privacy.PrivacyViewModel
import kotlinx.coroutines.delay

@Composable
fun PrivacyControlsScreen(navController: NavController) {
    val viewModel: PrivacyViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val appContext = LocalContext.current
    var quietOn by remember { mutableStateOf(com.example.glimpse.Location.SharingPreferences.isQuietHoursEnabled(appContext)) }
    var quietStart by remember { mutableStateOf(com.example.glimpse.Location.SharingPreferences.quietStartMinute(appContext)) }
    var quietEnd by remember { mutableStateOf(com.example.glimpse.Location.SharingPreferences.quietEndMinute(appContext)) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reportReason by remember { mutableStateOf("Spam") }
    val context = LocalContext.current

    // Ticks once a minute so the "stops in …" label stays current.
    val nowState = remember { mutableLongStateOf(ServerClock.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowState.longValue = ServerClock.now()
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    val until = state.shareUntil
    val remainingMin = until?.let { ((it - nowState.longValue) / 60_000).coerceAtLeast(0) }
    val timerActive = until != null && remainingMin != null && until > nowState.longValue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Privacy controls", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Invisible Mode", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (state.invisible) "Nobody can see your location right now."
                            else "Your connections can see your location according to their permissions.",
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = state.invisible,
                        enabled = !state.busy,
                        onCheckedChange = { viewModel.setInvisible(it) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "When on, GLIMPSE stops sending your location and deletes your last known position. " +
                        "Your connections will not see where you are, and they will not know whether you are hiding, offline or out of battery. " +
                        "Safe-arrival and place alerts that depend on your location will not fire. " +
                        "If you trigger SOS, your emergency contacts still receive your location.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        var background by remember {
            mutableStateOf(com.example.glimpse.Location.SharingPreferences.isBackgroundSharingEnabled(context))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Keep sharing when app is closed", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Off by default. Applies to this device only.", fontSize = 12.sp)
                    }
                    Switch(
                        checked = background,
                        onCheckedChange = { on ->
                            if (on && !com.example.glimpse.Location.LocationSharingService.hasPermission(context)) {
                                Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                            } else {
                                background = on
                                com.example.glimpse.Location.SharingPreferences.setBackgroundSharingEnabled(context, on)
                                com.example.glimpse.Location.LocationSharingService.syncRunning(context)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "GLIMPSE shows a persistent notification while this is on and uses more battery. " +
                        "If Android stops the app or you restart the phone, sharing pauses until you open GLIMPSE again. " +
                        "Invisible Mode and the auto-stop timer still apply.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        var placeAlerts by remember {
            mutableStateOf(com.example.glimpse.Location.SharingPreferences.isPlaceAlertsEnabled(context))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Arrival and departure alerts", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Tell connections when you reach or leave your saved places.", fontSize = 12.sp)
                    }
                    Switch(
                        checked = placeAlerts,
                        onCheckedChange = { on ->
                            if (on && !com.example.glimpse.Location.LocationSharingService.hasPermission(context)) {
                                Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                            } else {
                                placeAlerts = on
                                com.example.glimpse.Location.SharingPreferences.setPlaceAlertsEnabled(context, on)
                                com.example.glimpse.Location.LocationSharingService.syncRunning(context)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Off by default. Only connections who can already see your location are notified, " +
                        "never blocked people, and nothing is sent while Invisible Mode is on. " +
                        "Alerts need the app to keep running in the background, so GLIMPSE shows a notification while this is on.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Stop sharing automatically", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (timerActive) {
                        val m = remainingMin ?: 0
                        "Sharing stops in ${m / 60}h ${m % 60}m."
                    } else "Sharing continues until you turn it off.",
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 4, 8, 24).forEach { h ->
                        FilterChip(
                            selected = false,
                            enabled = !state.busy,
                            onClick = { viewModel.setAutoStopHours(h) },
                            label = { Text("${h}h") }
                        )
                    }
                }
                if (timerActive) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { viewModel.setAutoStopHours(null) }, enabled = !state.busy) {
                        Text("Cancel timer")
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Text("Quiet hours", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Alerts from your connections arrive silently. SOS and safety check-ins still make a sound.",
                modifier = Modifier.weight(1f), fontSize = 12.sp
            )
            androidx.compose.material3.Switch(checked = quietOn, onCheckedChange = {
                quietOn = it
                com.example.glimpse.Location.SharingPreferences.setQuietHours(appContext, it, quietStart, quietEnd)
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(22 * 60 to 7 * 60, 23 * 60 to 6 * 60, 0 to 8 * 60).forEach { (from, to) ->
                androidx.compose.material3.FilterChip(
                    selected = quietStart == from && quietEnd == to,
                    onClick = {
                        quietStart = from; quietEnd = to
                        com.example.glimpse.Location.SharingPreferences.setQuietHours(appContext, quietOn, from, to)
                    },
                    label = { Text("%02d:00-%02d:00".format(from / 60, to / 60)) }
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        Text("Blocked people", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(
            "A blocked person cannot see your location even if you stay connected.",
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))

        if (state.connections.isEmpty()) {
            Text("You have no connections yet.", fontSize = 13.sp)
        }
        state.connections.forEach { c ->
            val blocked = c.senderUid in state.blocked
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(c.name.ifBlank { "GLIMPSE user" }, modifier = Modifier.weight(1f), fontSize = 15.sp)
                androidx.compose.material3.TextButton(
                    onClick = { reportTarget = c.senderUid to c.name.ifBlank { "this person" } }
                ) { Text("Report") }
                OutlinedButton(
                    enabled = !state.busy,
                    onClick = { viewModel.setBlocked(c.senderUid, !blocked) }
                ) { Text(if (blocked) "Unblock" else "Block") }
            }
        }
        reportTarget?.let { (reportUid, reportName) ->
            val reasons = listOf("Spam", "Harassment", "Fake account", "Unsafe behaviour", "Other")
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { reportTarget = null },
                title = { Text("Report $reportName") },
                text = {
                    Column {
                        Text("Reports are private. The person is not told.", fontSize = 12.sp)
                        reasons.forEach { reason ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.RadioButton(
                                    selected = reportReason == reason,
                                    onClick = { reportReason = reason }
                                )
                                Text(reason, fontSize = 15.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        viewModel.report(reportUid, reportReason)
                        reportTarget = null
                    }) { Text("Send report") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { reportTarget = null }) { Text("Cancel") }
                }
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}
