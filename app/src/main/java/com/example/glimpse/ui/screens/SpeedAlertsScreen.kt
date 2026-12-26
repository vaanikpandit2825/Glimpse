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
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.Location.SharingPreferences
import com.example.glimpse.alerts.SpeedAlertsViewModel

/** Personal speed warnings, with an optional tell-my-connections switch. */
@Composable
fun SpeedAlertsScreen(navController: NavController) {
    val vm: SpeedAlertsViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val c = GlimpseTheme.colors
    var enabled by remember { mutableStateOf(SharingPreferences.isSpeedAlertsEnabled(context)) }
    var limit by remember { mutableIntStateOf(SharingPreferences.speedLimitKmh(context)) }
    var notifyContacts by remember { mutableStateOf(SharingPreferences.isSpeedNotifyContacts(context)) }
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    GlimpseScaffold(title = "Speed alerts", onBack = { navController.popBackStack() }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)
        ) {
            SectionHeader("Your limit")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Alert me when I go too fast",
                    subtitle = "Off by default.",
                    checked = enabled,
                    icon = Icons.Rounded.Speed,
                    onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                        } else {
                            enabled = on
                            SharingPreferences.setSpeedAlertsEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    }
                )
                GlimpseDivider()
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(60, 80, 100, 120).forEach { kmh ->
                        GlimpseChoicePill(text = "$kmh", selected = limit == kmh) {
                            limit = kmh
                            SharingPreferences.setSpeedLimitKmh(context, kmh)
                        }
                    }
                    Text("km/h", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                }
            }
            Hint("The alert needs about 10 seconds above the limit with a good GPS signal, so a single bad reading does not trigger it.")

            SectionHeader("Tell others")
            GroupedCard {
                GlimpseToggleRow(
                    title = "Also tell my connections",
                    subtitle = "Only people who can already see your location.",
                    checked = notifyContacts,
                    icon = Icons.Rounded.Notifications,
                    onCheckedChange = {
                        notifyContacts = it
                        SharingPreferences.setSpeedNotifyContacts(context, it)
                    }
                )
            }
            Hint("Off by default. Never sent to blocked people, and nothing is sent while Invisible Mode is on. At most one alert every 5 minutes.")

            SectionHeader("History")
            when {
                state.failed -> InlineBanner(
                    text = "Could not load your alerts. Check your connection.",
                    tone = GlimpseTone.Warning,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                !state.loading && state.items.isEmpty() -> Hint("No speed alerts yet.")
            }
            state.items.forEach { item ->
                GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                    GlimpseListRow(
                        title = "${Math.round(item.speedKmh)} km/h (limit ${item.limitKmh})",
                        subtitle = format.format(Date(item.timestamp)),
                        leading = { GlimpseIconBadge(Icons.Rounded.Speed, tone = GlimpseTone.Warning) }
                    )
                }
            }
            if (state.canLoadMore) {
                GlimpseButton(
                    text = "Load older",
                    style = GlimpseButtonStyle.Secondary,
                    onClick = { vm.loadMore() },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = GlimpseTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
    )
}
