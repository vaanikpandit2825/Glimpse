package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Group
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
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
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseListRow
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.SkeletonList
import com.example.glimpse.ui.theme.GlimpseTheme

/** People you are connected to. Tap a person to manage exactly what you share with them. */
@Composable
fun ConnectionsScreen(navController: NavController) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val route = navController.currentBackStackEntryAsState().value?.destination?.route

    var connections by remember { mutableStateOf<List<ConnectionRequest>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    // Reload whenever this screen is shown again (e.g. after removing someone in the detail screen).
    LaunchedEffect(route, attempt) {
        if (route == "connections") {
            loadError = null
            viewModel.getConnections(
                onResult = { connections = it.sortedBy { c -> c.name.lowercase() } },
                onFailure = { loadError = Diag.friendly(it) }
            )
        }
    }

    GlimpseScaffold(title = "Connections", onBack = { navController.popBackStack() }) { padding ->
        val list = connections
        when {
            loadError != null && list == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { connections = null; attempt++ },
                modifier = Modifier.padding(padding)
            )
            list == null -> SkeletonList(modifier = Modifier.padding(padding))
            list.isEmpty() -> EmptyState(
                icon = Icons.Rounded.Group,
                title = "No connections yet",
                message = "Add someone you trust with their GLIMPSE code. You both choose what to share.",
                modifier = Modifier.padding(padding),
                actionLabel = "Add someone",
                onAction = { navController.navigate("addperson") }
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items = list, key = { it.senderUid }) { person ->
                    ConnectionRow(person) { navController.navigate("connection/${person.senderUid}") }
                }
                item {
                    GlimpseCard(onClick = { navController.navigate("addperson") }) {
                        GlimpseListRow(
                            title = "Add someone",
                            subtitle = "Scan a code or type theirs",
                            leading = {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = GlimpseTheme.colors.accent)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionRow(person: ConnectionRequest, onClick: () -> Unit) {
    val c = GlimpseTheme.colors
    val theirs = person.senderSharing
    val summary = when {
        theirs.location -> "Shares their location with you"
        theirs.profile -> "Shares their profile with you"
        else -> "Not sharing anything with you yet"
    }
    GlimpseCard(onClick = onClick, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        GlimpseListRow(
            title = person.name.ifEmpty { "GLIMPSE member" },
            subtitle = summary,
            leading = {
                GlimpseAvatar(
                    name = person.name.ifEmpty { "?" },
                    photoUrl = person.profilePhotoUrl.ifBlank { null }
                )
            },
            trailing = {
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val mine = person.mySharing
                    if (mine != null && !mine.location) GlimpseChip("Paused for them", tone = GlimpseTone.Warning)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textDisabled)
                }
            }
        )
    }
}
