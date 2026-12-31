package com.example.glimpse.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.ui.Modifier
import com.example.glimpse.ui.designsystem.ActionTile
import com.example.glimpse.ui.designsystem.ActionTileRow
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.HubPage
import com.example.glimpse.ui.designsystem.HubRow
import com.example.glimpse.ui.designsystem.SectionHeader

/** Places tab: saved places, geofence alerts and your own movement history. */
@Composable
fun PlacesHubScreen(navController: NavController) {
    HubPage(title = "Places", subtitle = null) {
        item {
            ActionTileRow {
                ActionTile(Icons.Rounded.AddLocationAlt, "Add place", { navController.navigate("addPlace") }, Modifier.weight(1f))
                ActionTile(Icons.Rounded.Place, "Saved places", { navController.navigate("savedPlaces") }, Modifier.weight(1f))
            }
        }
        item { SectionHeader("Places") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.Place,
                    title = "Saved places",
                    subtitle = "Home, college, work and more",
                    onClick = { navController.navigate("savedPlaces") }
                )
                HubRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Place alerts",
                    subtitle = "Arrival and departure alerts and their history",
                    onClick = { navController.navigate("placeAlerts") },
                    showDivider = false
                )
            }
        }
        item { SectionHeader("Your movement") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.History,
                    title = "Timeline",
                    subtitle = "Stays from the last 7 days, stored only on this phone",
                    onClick = { navController.navigate("timeline") }
                )
                HubRow(
                    icon = Icons.Rounded.DirectionsCar,
                    title = "Trips",
                    subtitle = "Distance, duration and top speed",
                    onClick = { navController.navigate("trips") },
                    showDivider = false
                )
            }
        }
    }
}
