package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.designsystem.EmptyState
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.SkeletonList
import com.example.glimpse.ui.theme.GlimpseTheme

/** Incoming connection requests. Reloads whenever you come back to this screen. */
@Composable
fun ConnectionsRequestScreen(navController: NavController) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route

    var requests by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var decliningUid by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(route, attempt) {
        if (route == "connectionRequests") {
            loadError = null
            viewModel.getIncomingConnectionRequests(
                onResult = { requests = it },
                onFailure = { loadError = Diag.friendly(it) }
            )
        }
    }

    GlimpseScaffold(title = "Requests", onBack = { navController.popBackStack() }) { padding ->
        val list = requests
        when {
            loadError != null && list == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { requests = null; attempt++ },
                modifier = Modifier.padding(padding)
            )
            list == null -> SkeletonList(modifier = Modifier.padding(padding))
            list.isEmpty() -> EmptyState(
                icon = Icons.Rounded.PersonAdd,
                title = "No requests right now",
                message = "When someone adds you with your code, their request shows up here.",
                modifier = Modifier.padding(padding),
                actionLabel = "Add someone",
                onAction = { navController.navigate("addperson") }
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (actionError != null) {
                    item { InlineBanner(text = actionError ?: "", tone = GlimpseTone.Safety) }
                }
                items(items = list, key = { it.senderUid }) { request ->
                    RequestCard(
                        request = request,
                        declining = decliningUid == request.senderUid,
                        onAccept = {
                            actionError = null
                            navController.navigate(
                                "sharingPermissions/${request.senderUid}" +
                                    "?location=${request.senderSharing.location}" +
                                    "&profile=${request.senderSharing.profile}" +
                                    "&locationHistory=${request.senderSharing.locationHistory}"
                            )
                        },
                        onDecline = {
                            actionError = null
                            decliningUid = request.senderUid
                            viewModel.declineConnectionRequest(
                                senderUid = request.senderUid,
                                onSuccess = {
                                    decliningUid = null
                                    requests = requests?.filterNot { it.senderUid == request.senderUid }
                                },
                                onFailure = {
                                    decliningUid = null
                                    actionError = Diag.friendly(it)
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RequestCard(
    request: ConnectionRequest,
    declining: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val c = GlimpseTheme.colors
    GlimpseCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlimpseAvatar(
                name = request.name.ifEmpty { "Unknown" },
                photoUrl = request.profilePhotoUrl.ifBlank { null },
                size = 52.dp
            )
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(
                    text = request.name.ifEmpty { "Unknown user" },
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary
                )
                Text(
                    text = "Wants to connect with you",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (request.senderSharing.location) GlimpseChip("Shares live location", tone = GlimpseTone.Accent)
            if (request.senderSharing.profile) GlimpseChip("Shares profile")
            if (request.senderSharing.locationHistory) GlimpseChip("Shares history")
            if (!request.senderSharing.location && !request.senderSharing.profile && !request.senderSharing.locationHistory) {
                GlimpseChip("Shares nothing yet")
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlimpseButton(
                text = "Decline",
                onClick = onDecline,
                style = GlimpseButtonStyle.Secondary,
                loading = declining,
                modifier = Modifier.weight(1f)
            )
            GlimpseButton(
                text = "Review",
                onClick = onAccept,
                enabled = !declining,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
