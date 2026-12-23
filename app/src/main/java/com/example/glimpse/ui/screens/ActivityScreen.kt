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
import com.example.glimpse.activity.ActivityViewModel

/** One newest-first list of your own place alerts, speed alerts, journeys and meet-ups. */
@Composable
fun ActivityScreen(navController: NavController) {
    val vm: ActivityViewModel = viewModel()
    val state by vm.state.collectAsState()
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    GlimpseScaffold(title = "Activity", onBack = { navController.popBackStack() }) { padding ->
        when {
            state.loading && state.items.isEmpty() -> SkeletonList(modifier = Modifier.padding(padding))
            state.items.isEmpty() && state.incomplete -> ErrorState(
                message = "Could not load your activity. Check your connection.",
                onRetry = { vm.reload() },
                modifier = Modifier.padding(padding)
            )
            state.items.isEmpty() -> EmptyState(
                icon = Icons.Rounded.History,
                title = "Nothing yet",
                message = "Place alerts, speed alerts, journeys and meet-ups will show up here.",
                modifier = Modifier.padding(padding)
            )
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!state.loading && state.incomplete) {
                    item { InlineBanner(text = "Some activity could not be loaded.", tone = GlimpseTone.Warning) }
                }
                items(state.items.size) { index ->
                    val item = state.items[index]
                    GlimpseCard {
                        GlimpseListRow(
                            title = item.title,
                            subtitle = item.detail + "\n" + format.format(Date(item.timeMs)),
                            leading = { GlimpseIconBadge(Icons.Rounded.History) }
                        )
                    }
                }
                item { GlimpseButton(text = "Refresh", style = GlimpseButtonStyle.Secondary, onClick = { vm.reload() }, modifier = Modifier.fillMaxWidth()) }
            }
        }
    }
}
