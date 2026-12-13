package com.example.glimpse.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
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
import androidx.compose.material3.OutlinedTextField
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
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.domain.GeoMath
import com.example.glimpse.meetups.MeetupsViewModel
import java.text.DateFormat
import java.util.Date

@SuppressLint("MissingPermission")
private fun lastKnown(context: Context): android.location.Location? {
    if (!LocationSharingService.hasPermission(context)) return null
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (e: Exception) {
        null
    }
}

private fun distanceText(meters: Double) =
    if (meters < 1000) "${Math.round(meters)} m away" else "%.1f km away".format(meters / 1000)

@Composable
fun MeetupsScreen(navController: NavController) {
    val vm: MeetupsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }
    val here = lastKnown(context)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Meet-ups", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))

        Text("Your meet-ups", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        when {
            state.loading -> Text("Loading…", fontSize = 13.sp)
            state.meetups.isEmpty() -> Text("No meet-ups yet. Create one below.", fontSize = 13.sp)
        }
        state.meetups.forEach { m ->
            val mine = m.createdBy == state.myUid
            val myAnswer = m.participants[state.myUid]
            val cancelled = m.status == "cancelled"
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(m.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.startsAt)) +
                            if (cancelled) " · cancelled" else "",
                        fontSize = 13.sp
                    )
                    if (!cancelled && here != null) {
                        Text(
                            distanceText(GeoMath.distanceMeters(here.latitude, here.longitude, m.lat, m.lng)) +
                                " (straight line, from your last known position)",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    m.participants.forEach { (uid, answer) ->
                        val who = if (uid == state.myUid) "You" else vm.nameOf(uid)
                        Text("$who: $answer", fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!cancelled && !mine && myAnswer != null) {
                            Button(onClick = { vm.respond(m.id, "going") }, enabled = myAnswer != "going") { Text("Going") }
                            OutlinedButton(onClick = { vm.respond(m.id, "declined") }, enabled = myAnswer != "declined") { Text("Can't go") }
                        }
                        if (!cancelled && mine) {
                            OutlinedButton(onClick = { vm.cancel(m.id) }) { Text("Cancel meet-up") }
                        }
                        if (cancelled || !mine) {
                            OutlinedButton(onClick = { vm.leave(m.id) }) { Text("Remove from list") }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("New meet-up", fontSize = 16.sp, fontWeight = FontWeight.Medium)
        OutlinedTextField(
            value = state.title, onValueChange = vm::setTitle, label = { Text("Name") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text("Meeting point (one of your saved places)", fontSize = 14.sp)
        if (state.places.isEmpty()) Text("Save a place first, then choose it here.", fontSize = 13.sp)
        state.places.forEach { p ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = state.selectedPlaceId == p.id, onClick = { vm.selectPlace(p.id) })
                Text(p.name, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Starts in", fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to "30 min", 60 to "1 h", 180 to "3 h", 1440 to "Tomorrow").forEach { (m, label) ->
                FilterChip(selected = state.startInMinutes == m, onClick = { vm.setStart(m) }, label = { Text(label) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Invite (up to 10)", fontSize = 14.sp)
        if (state.contacts.isEmpty()) Text("You have no connections yet.", fontSize = 13.sp)
        state.contacts.forEach { c ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = c.senderUid in state.selectedContacts, onCheckedChange = { vm.toggleContact(c.senderUid) })
                Text(c.name.ifBlank { "GLIMPSE user" }, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { vm.create() }, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.saving) "Creating…" else "Create meet-up")
        }
        Spacer(Modifier.height(24.dp))
    }
}
