package com.example.glimpse.ui.screens

import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.glimpse.Location.LocationSharingService
import com.example.glimpse.domain.NamedPlace
import com.example.glimpse.domain.TimelineBuilder
import com.example.glimpse.domain.Visit
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.timeline.TimelineStore
import com.google.firebase.auth.FirebaseAuth
import java.text.DateFormat
import java.util.Date

@Composable
fun TimelineScreen(navController: NavController) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(TimelineStore.isEnabled(context)) }
    var refresh by remember { mutableIntStateOf(0) }
    var places by remember { mutableStateOf<List<NamedPlace>>(emptyList()) }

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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("My timeline", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Record my timeline", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Off by default.", fontSize = 12.sp)
                    }
                    Switch(checked = enabled, onCheckedChange = { on ->
                        if (on && !LocationSharingService.hasPermission(context)) {
                            Toast.makeText(context, "Allow location access first", Toast.LENGTH_LONG).show()
                        } else {
                            enabled = on
                            TimelineStore.setEnabled(context, on)
                            LocationSharingService.syncRunning(context)
                        }
                    })
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Stored only on this phone for 7 days. It is never uploaded, never shared with your connections, and is erased when you turn this off, log out or delete your account.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        if (!enabled) {
            Text("Turn it on to see where you spent time.", fontSize = 13.sp)
        } else if (visits.isEmpty()) {
            Text(
                "No stays yet. A stay appears after you spend about 10 minutes in one place. Points are only recorded while the app is open or a feature that uses location is running.",
                fontSize = 13.sp
            )
        }
        var lastDay = ""
        visits.forEach { v ->
            val day = dayFormat.format(Date(v.startMs))
            if (day != lastDay) {
                Spacer(Modifier.height(12.dp))
                Text(day, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                lastDay = day
            }
            Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(v.placeName ?: "Somewhere else", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("${timeFormat.format(Date(v.startMs))} - ${timeFormat.format(Date(v.endMs))}", fontSize = 12.sp)
                    if (v.placeName == null) {
                        Text("%.4f, %.4f".format(v.latitude, v.longitude), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (enabled) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { TimelineStore.clear(context); refresh++ }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete my timeline now")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
