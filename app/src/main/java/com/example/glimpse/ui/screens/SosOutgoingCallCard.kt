package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.Composable
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.BuildConfig
import com.example.glimpse.SosCallActivity
import com.example.glimpse.firebase.SosCallRepository
import com.example.glimpse.firebase.SosCallSession
import com.google.firebase.auth.FirebaseAuth

@Composable
fun SosOutgoingCallCard(
    senderUid: String,
    eventId: String,
    connected: Boolean,
    acknowledged: Boolean
) {
    if (!BuildConfig.IS_STAGING) return
    val context = LocalContext.current
    val repository = remember { SosCallRepository() }
    var sessions by remember(senderUid, eventId) {
        mutableStateOf<List<SosCallSession>>(emptyList())
    }
    var error by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    var openedRound by rememberSaveable(senderUid, eventId) {
        mutableIntStateOf(0)
    }
    DisposableEffect(senderUid, eventId) {
        var active = true
        val dispose = repository.observeOutgoingCalls(
            eventId = eventId,
            onChanged = {
                if (active) {
                    sessions = it
                    error = false
                }
            },
            onFailure = {
                if (active) {
                    sessions = emptyList()
                    error = true
                }
            }
        )
        onDispose {
            active = false
            dispose()
        }
    }
    val activeSessions = sessions.filter {
        it.status in setOf(
            "offered",
            "ringing",
            "answered",
            "connecting",
            "connected"
        ) && it.expiresAt > System.currentTimeMillis()
    }
    val selected = activeSessions.firstOrNull {
        it.status in setOf(
            "answered",
            "connecting",
            "connected"
        )
    } ?: activeSessions.firstOrNull()
    fun openCall() {
        if (
            !connected ||
            selected == null ||
            FirebaseAuth.getInstance().currentUser?.uid != senderUid
        ) return
        val intent = Intent(
            context,
            SosCallActivity::class.java
        ).apply {
            putExtra("outgoing", true)
            putExtra("senderUid", senderUid)
            putExtra("eventId", eventId)
        }
        context.startActivity(intent)
    }
    LaunchedEffect(
        selected?.round,
        connected,
        acknowledged
    ) {
        val session = selected
        if (
            connected &&
            !acknowledged &&
            session != null &&
            session.round > openedRound
        ) {
            openedRound = session.round
            openCall()
        }
    }
    val status = when {
        !connected -> "Call status unavailable"
        error -> "Unable to retrieve call status"
        selected?.status == "connected" ->
            "Emergency call connected"
        selected?.status in setOf("answered", "connecting") ->
            "Emergency contact answered"
        selected != null ->
            "Calling emergency contacts"
        acknowledged ->
            "Emergency acknowledged"
        sessions.isNotEmpty() ->
            "Waiting for the next call round"
        else ->
            "Waiting for emergency call escalation"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = GlimpseTheme.colors.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = null,
                    tint = GlimpseTheme.colors.accent
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Emergency voice calls",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = GlimpseTheme.colors.textPrimary
                )
            }
            Text(
                text = status,
                color = GlimpseTheme.colors.textSecondary,
                fontSize = 14.sp
            )
            if (sessions.isNotEmpty()) {
                Text(
                    text = "Call round ${sessions.maxOf { it.round }} of 5",
                    color = GlimpseTheme.colors.accent,
                    fontSize = 13.sp
                )
            }
            if (selected != null && connected) {
                Button(
                    onClick = { openCall() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GlimpseTheme.colors.accent
                    )
                ) {
                    Text("Open emergency call")
                }
            }
        }
    }
}