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
import com.example.glimpse.alerts.PlaceAlertsViewModel

/** History of your own arrival and departure alerts. */
@Composable
fun PlaceAlertsScreen(navController: NavController) {
    val viewModel: PlaceAlertsViewModel = viewModel()
    val state by viewModel.state.collectAsState()
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    GlimpseScaffold(title = "Place alerts", onBack = { navController.popBackStack() }) { padding ->
        when {
            state.loading && state.items.isEmpty() -> SkeletonList(modifier = Modifier.padding(padding))
            state.failed && state.items.isEmpty() -> ErrorState(
                message = "Could not load your alerts. Check your connection and try again.",
                onRetry = null,
                modifier = Modifier.padding(padding)
            )
            state.items.isEmpty() -> EmptyState(
                icon = Icons.Rounded.LocationOn,
                title = "No place alerts yet",
                message = "When you arrive at or leave a saved place with alerts turned on, it is listed here.",
                modifier = Modifier.padding(padding),
                actionLabel = "Alert settings",
                onAction = { navController.navigate("privacyControls") }
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.items, key = { it.id }) { item ->
                    val arrived = item.event == "arrived"
                    GlimpseCard {
                        GlimpseListRow(
                            title = (if (arrived) "Arrived at " else "Left ") + item.placeName,
                            subtitle = format.format(Date(item.timestamp)),
                            leading = { GlimpseIconBadge(Icons.Rounded.LocationOn, tone = if (arrived) GlimpseTone.Success else GlimpseTone.Neutral) }
                        )
                    }
                }
                if (state.canLoadMore) {
                    item { GlimpseButton(text = "Load older", style = GlimpseButtonStyle.Secondary, onClick = { viewModel.loadMore() }, modifier = Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}
