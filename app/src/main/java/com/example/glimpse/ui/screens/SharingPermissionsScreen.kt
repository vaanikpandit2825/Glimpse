package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme

/**
 * Answer a connection request in one place: what they offered, what you will share back, Accept or Decline.
 * Nothing is shared with them until you accept, and every switch can be changed later.
 */
@Composable
fun SharingPermissionsScreen(
    navController: NavController,
    senderUid: String,
    senderSharing: SharingPermissions
) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val c = GlimpseTheme.colors

    var name by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf(true) }
    var history by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(senderUid) {
        viewModel.getUserProfile(
            uid = senderUid,
            onResult = { n, p -> name = n; photoUrl = p; loaded = true },
            onFailure = { error = Diag.friendly(it); loaded = true }
        )
    }
    val shown = name.ifBlank { "They" }

    fun leaveToConnections() {
        navController.navigate("connections") {
            popUpTo("connectionRequests") { inclusive = true }
            launchSingleTop = true
        }
    }

    GlimpseScaffold(
        title = "Connection request",
        onBack = { navController.popBackStack() },
        bottomBar = {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                GlimpseButton(
                    text = "Accept",
                    loading = busy,
                    enabled = !busy && loaded,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true
                        error = null
                        viewModel.acceptConnectionRequest(
                            senderUid = senderUid,
                            permissions = SharingPermissions(location = location, profile = profile, locationHistory = history),
                            onSuccess = { busy = false; leaveToConnections() },
                            onFailure = { busy = false; error = Diag.friendly(it) }
                        )
                    }
                )
                GlimpseButton(
                    text = "Decline",
                    style = GlimpseButtonStyle.Text,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true
                        error = null
                        viewModel.declineConnectionRequest(
                            senderUid = senderUid,
                            onSuccess = { busy = false; navController.popBackStack() },
                            onFailure = { busy = false; error = Diag.friendly(it) }
                        )
                    }
                )
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!loaded) {
                    SkeletonBox(width = 88.dp, height = 88.dp, circle = true)
                    Spacer(Modifier.height(12.dp))
                    SkeletonBox(width = 140.dp, height = 20.dp)
                } else {
                    GlimpseAvatar(name = name.ifBlank { "?" }, photoUrl = photoUrl.ifBlank { null }, size = 88.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(name.ifBlank { "GLIMPSE member" }, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                    Text("wants to connect with you", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
            if (error != null) {
                InlineBanner(text = error ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }

            SectionHeader("What $shown shares with you")
            GroupedCard {
                TheirShareRow(Icons.Rounded.LocationOn, "Live location", senderSharing.location)
                GlimpseDivider()
                TheirShareRow(Icons.Rounded.Person, "Name and photo", senderSharing.profile)
                GlimpseDivider()
                TheirShareRow(Icons.Rounded.History, "Location history", senderSharing.locationHistory)
            }

            SectionHeader("What you share with $shown")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Live location",
                    subtitle = "Where you are, while sharing is on",
                    checked = location,
                    icon = Icons.Rounded.LocationOn,
                    onCheckedChange = { location = it }
                )
                GlimpseDivider()
                GlimpseToggleRow(
                    title = "Name and photo",
                    subtitle = "Your profile details",
                    checked = profile,
                    icon = Icons.Rounded.Person,
                    onCheckedChange = { profile = it }
                )
                GlimpseDivider()
                GlimpseToggleRow(
                    title = "Location history",
                    subtitle = "Places you have been recently",
                    checked = history,
                    icon = Icons.Rounded.History,
                    onCheckedChange = { history = it }
                )
            }
            GlimpseListRow(
                title = "You stay in control",
                subtitle = "$shown only receives what is switched on above. You can change it or remove them at any time.",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                leading = { GlimpseIconBadge(Icons.Rounded.Lock) }
            )
        }
    }
}

@Composable
private fun TheirShareRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, on: Boolean) {
    GlimpseListRow(
        title = title,
        leading = { GlimpseIconBadge(icon, tone = if (on) GlimpseTone.Accent else GlimpseTone.Neutral) },
        trailing = { GlimpseChip(if (on) "Shared" else "Not shared", tone = if (on) GlimpseTone.Success else GlimpseTone.Neutral) }
    )
}
