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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.privacy.PrivacyViewModel
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseChoicePill
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseDivider
import com.example.glimpse.ui.designsystem.GlimpseListRow
import com.example.glimpse.ui.designsystem.GlimpseModalSheet
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseToggleRow
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.SectionHeader
import com.example.glimpse.ui.theme.GlimpseTheme
import kotlinx.coroutines.delay

private val reportReasons = listOf("Spam", "Harassment", "Fake account", "Unsafe behaviour", "Other")

/** Everything that controls who can see you and when. Every switch here is real and takes effect at once. */
@Composable
fun PrivacyControlsScreen(navController: NavController) {
    val viewModel: PrivacyViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var quietOn by remember { mutableStateOf(SharingPreferences.isQuietHoursEnabled(context)) }
    var quietStart by remember { mutableStateOf(SharingPreferences.quietStartMinute(context)) }
    var quietEnd by remember { mutableStateOf(SharingPreferences.quietEndMinute(context)) }
    var background by remember { mutableStateOf(SharingPreferences.isBackgroundSharingEnabled(context)) }
    var placeAlerts by remember { mutableStateOf(SharingPreferences.isPlaceAlertsEnabled(context)) }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Ticks once a minute so the "stops in ..." label stays current.
    val nowState = remember { mutableLongStateOf(ServerClock.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowState.longValue = ServerClock.now()
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeMessage()
        }
    }

    val until = state.shareUntil
    val remainingMin = until?.let { ((it - nowState.longValue) / 60_000).coerceAtLeast(0) }
    val timerActive = until != null && remainingMin != null && until > nowState.longValue

    GlimpseScaffold(title = "Privacy and sharing", onBack = { navController.popBackStack() }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            // Status first: the one thing people want to know.
            val (headline, tone) = when {
                state.invisible -> "You are invisible" to GlimpseTone.Warning
                timerActive -> "Sharing for a limited time" to GlimpseTone.Accent
                else -> "Visible to your connections" to GlimpseTone.Success
            }
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlimpseChip(headline, tone = tone)
                if (timerActive) {
                    val m = remainingMin ?: 0
                    Text("stops in ${m / 60}h ${m % 60}m", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }

            SectionHeader("Visibility")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Invisible Mode",
                    subtitle = if (state.invisible) "Nobody can see your location right now."
                    else "Your connections see you according to their permissions.",
                    checked = state.invisible,
                    enabled = !state.busy,
                    icon = Icons.Rounded.VisibilityOff,
                    onCheckedChange = { viewModel.setInvisible(it) }
                )
            }
            Explainer(
                "When on, GLIMPSE stops sending your location and deletes your last known position. " +
                    "Your connections will not see where you are, and they will not know whether you are hiding, offline or out of battery. " +
                    "Safe-arrival and place alerts that depend on your location will not fire. " +
                    "If you trigger SOS, your emergency contacts still receive your location."
            )

            SectionHeader("Stop sharing automatically")
            GroupedCard {
                GlimpseListRow(
                    title = if (timerActive) "Timer is running" else "No timer",
                    subtitle = if (timerActive) {
                        val m = remainingMin ?: 0
                        "Sharing stops in ${m / 60}h ${m % 60}m."
                    } else "Sharing continues until you turn it off.",
                    leading = { com.example.glimpse.ui.designsystem.GlimpseIconBadge(Icons.Rounded.Timer) }
                )
                GlimpseDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1, 4, 8, 24).forEach { h ->
                        GlimpseChoicePill(text = "${h}h", selected = false, enabled = !state.busy) {
                            viewModel.setAutoStopHours(h)
                        }
                    }
                }
                if (timerActive) {
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        GlimpseButton(
                            text = "Cancel timer",
                            style = GlimpseButtonStyle.Secondary,
                            enabled = !state.busy,
                            onClick = { viewModel.setAutoStopHours(null) }
                        )
                    }
                }
            }

            SectionHeader("On this phone")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Keep sharing when app is closed",
                    subtitle = "Off by default. Applies to this device only.",
                    checked = background,
                    icon = Icons.Rounded.Sync,
                    onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                        } else {
                            background = on
                            SharingPreferences.setBackgroundSharingEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    }
                )
            }
            Explainer(
                "GLIMPSE shows a persistent notification while this is on and uses more battery. " +
                    "If Android stops the app or you restart the phone, sharing pauses until you open GLIMPSE again. " +
                    "Invisible Mode and the auto-stop timer still apply."
            )

            SectionHeader("Alerts")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Arrival and departure alerts",
                    subtitle = "Tell connections when you reach or leave your saved places.",
                    checked = placeAlerts,
                    icon = Icons.Rounded.NotificationsActive,
                    onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                        } else {
                            placeAlerts = on
                            SharingPreferences.setPlaceAlertsEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    }
                )
                GlimpseDivider()
                GlimpseToggleRow(
                    title = "Quiet hours",
                    subtitle = "Alerts from connections arrive silently.",
                    checked = quietOn,
                    icon = Icons.Rounded.Bedtime,
                    onCheckedChange = {
                        quietOn = it
                        SharingPreferences.setQuietHours(context, it, quietStart, quietEnd)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(22 * 60 to 7 * 60, 23 * 60 to 6 * 60, 0 to 8 * 60).forEach { (from, to) ->
                        GlimpseChoicePill(
                            text = "%02d:00 to %02d:00".format(from / 60, to / 60),
                            selected = quietStart == from && quietEnd == to
                        ) {
                            quietStart = from
                            quietEnd = to
                            SharingPreferences.setQuietHours(context, quietOn, from, to)
                        }
                    }
                }
            }
            Explainer(
                "Place alerts are off by default. Only connections who can already see your location are notified, " +
                    "never blocked people, and nothing is sent while Invisible Mode is on. " +
                    "Quiet hours never mute SOS or safety check-ins."
            )

            SectionHeader("People")
            if (state.connections.isEmpty()) {
                Explainer("You have no connections yet. Blocking and reporting appear here once you do.")
            } else {
                GroupedCard {
                    state.connections.forEachIndexed { index, person ->
                        val blocked = person.senderUid in state.blocked
                        val name = person.name.ifBlank { "GLIMPSE user" }
                        GlimpseListRow(
                            title = name,
                            subtitle = if (blocked) "Blocked. Cannot see your location." else null,
                            leading = {
                                com.example.glimpse.ui.designsystem.GlimpseAvatar(
                                    name = name,
                                    photoUrl = person.profilePhotoUrl.ifBlank { null },
                                    size = 40.dp
                                )
                            },
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    GlimpseButton(
                                        text = "Report",
                                        style = GlimpseButtonStyle.Text,
                                        onClick = { reportTarget = person.senderUid to name }
                                    )
                                    GlimpseButton(
                                        text = if (blocked) "Unblock" else "Block",
                                        style = if (blocked) GlimpseButtonStyle.Tonal else GlimpseButtonStyle.Secondary,
                                        enabled = !state.busy,
                                        onClick = { viewModel.setBlocked(person.senderUid, !blocked) }
                                    )
                                }
                            }
                        )
                        if (index < state.connections.lastIndex) GlimpseDivider()
                    }
                }
                Explainer("A blocked person cannot see your location even if you stay connected.")
            }
        }
    }

    reportTarget?.let { (reportUid, reportName) ->
        GlimpseModalSheet(onDismiss = { reportTarget = null }) {
            Text(
                "Report $reportName",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            Text(
                "Reports are private. The person is not told.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )
            reportReasons.forEach { reason ->
                GlimpseListRow(
                    title = reason,
                    leading = { com.example.glimpse.ui.designsystem.GlimpseIconBadge(Icons.Rounded.Flag, tone = GlimpseTone.Warning) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    onClick = {
                        viewModel.report(reportUid, reason)
                        reportTarget = null
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Explainer(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = GlimpseTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
    )
}
