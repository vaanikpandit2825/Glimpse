package com.example.glimpse.ui.screens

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import java.text.DateFormat
import java.util.Date
import com.example.glimpse.journey.JourneyViewModel

private fun statusLabel(s: String) = when (s) {
    "active" -> "In progress"
    "arrived" -> "Arrived safely"
    "overdue" -> "Overdue"
    "cancelled" -> "Cancelled"
    else -> s
}

private fun statusTone(s: String) = when (s) {
    "arrived" -> GlimpseTone.Success
    "overdue" -> GlimpseTone.Safety
    "active" -> GlimpseTone.Accent
    else -> GlimpseTone.Neutral
}

/** Safe Journey: tell people you trust when you arrive, or when you are late. */
@Composable
fun JourneyScreen(navController: NavController) {
    val vm: JourneyViewModel = viewModel()
    val state by vm.state.collectAsState()
    val active by vm.active.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()
    val context = LocalContext.current
    val c = GlimpseTheme.colors
    val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT)

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.consumeMessage()
        }
    }

    LaunchedEffect(active?.id, active?.overdueReported, active?.pendingStatus) {
        if (active?.pendingStatus == null) vm.refreshHistory()
    }

    GlimpseScaffold(title = "Safe Journey", onBack = { navController.popBackStack() }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)
        ) {
            val a = active
            syncMessage?.let {
                Text(it, color = c.textSecondary, modifier = Modifier.padding(16.dp))
            }
            if (a != null) {
                SectionHeader("In progress")
                GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text("Heading to ${a.destinationName}", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text("Expected by ${timeFmt.format(Date(a.expectedBy))}", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    val terminalPending = a.pendingStatus == "arrived" || a.pendingStatus == "cancelled"
                    if (a.pendingStatus != null) {
                        Spacer(Modifier.height(12.dp))
                        val label = when (a.pendingStatus) {
                            "arrived" -> "Arrival"
                            "cancelled" -> "Cancellation"
                            else -> "Overdue status"
                        }
                        InlineBanner(
                            text = "$label saved on this device. Waiting for server confirmation; contact delivery is not confirmed.",
                            tone = GlimpseTone.Neutral
                        )
                    } else if (a.overdueReported) {
                        Spacer(Modifier.height(12.dp))
                        InlineBanner(
                            text = "You are past your expected time. Status synced; contact delivery is not confirmed.",
                            tone = GlimpseTone.Safety
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "GLIMPSE attempts to notify your selected contacts when you arrive or are overdue. " +
                            "Arrival is detected from your phone's location, so keep GLIMPSE allowed to run.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    Spacer(Modifier.height(16.dp))
                    GlimpseButton(
                        text = "I have arrived safely",
                        onClick = { vm.arrivedManually(context) },
                        enabled = !terminalPending,
                        leadingIcon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    GlimpseButton(
                        text = "Cancel journey",
                        style = GlimpseButtonStyle.Secondary,
                        onClick = { vm.cancel(context) },
                        enabled = !terminalPending,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                SectionHeader("Where to")
                if (state.places.isEmpty()) {
                    GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            "Save a place (Home, College, Work) first, then choose it here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        GlimpseButton(
                            text = "Save a place",
                            style = GlimpseButtonStyle.Tonal,
                            onClick = { navController.navigate("savedPlaces") }
                        )
                    }
                } else {
                    GroupedCard {
                        state.places.forEachIndexed { index, p ->
                            val selected = state.selectedPlaceId == p.id
                            GlimpseListRow(
                                title = p.name,
                                leading = { GlimpseIconBadge(Icons.Rounded.LocationOn, tone = if (selected) GlimpseTone.Accent else GlimpseTone.Neutral) },
                                trailing = if (selected) ({ GlimpseChip("Selected", tone = GlimpseTone.Accent) }) else null,
                                onClick = { vm.selectPlace(p.id) }
                            )
                            if (index < state.places.lastIndex) GlimpseDivider()
                        }
                    }
                }

                SectionHeader("I expect to arrive within")
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 30, 60, 90).forEach { m ->
                        GlimpseChoicePill(text = "$m min", selected = state.minutes == m) { vm.setMinutes(m) }
                    }
                }

                SectionHeader("Tell these people (up to 10)")
                if (state.contacts.isEmpty()) {
                    GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text("You have no connections yet.", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                        Spacer(Modifier.height(12.dp))
                        GlimpseButton(text = "Add someone", style = GlimpseButtonStyle.Tonal, onClick = { navController.navigate("addperson") })
                    }
                } else {
                    GroupedCard {
                        state.contacts.forEachIndexed { index, person ->
                            val picked = person.senderUid in state.selectedContacts
                            val name = person.name.ifBlank { "GLIMPSE user" }
                            GlimpseListRow(
                                title = name,
                                leading = { GlimpseAvatar(name = name, photoUrl = person.profilePhotoUrl.ifBlank { null }, size = 40.dp) },
                                trailing = { GlimpseSwitch(checked = picked, onCheckedChange = { vm.toggleContact(person.senderUid) }) },
                                onClick = { vm.toggleContact(person.senderUid) }
                            )
                            if (index < state.contacts.lastIndex) GlimpseDivider()
                        }
                    }
                }
                if (state.invisible) {
                    Text(
                        "Invisible Mode is on. Your live location stays hidden, but the people you pick here may still receive journey updates when the server can send them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                GlimpseButton(
                    text = "Start journey",
                    onClick = { vm.start(context) },
                    enabled = !state.starting,
                    loading = state.starting,
                    leadingIcon = Icons.Rounded.Route,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
            }

            SectionHeader("Recent journeys")
            if (state.history.isEmpty()) {
                Text(
                    "Your journeys will be listed here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            } else {
                state.history.forEach { h ->
                    GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                        GlimpseListRow(
                            title = h.destinationName,
                            subtitle = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(h.startedAt)),
                            trailing = { GlimpseChip(statusLabel(h.status), tone = statusTone(h.status)) }
                        )
                    }
                }
            }
        }
    }
}
