package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.example.glimpse.ui.designsystem.CoastalShield
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.HubPage
import com.example.glimpse.ui.designsystem.HubRow
import com.example.glimpse.ui.designsystem.SectionHeader
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.theme.GlimpseTheme

/** Safety tab. The SOS wording is deliberate: GLIMPSE alerts your contacts, not emergency services. */
@Composable
fun SafetyHubScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    HubPage(title = "Safety Hub", subtitle = null) {
        item {
            GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CoastalShield(Modifier.size(104.dp), 24.sp)
                    Text("Emergency SOS", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    Text(
                        "Alerts your emergency contacts and shares your live location with them. " +
                            "It does not contact emergency services. In an emergency, call your local emergency number.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = c.textSecondary
                    )
                    GlimpseButton(
                        text = "Open SOS",
                        onClick = { navController.navigate("safety") },
                        style = GlimpseButtonStyle.Destructive,
                        leadingIcon = Icons.Rounded.GppMaybe,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        item { SectionHeader("Prepare") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.ContactPhone,
                    title = "Emergency contacts",
                    subtitle = "Who is alerted when you send an SOS",
                    tone = GlimpseTone.Safety,
                    onClick = { navController.navigate("emergencyContacts") },
                    showDivider = false
                )
            }
        }
        item { SectionHeader("While you travel") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.Route,
                    title = "Safe Journey",
                    subtitle = "Tell people when you expect to arrive",
                    onClick = { navController.navigate("journey") }
                )
                HubRow(
                    icon = Icons.Rounded.Speed,
                    title = "Speed alerts",
                    subtitle = "Get a warning when you go over your own limit",
                    onClick = { navController.navigate("speedAlerts") },
                    showDivider = false
                )
            }
        }
    }
}
