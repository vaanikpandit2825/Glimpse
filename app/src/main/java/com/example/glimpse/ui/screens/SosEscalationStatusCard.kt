package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.firebase.GlimpseDatabase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
@Composable
fun SosEscalationStatusCard(
    senderUid: String,
    eventId: String,
    connected: Boolean,
    acknowledged: Boolean,
    acknowledgmentAvailable: Boolean
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val database = remember { GlimpseDatabase.instance }
    var firstAccepted by remember(senderUid, eventId) {
        mutableStateOf<Long?>(null)
    }
    var secondAccepted by remember(senderUid, eventId) {
        mutableStateOf<Long?>(null)
    }
    var firstSimulated by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    var secondSimulated by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    var latestRound by remember(senderUid, eventId) {
        mutableIntStateOf(0)
    }
    var roundFinished by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    var retryLimitReached by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    var available by remember(senderUid, eventId) {
        mutableStateOf(false)
    }
    DisposableEffect(senderUid, eventId) {
        if (
            auth.currentUser?.uid != senderUid ||
            !Regex("^[A-Za-z0-9_-]{1,128}$").matches(senderUid) ||
            !Regex("^[A-Za-z0-9_-]{1,128}$").matches(eventId)
        ) {
            available = false
            onDispose {}
        } else {
            val reference = database
                .getReference("sosPublicStatus")
                .child(senderUid)
                .child(eventId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (auth.currentUser?.uid != senderUid) {
                        available = false
                        return
                    }
                    val first = snapshot.child("notifications").child("1")
                    val second = snapshot.child("notifications").child("2")
                    firstAccepted = first.child("acceptedByFcm")
                        .getValue(Long::class.java)
                    secondAccepted = second.child("acceptedByFcm")
                        .getValue(Long::class.java)
                    firstSimulated = first.child("simulated")
                        .getValue(Boolean::class.java) == true
                    secondSimulated = second.child("simulated")
                        .getValue(Boolean::class.java) == true
                    val rounds = snapshot.child("calls").children
                    val latest = rounds.filter {
                        it.child("started")
                            .getValue(Boolean::class.java) == true
                    }.maxByOrNull {
                        it.key?.toIntOrNull() ?: 0
                    }
                    latestRound = latest?.key?.toIntOrNull() ?: 0
                    roundFinished = latest?.child("finished")
                        ?.getValue(Boolean::class.java) == true
                    retryLimitReached = rounds.any {
                        it.child("retryLimitReached")
                            .getValue(Boolean::class.java) == true
                    }
                    available = true
                }
                override fun onCancelled(error: DatabaseError) {
                    available = false
                }
            }
            reference.addValueEventListener(listener)
            onDispose {
                reference.removeEventListener(listener)
            }
        }
    }
    val purple: Color
        @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.accent
    val green: Color
        @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.live
    val red: Color
        @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.safety
    val muted: Color
        @Composable @ReadOnlyComposable get() = GlimpseTheme.colors.textSecondary
    val status = when {
        !connected || !acknowledgmentAvailable ->
            "Latest emergency response is unconfirmed"
        acknowledged ->
            "Emergency acknowledged"
        !available ->
            "Checking escalation status"
        retryLimitReached ->
            "Call retry limit reached"
        latestRound > 0 && !roundFinished ->
            "Processing automated call round $latestRound of 5"
        latestRound > 0 ->
            "Automated call round $latestRound processed"
        secondSimulated ->
            "Second notification simulated"
        (secondAccepted ?: 0L) > 0L ->
            "Second urgent notification submitted"
        secondAccepted != null ->
            "Second notification not accepted by FCM"
        firstSimulated ->
            "First notification simulated"
        (firstAccepted ?: 0L) > 0L ->
            "First emergency notification submitted"
        firstAccepted != null ->
            "First notification not accepted by FCM"
        else ->
            "Waiting for escalation confirmation"
    }
    val description = when {
        !connected || !acknowledgmentAvailable ->
            "Reconnect to confirm the latest emergency response."
        acknowledged ->
            "A contact has acknowledged your emergency. Further escalation should stop. Location sharing remains active."
        !available ->
            "The latest backend escalation status is unavailable."
        retryLimitReached ->
            "The automated call retry limit has been reached without acknowledgment. Contact someone directly or contact emergency services if necessary."
        latestRound > 0 ->
            "Call processing does not confirm that a contact's phone rang or that anyone answered."
        firstSimulated || secondSimulated ->
            "Local development mode. No real notification or telephone call has been sent."
        (secondAccepted ?: 0L) > 0L ->
            "The urgent alert was accepted by Firebase Cloud Messaging. Device delivery is not confirmed."
        secondAccepted != null ->
            "No successful Firebase notification submission was recorded for the second alert."
        (firstAccepted ?: 0L) > 0L ->
            "The first alert was accepted by Firebase Cloud Messaging. Device delivery is not confirmed."
        firstAccepted != null ->
            "No successful Firebase notification submission was recorded for the first alert."
        else ->
            "The backend has not yet reported an escalation result."
    }
    val accent = when {
        !connected || !acknowledgmentAvailable -> muted
        acknowledged -> green
        retryLimitReached -> red
        else -> purple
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Emergency escalation",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = muted
            )
            Text(
                text = status,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = description,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = muted
            )
            if (
                connected &&
                available &&
                acknowledgmentAvailable &&
                !acknowledged &&
                latestRound > 0
            ) {
                LinearProgressIndicator(
                    progress = {
                        (latestRound / 5f).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = GlimpseTheme.colors.surfaceSunken
                )
                Text(
                    text = "Call round $latestRound of 5",
                    fontSize = 12.sp,
                    color = muted
                )
            }
        }
    }
}
