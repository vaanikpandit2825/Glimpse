package com.example.glimpse.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.google.firebase.auth.FirebaseAuth
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.domain.NamedPlace
import com.example.glimpse.domain.TimelineBuilder
import com.example.glimpse.domain.Visit
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.timeline.TimelineStore

/** Your own 7-day stays. Stored only on this phone. */
@Composable
fun TimelineScreen(navController: NavController) {
    val context = LocalContext.current
    val c = GlimpseTheme.colors
    var enabled by remember { mutableStateOf(TimelineStore.isEnabled(context)) }
    var refresh by remember { mutableIntStateOf(0) }
    var places by remember { mutableStateOf<List<NamedPlace>>(emptyList()) }
    var confirmClear by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid != null) {
            FirebaseRepository().getSavedPlaces(uid, { list ->
                places = list.map { NamedPlace(it.name, it.latitude, it.longtitude, it.radius) }
            }, {})
        }
        onDispose { }
    }
    val visits: List<Visit> = remember(enabled, refresh, places) {
        if (!enabled) emptyList()
        else TimelineBuilder.build(TimelineStore.load(context), places).sortedByDescending { it.startMs }
    }
    val dayFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    GlimpseScaffold(title = "My timeline", onBack = { navController.popBackStack() }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            GroupedCard {
                GlimpseToggleRow(
                    title = "Record my timeline",
                    subtitle = "Off by default.",
                    checked = enabled,
                    icon = Icons.Rounded.Timeline,
                    onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                        } else {
                            enabled = on
                            TimelineStore.setEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    }
                )
            }
            Text(
                "Stored only on this phone for 7 days. It is never uploaded, never shared with your connections, and is erased when you turn this off, log out or delete your account.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            if (!enabled) {
                EmptyState(
                    icon = Icons.Rounded.Timeline,
                    title = "Timeline is off",
                    message = "Turn it on to see where you spent time."
                )
            } else if (visits.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Timeline,
                    title = "No stays yet",
                    message = "A stay appears after you spend about 10 minutes in one place. Points are only recorded while the app is open or a feature that uses location is running."
                )
            }
            var lastDay = ""
            visits.forEach { v ->
                val day = dayFormat.format(Date(v.startMs))
                if (day != lastDay) {
                    SectionHeader(day)
                    lastDay = day
                }
                GlimpseCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                    GlimpseListRow(
                        title = v.placeName ?: "Somewhere else",
                        subtitle = "${timeFormat.format(Date(v.startMs))} - ${timeFormat.format(Date(v.endMs))}" +
                            if (v.placeName == null) "\n%.4f, %.4f".format(v.latitude, v.longitude) else "",
                        leading = { GlimpseIconBadge(Icons.Rounded.LocationOn, tone = if (v.placeName != null) GlimpseTone.Accent else GlimpseTone.Neutral) }
                    )
                }
            }
            if (enabled) {
                GlimpseButton(
                    text = "Delete my timeline now",
                    style = GlimpseButtonStyle.Destructive,
                    leadingIcon = Icons.Rounded.Delete,
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }

    if (confirmClear) {
        GlimpseConfirmDialog(
            title = "Delete your timeline?",
            message = "All stays recorded on this phone are erased. This cannot be undone.",
            confirmText = "Delete",
            destructive = true,
            onDismiss = { confirmClear = false },
            onConfirm = { TimelineStore.clear(context); refresh++; confirmClear = false }
        )
    }
}
