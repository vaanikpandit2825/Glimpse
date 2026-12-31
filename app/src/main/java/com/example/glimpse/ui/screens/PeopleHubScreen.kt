package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseListRow
import com.example.glimpse.ui.designsystem.ActionTile
import com.example.glimpse.ui.designsystem.ActionTileRow
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.HubPage
import com.example.glimpse.ui.designsystem.HubRow
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.SectionHeader

/** People tab: everything about who you share with. Counts come from the real connection data. */
@Composable
fun PeopleHubScreen(navController: NavController) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    var connections by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var requests by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        error = null
        viewModel.getConnections(
            onResult = { connections = it },
            onFailure = { error = Diag.friendly(it) }
        )
        viewModel.getIncomingConnectionRequests(
            onResult = { requests = it },
            onFailure = { error = Diag.friendly(it) }
        )
    }

    val connectionCount = connections?.size
    val requestCount = requests?.size ?: 0

    HubPage(title = "People", subtitle = connectionCount?.let { "$it connected" }) {
        item {
            Spacer(Modifier.height(8.dp))
            ActionTileRow {
                ActionTile(
                    icon = Icons.Rounded.PersonAdd,
                    label = "Add person",
                    onClick = { navController.navigate("addperson") },
                    modifier = Modifier.weight(1f)
                )
                ActionTile(
                    icon = Icons.Rounded.QrCode2,
                    label = "My GLIMPSE code",
                    onClick = { navController.navigate("glimpseCode") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (error != null) {
            item {
                InlineBanner(
                    text = error ?: "",
                    tone = GlimpseTone.Warning,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
                )
                GlimpseButton(
                    text = "Retry",
                    onClick = { attempt++ },
                    style = GlimpseButtonStyle.Text,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        if (!connections.isNullOrEmpty()) {
            item { SectionHeader("Connections") }
            item {
                GroupedCard {
                    connections.orEmpty().take(4).forEach { friend ->
                        val name = if (friend.senderSharing.profile) friend.name.ifBlank { "Friend" } else "Private member"
                        GlimpseListRow(
                            title = name,
                            subtitle = if (friend.senderSharing.location) "Sharing enabled" else "Location private",
                            leading = { GlimpseAvatar(name, if (friend.senderSharing.profile) friend.profilePhotoUrl else null) }
                        )
                    }
                }
            }
        }
        item { SectionHeader("Your network") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.People,
                    title = "Connections",
                    subtitle = when (connectionCount) {
                        null -> "Loading…"
                        0 -> "No one yet. Add a person to start"
                        1 -> "1 person connected"
                        else -> "$connectionCount people connected"
                    },
                    onClick = { navController.navigate("connections") }
                )
                HubRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Requests",
                    subtitle = if (requestCount == 0) "Nothing waiting" else "People who want to connect",
                    badge = if (requestCount > 0) "$requestCount new" else null,
                    onClick = { navController.navigate("connectionRequests") }
                )
                HubRow(
                    icon = Icons.Rounded.Groups,
                    title = "Groups",
                    subtitle = "Family, friends and circles",
                    onClick = { navController.navigate("groups") }
                )
                HubRow(
                    icon = Icons.Rounded.Event,
                    title = "Meet-ups",
                    subtitle = "Plan a place and a time together",
                    onClick = { navController.navigate("meetups") },
                    showDivider = false
                )
            }
        }
    }
}
