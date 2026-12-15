package com.example.glimpse.ui.screens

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.activity.ActivityViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun ActivityScreen(navController: NavController) {
    val vm: ActivityViewModel = viewModel()
    val state by vm.state.collectAsState()
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Activity", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "Your recent place alerts, speed alerts, journeys and meet-ups in one list.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        when {
            state.loading -> Text("Loading…", fontSize = 13.sp)
            state.items.isEmpty() -> Text(
                if (state.incomplete) "Could not load your activity. Check your connection." else "Nothing yet.",
                fontSize = 13.sp
            )
        }
        if (!state.loading && state.incomplete && state.items.isNotEmpty()) {
            Text("Some activity could not be loaded.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
        state.items.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(item.detail, fontSize = 12.sp)
                    Text(format.format(Date(item.timeMs)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { vm.reload() }, modifier = Modifier.fillMaxWidth()) { Text("Refresh") }
        Spacer(Modifier.height(24.dp))
    }
}
