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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import com.example.glimpse.journey.JourneyViewModel
import java.text.DateFormat
import java.util.Date

private fun statusLabel(s: String) = when (s) {
    "active" -> "In progress"
    "arrived" -> "Arrived safely"
    "overdue" -> "Overdue"
    "cancelled" -> "Cancelled"
    else -> s
}

@Composable
fun JourneyScreen(navController: NavController) {
    val vm: JourneyViewModel = viewModel()
    val state by vm.state.collectAsState()
    val active by vm.active.collectAsState()
    val context = LocalContext.current
    val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT)

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.consumeMessage()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Safe Journey", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))

        val a = active
        if (a != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Heading to ${a.destinationName}", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Text("Expected by ${timeFmt.format(Date(a.expectedBy))}", fontSize = 14.sp)
                    if (a.overdueReported) {
                        Text(
                            "You are past your expected time. Your contacts have been told.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Your contacts are told when you arrive, or if you have not arrived by the deadline. " +
                            "Arrival is detected from your phone's location, so keep GLIMPSE allowed to run.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { vm.arrivedManually(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text("I have arrived safely")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { vm.cancel(context) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel journey")
                    }
                }
            }
        } else {
            Text("Destination", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (state.places.isEmpty()) {
                Text("Save a place (Home, College, Work…) first, then choose it here.", fontSize = 13.sp)
            }
            state.places.forEach { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = state.selectedPlaceId == p.id, onClick = { vm.selectPlace(p.id) })
                    Text(p.name, fontSize = 15.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("I expect to arrive within", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 90).forEach { m ->
                    FilterChip(selected = state.minutes == m, onClick = { vm.setMinutes(m) }, label = { Text("$m min") })
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Tell these people (up to 10)", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (state.contacts.isEmpty()) Text("You have no connections yet.", fontSize = 13.sp)
            state.contacts.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = c.senderUid in state.selectedContacts,
                        onCheckedChange = { vm.toggleContact(c.senderUid) }
                    )
                    Text(c.name.ifBlank { "GLIMPSE user" }, fontSize = 15.sp)
                }
            }

            if (state.invisible) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Invisible Mode is on. Your live location stays hidden, but the people you pick here will still get journey updates.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.start(context) }, enabled = !state.starting, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.starting) "Starting…" else "Start journey")
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("Recent journeys", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        if (state.history.isEmpty()) Text("Your journeys will be listed here.", fontSize = 13.sp)
        state.history.forEach { h ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(h.destinationName, fontSize = 15.sp)
                    Text(
                        "${statusLabel(h.status)} · " +
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(h.startedAt)),
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
