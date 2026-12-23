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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.PrivacyRepository
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseConfirmDialog
import com.example.glimpse.ui.designsystem.GlimpseListRow
import com.example.glimpse.ui.designsystem.GlimpseModalSheet
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.HubRow
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.SectionHeader
import com.example.glimpse.ui.designsystem.SkeletonList
import com.example.glimpse.ui.theme.GlimpseTheme

private enum class Pending { Remove, Block }

private val reportReasons = listOf("Spam or fake account", "Harassment", "Makes me feel unsafe")

/** One connection: what I share with them (editable, saved instantly) and what they share with me. */
@Composable
fun ConnectionDetailScreen(navController: NavController, partnerUid: String) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var person by remember { mutableStateOf<ConnectionRequest?>(null) }
    var mine by remember { mutableStateOf(SharingPermissions()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    var showReport by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        loadError = null
        viewModel.getConnections(
            onResult = { list ->
                val found = list.firstOrNull { it.senderUid == partnerUid }
                if (found == null) {
                    loadError = "This connection no longer exists."
                } else {
                    person = found
                    mine = found.mySharing ?: SharingPermissions()
                }
            },
            onFailure = { loadError = Diag.friendly(it) }
        )
    }

    fun save(next: SharingPermissions) {
        val before = mine
        mine = next // optimistic; rolled back if the server refuses
        actionError = null
        saving = true
        viewModel.updateMySharing(
            partnerUid = partnerUid,
            sharing = next,
            onSuccess = { saving = false },
            onFailure = {
                saving = false
                mine = before
                actionError = Diag.friendly(it)
            }
        )
    }

    val shownName = person?.name?.ifEmpty { "this person" } ?: "this person"

    GlimpseScaffold(title = person?.name?.ifEmpty { "Connection" } ?: "Connection", onBack = { navController.popBackStack() }) { padding ->
        val p = person
        when {
            loadError != null && p == null -> ErrorState(
                message = loadError ?: "",
                onRetry = { attempt++ },
                modifier = Modifier.padding(padding)
            )
            p == null -> SkeletonList(count = 3, modifier = Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlimpseAvatar(
                            name = p.name.ifEmpty { "?" },
                            photoUrl = p.profilePhotoUrl.ifBlank { null },
                            size = 88.dp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(p.name.ifEmpty { "GLIMPSE member" }, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    }
                }
                if (actionError != null) {
                    item {
                        InlineBanner(
                            text = actionError ?: "",
                            tone = GlimpseTone.Safety,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                item { SectionHeader("What you share with $shownName") }
                item {
                    GroupedCard {
                        ShareSwitchRow(Icons.Rounded.LocationOn, "Live location", "They see where you are on the map",
                            mine.location, !saving) { save(mine.copy(location = it)) }
                        ShareSwitchRow(Icons.Rounded.Person, "Profile", "Your name and photo details",
                            mine.profile, !saving) { save(mine.copy(profile = it)) }
                        ShareSwitchRow(Icons.Rounded.History, "Location history", "Places you have been recently",
                            mine.locationHistory, !saving, last = true) { save(mine.copy(locationHistory = it)) }
                    }
                }
                item {
                    Text(
                        "Changes apply immediately. Invisible Mode and temporary sharing in Privacy still override these.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                item { SectionHeader("What $shownName shares with you") }
                item {
                    GroupedCard {
                        TheirRow(Icons.Rounded.LocationOn, "Live location", p.senderSharing.location)
                        TheirRow(Icons.Rounded.Person, "Profile", p.senderSharing.profile)
                        TheirRow(Icons.Rounded.History, "Location history", p.senderSharing.locationHistory, last = true)
                    }
                }
                item { SectionHeader("Safety") }
                item {
                    GroupedCard {
                        HubRow(Icons.Rounded.Flag, "Report", "Tell us if something is wrong",
                            onClick = { showReport = true }, tone = GlimpseTone.Warning)
                        HubRow(Icons.Rounded.Block, "Block", "They lose access and cannot contact you",
                            onClick = { pending = Pending.Block }, tone = GlimpseTone.Safety)
                        HubRow(Icons.Rounded.PersonRemove, "Remove connection", "Stops all sharing both ways",
                            onClick = { pending = Pending.Remove }, tone = GlimpseTone.Safety, showDivider = false)
                    }
                }
            }
        }
    }

    when (pending) {
        Pending.Remove -> GlimpseConfirmDialog(
            title = "Remove $shownName?",
            message = "You will both stop seeing each other. You can connect again later with a new request.",
            confirmText = "Remove",
            destructive = true,
            onDismiss = { pending = null },
            onConfirm = {
                pending = null
                viewModel.removeConnection(
                    partnerUid = partnerUid,
                    onSuccess = {
                        Toast.makeText(context, "Connection removed", Toast.LENGTH_SHORT).show()
                        navController.popBackStack()
                    },
                    onFailure = { actionError = Diag.friendly(it) }
                )
            }
        )
        Pending.Block -> GlimpseConfirmDialog(
            title = "Block $shownName?",
            message = "They can no longer see your location. You can unblock them any time in Privacy and sharing.",
            confirmText = "Block",
            destructive = true,
            onDismiss = { pending = null },
            onConfirm = {
                pending = null
                PrivacyRepository().setBlocked(partnerUid, true) { error ->
                    if (error == null) {
                        Toast.makeText(context, "Blocked", Toast.LENGTH_SHORT).show()
                        viewModel.removeConnection(partnerUid, onSuccess = { navController.popBackStack() }, onFailure = { navController.popBackStack() })
                    } else {
                        actionError = Diag.friendly(error)
                    }
                }
            }
        )
        null -> Unit
    }

    if (showReport) {
        GlimpseModalSheet(onDismiss = { showReport = false }) {
            Text(
                "Report $shownName",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            reportReasons.forEach { reason ->
                GlimpseListRow(
                    title = reason,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    onClick = {
                        showReport = false
                        PrivacyRepository().report(partnerUid, reason) { error ->
                            if (error == null) {
                                Toast.makeText(context, "Report sent. Thank you.", Toast.LENGTH_SHORT).show()
                            } else {
                                actionError = Diag.friendly(error)
                            }
                        }
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ShareSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    last: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    val c = GlimpseTheme.colors
    Column {
        GlimpseListRow(
            title = title,
            subtitle = subtitle,
            leading = { com.example.glimpse.ui.designsystem.GlimpseIconBadge(icon) },
            trailing = {
                Switch(
                    checked = checked,
                    onCheckedChange = onChange,
                    enabled = enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.onAccent,
                        checkedTrackColor = c.accent,
                        uncheckedThumbColor = c.textSecondary,
                        uncheckedTrackColor = c.surfaceSunken,
                        uncheckedBorderColor = c.hairlineStrong
                    )
                )
            }
        )
        if (!last) com.example.glimpse.ui.designsystem.GlimpseDivider()
    }
}

@Composable
private fun TheirRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    on: Boolean,
    last: Boolean = false,
) {
    Column {
        GlimpseListRow(
            title = title,
            leading = { com.example.glimpse.ui.designsystem.GlimpseIconBadge(icon, tone = if (on) GlimpseTone.Accent else GlimpseTone.Neutral) },
            trailing = { GlimpseChip(if (on) "Shared" else "Not shared", tone = if (on) GlimpseTone.Success else GlimpseTone.Neutral) }
        )
        if (!last) com.example.glimpse.ui.designsystem.GlimpseDivider()
    }
}
