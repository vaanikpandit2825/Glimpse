package com.example.glimpse.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.domain.GeoMath
import com.example.glimpse.meetups.MeetupsViewModel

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

/** Meet-ups with people you are connected to. Only the saved place you pick is shared as the meeting point. */
@Composable
fun MeetupsScreen(navController: NavController) {
    val vm: MeetupsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val c = GlimpseTheme.colors
    var creating by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }
    val here = lastKnown(context)

    GlimpseScaffold(
        title = "Meet-ups",
        onBack = { navController.popBackStack() },
        actions = {
            androidx.compose.material3.IconButton(onClick = { creating = !creating }) {
                androidx.compose.material3.Icon(Icons.Rounded.Add, contentDescription = "New meet-up", tint = c.accent)
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)
        ) {
            if (creating || (!state.loading && state.meetups.isEmpty())) {
                SectionHeader("New meet-up")
                GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    GlimpseField(value = state.title, onValueChange = vm::setTitle, label = "Name")
                    Spacer(Modifier.height(16.dp))
                    Text("Meeting point", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    if (state.places.isEmpty()) {
                        Text("Save a place first, then choose it here.", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        Spacer(Modifier.height(8.dp))
                        GlimpseButton(text = "Save a place", style = GlimpseButtonStyle.Tonal, onClick = { navController.navigate("savedPlaces") })
                    } else {
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.places.forEach { p ->
                                GlimpseChoicePill(text = p.name, selected = state.selectedPlaceId == p.id) { vm.selectPlace(p.id) }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Starts in", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30 to "30 min", 60 to "1 h", 180 to "3 h", 1440 to "Tomorrow").forEach { (m, label) ->
                            GlimpseChoicePill(text = label, selected = state.startInMinutes == m) { vm.setStart(m) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Invite (up to 10)", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    if (state.contacts.isEmpty()) {
                        Text("You have no connections yet.", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    }
                    state.contacts.forEach { person ->
                        val name = person.name.ifBlank { "GLIMPSE user" }
                        GlimpseListRow(
                            title = name,
                            leading = { GlimpseAvatar(name = name, photoUrl = person.profilePhotoUrl.ifBlank { null }, size = 36.dp) },
                            trailing = {
                                GlimpseSwitch(
                                    checked = person.senderUid in state.selectedContacts,
                                    onCheckedChange = { vm.toggleContact(person.senderUid) }
                                )
                            },
                            onClick = { vm.toggleContact(person.senderUid) }
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    GlimpseButton(
                        text = "Create meet-up",
                        onClick = { vm.create() },
                        enabled = !state.saving,
                        loading = state.saving,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            SectionHeader("Your meet-ups")
            when {
                state.loading -> SkeletonList(count = 2)
                state.meetups.isEmpty() -> Text(
                    "No meet-ups yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
            state.meetups.forEach { m ->
                val mine = m.createdBy == state.myUid
                val myAnswer = m.participants[state.myUid]
                val cancelled = m.status == "cancelled"
                GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlimpseIconBadge(Icons.Rounded.Event, tone = if (cancelled) GlimpseTone.Neutral else GlimpseTone.Accent)
                        Column(Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(m.startsAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                        if (cancelled) GlimpseChip("Cancelled", tone = GlimpseTone.Warning)
                    }
                    if (!cancelled && here != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            distanceText(GeoMath.distanceMeters(here.latitude, here.longitude, m.lat, m.lng)) +
                                " (straight line, from your last known position)",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    m.participants.forEach { (uid, answer) ->
                        val who = if (uid == state.myUid) "You" else vm.nameOf(uid)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(who, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                            GlimpseChip(
                                answer.replaceFirstChar { it.uppercase() },
                                tone = when (answer) {
                                    "going" -> GlimpseTone.Success
                                    "declined" -> GlimpseTone.Neutral
                                    else -> GlimpseTone.Warning
                                }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!cancelled && !mine && myAnswer != null) {
                            GlimpseButton(text = "Going", enabled = myAnswer != "going", onClick = { vm.respond(m.id, "going") })
                            GlimpseButton(text = "Can't go", style = GlimpseButtonStyle.Secondary, enabled = myAnswer != "declined", onClick = { vm.respond(m.id, "declined") })
                        }
                        if (!cancelled && mine) {
                            GlimpseButton(text = "Cancel meet-up", style = GlimpseButtonStyle.Destructive, onClick = { confirmCancel = m.id })
                        }
                        if (cancelled || !mine) {
                            GlimpseButton(text = "Remove", style = GlimpseButtonStyle.Text, onClick = { vm.leave(m.id) })
                        }
                    }
                }
            }
        }
    }

    confirmCancel?.let { id ->
        GlimpseConfirmDialog(
            title = "Cancel this meet-up?",
            message = "Everyone invited will see it as cancelled.",
            confirmText = "Cancel meet-up",
            dismissText = "Keep it",
            destructive = true,
            onDismiss = { confirmCancel = null },
            onConfirm = { vm.cancel(id); confirmCancel = null }
        )
    }
}
