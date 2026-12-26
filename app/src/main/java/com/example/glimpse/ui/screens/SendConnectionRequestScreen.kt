package com.example.glimpse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme

/**
 * One screen to connect with someone: who they are, what they will be able to see, and Send.
 * Nothing is shared until they accept, and you can change every switch later.
 */
@Composable
fun ConnectionRequestScreen(navController: NavController, receiverUid: String) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var name by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var profileLoaded by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf(true) }
    var profile by remember { mutableStateOf(true) }
    var history by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(receiverUid) {
        viewModel.getUserProfile(
            uid = receiverUid,
            onResult = { n, p -> name = n; photoUrl = p; profileLoaded = true },
            onFailure = { error = Diag.friendly(it); profileLoaded = true }
        )
    }

    val shown = name.ifBlank { "this person" }

    GlimpseScaffold(
        title = "Connect",
        onBack = { navController.popBackStack() },
        bottomBar = {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                GlimpseButton(
                    text = "Send request",
                    loading = sending,
                    enabled = !sending && profileLoaded,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        sending = true
                        error = null
                        viewModel.sendConnectionRequest(
                            receiverUid = receiverUid,
                            permissions = SharingPermissions(location = location, profile = profile, locationHistory = history),
                            onSuccess = {
                                sending = false
                                Toast.makeText(context, "Request sent. They'll see it in their People tab.", Toast.LENGTH_LONG).show()
                                if (!navController.popBackStack("addperson", true)) navController.popBackStack()
                            },
                            onFailure = { e ->
                                sending = false
                                val known = setOf("Connection request already sent", "You cannot connect with yourself")
                                error = if (e.message in known) e.message else Diag.friendly(e)
                            }
                        )
                    }
                )
                GlimpseButton(
                    text = "Cancel",
                    style = GlimpseButtonStyle.Text,
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!profileLoaded) {
                    SkeletonBox(width = 96.dp, height = 96.dp, circle = true)
                    Spacer(Modifier.height(12.dp))
                    SkeletonBox(width = 140.dp, height = 20.dp)
                } else {
                    GlimpseAvatar(name = name.ifBlank { "?" }, photoUrl = photoUrl.ifBlank { null }, size = 96.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(name.ifBlank { "GLIMPSE member" }, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                    Text("wants to hear from you", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }

            if (error != null) {
                InlineBanner(text = error ?: "", tone = GlimpseTone.Safety, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }

            SectionHeader("What $shown will see once they accept")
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
                subtitle = "Nothing is shared until they accept. You can change this or remove them at any time.",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                leading = { GlimpseIconBadge(Icons.Rounded.Lock) }
            )
        }
    }
}
