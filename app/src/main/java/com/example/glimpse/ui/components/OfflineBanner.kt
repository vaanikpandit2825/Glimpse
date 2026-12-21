package com.example.glimpse.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay

/**
 * Shows a bar when the app has been disconnected from the database for a few seconds. It follows
 * the real database connection (not just "has Wi-Fi"). It does not promise queued changes: writes
 * made while offline are only kept while the app is running, so the text says what is paused.
 */
@Composable
fun OfflineBanner() {
    var connected by remember { mutableStateOf(true) }
    var showOffline by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val ref = try {
            GlimpseDatabase.instance.getReference(".info/connected")
        } catch (e: Exception) {
            null
        }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                connected = snapshot.getValue(Boolean::class.java) ?: false
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        ref?.addValueEventListener(listener)
        onDispose { ref?.removeEventListener(listener) }
    }

    // A short grace period avoids flicker on cold start and brief network switches.
    LaunchedEffect(connected) {
        if (connected) {
            showOffline = false
        } else {
            delay(4_000)
            showOffline = true
        }
    }

    AnimatedVisibility(visible = showOffline) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(com.example.glimpse.ui.theme.GlimpseTheme.colors.safetySoft)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "No connection. Location sharing and alerts are paused.",
                fontSize = 13.sp,
                color = com.example.glimpse.ui.theme.GlimpseTheme.colors.onSafetySoft
            )
        }
    }
}
