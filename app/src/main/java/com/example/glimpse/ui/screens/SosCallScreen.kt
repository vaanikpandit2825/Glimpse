package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

enum class SosCallUiState {
    INCOMING,
    OUTGOING,
    CONNECTING,
    CONNECTED,
    MISSED,
    DECLINED,
    ENDED,
    FAILED
}

@Composable
fun SosCallScreen(
    contactName: String,
    callState: SosCallUiState,
    remainingRingSeconds: Int,
    connectedSeconds: Long,
    muted: Boolean,
    speakerEnabled: Boolean,
    acknowledged: Boolean,
    canAcknowledge: Boolean,
    actionPending: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onAcknowledge: () -> Unit,
    onClose: () -> Unit
) {
    val terminal = callState in setOf(
        SosCallUiState.MISSED,
        SosCallUiState.DECLINED,
        SosCallUiState.ENDED,
        SosCallUiState.FAILED
    )
    val statusText = when (callState) {
        SosCallUiState.INCOMING -> "Incoming emergency call"
        SosCallUiState.OUTGOING -> "Ringing..."
        SosCallUiState.CONNECTING -> "Connecting..."
        SosCallUiState.CONNECTED -> formatSosCallDuration(connectedSeconds)
        SosCallUiState.MISSED -> "Missed emergency call"
        SosCallUiState.DECLINED -> "Call declined"
        SosCallUiState.ENDED -> "Call ended"
        SosCallUiState.FAILED -> "Unable to connect"
    }
    val ringSeconds = remainingRingSeconds.coerceIn(0, 30)
    BackHandler {
        if (terminal) {
            onClose()
        }
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF10121D)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            GlimpseTheme.colors.textPrimary,
                            GlimpseTheme.colors.textPrimary,
                            GlimpseTheme.colors.textPrimary
                        )
                    )
                )
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "GLIMPSE EMERGENCY",
                color = GlimpseTheme.colors.safety,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Secure in-app voice call",
                color = GlimpseTheme.colors.hairlineStrong,
                fontSize = 13.sp
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .background(
                        GlimpseTheme.colors.accent.copy(alpha = 0.10f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .background(
                            GlimpseTheme.colors.accent.copy(alpha = 0.18f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Emergency contact",
                        tint = GlimpseTheme.colors.accentSoft,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = contactName.ifBlank { "Emergency contact" },
                color = GlimpseTheme.colors.onAccent,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = statusText,
                color = if (callState == SosCallUiState.CONNECTED) {
                    GlimpseTheme.colors.live
                } else {
                    GlimpseTheme.colors.accentSoft
                },
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            if (
                callState == SosCallUiState.INCOMING ||
                callState == SosCallUiState.OUTGOING
            ) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { ringSeconds / 30f },
                    modifier = Modifier
                        .width(180.dp)
                        .height(4.dp),
                    color = GlimpseTheme.colors.safety,
                    trackColor = GlimpseTheme.colors.textPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "$ringSeconds seconds remaining",
                    color = GlimpseTheme.colors.hairlineStrong,
                    fontSize = 12.sp
                )
            }
            if (
                callState == SosCallUiState.CONNECTING ||
                actionPending
            ) {
                Spacer(Modifier.height(20.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = GlimpseTheme.colors.accentSoft,
                    strokeWidth = 2.dp
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (acknowledged) {
                    Color(0xFF16352C)
                } else {
                    Color(0xFF30202C)
                }
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (acknowledged) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.Warning
                        },
                        contentDescription = null,
                        tint = if (acknowledged) {
                            GlimpseTheme.colors.live
                        } else {
                            GlimpseTheme.colors.safety
                        },
                        modifier = Modifier.size(25.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (acknowledged) {
                            "Emergency acknowledged"
                        } else {
                            "Active SOS emergency"
                        },
                        color = GlimpseTheme.colors.onAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (acknowledged) {
                            "Further emergency escalation has stopped."
                        } else {
                            "Answering a call does not acknowledge the SOS."
                        },
                        color = GlimpseTheme.colors.hairlineStrong,
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp
                    )
                    if (
                        canAcknowledge &&
                        !acknowledged &&
                        callState == SosCallUiState.CONNECTED
                    ) {
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onAcknowledge,
                            enabled = !actionPending,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GlimpseTheme.colors.live,
                                contentColor = GlimpseTheme.colors.onAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Acknowledge SOS")
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            when (callState) {
                SosCallUiState.INCOMING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SosCallAction(
                            icon = Icons.Default.CallEnd,
                            label = "Decline",
                            background = GlimpseTheme.colors.safety,
                            enabled = !actionPending,
                            onClick = onDecline
                        )
                        SosCallAction(
                            icon = Icons.Default.Call,
                            label = "Answer",
                            background = GlimpseTheme.colors.live,
                            enabled = !actionPending && ringSeconds > 0,
                            onClick = onAnswer
                        )
                    }
                }
                SosCallUiState.OUTGOING,
                SosCallUiState.CONNECTING -> {
                    SosCallAction(
                        icon = Icons.Default.CallEnd,
                        label = "Close",
                        background = GlimpseTheme.colors.safety,
                        enabled = !actionPending,
                        onClick = onEndCall
                    )
                }
                SosCallUiState.CONNECTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SosCallAction(
                            icon = if (muted) {
                                Icons.Default.MicOff
                            } else {
                                Icons.Default.Mic
                            },
                            label = if (muted) "Unmute" else "Mute",
                            background = if (muted) {
                                GlimpseTheme.colors.accent
                            } else {
                                GlimpseTheme.colors.textPrimary
                            },
                            enabled = !actionPending,
                            onClick = onToggleMute
                        )
                        SosCallAction(
                            icon = if (speakerEnabled) {
                                Icons.Default.VolumeUp
                            } else {
                                Icons.Default.VolumeDown
                            },
                            label = "Speaker",
                            background = if (speakerEnabled) {
                                GlimpseTheme.colors.accent
                            } else {
                                GlimpseTheme.colors.textPrimary
                            },
                            enabled = !actionPending,
                            onClick = onToggleSpeaker
                        )
                        SosCallAction(
                            icon = Icons.Default.CallEnd,
                            label = "End call",
                            background = GlimpseTheme.colors.safety,
                            enabled = !actionPending,
                            onClick = onEndCall
                        )
                    }
                }
                else -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GlimpseTheme.colors.accent,
                            contentColor = GlimpseTheme.colors.onAccent
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Return to SOS")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "GLIMPSE Safety",
                color = GlimpseTheme.colors.textSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun SosCallAction(
    icon: ImageVector,
    label: String,
    background: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(68.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = background,
                contentColor = GlimpseTheme.colors.onAccent,
                disabledContainerColor = GlimpseTheme.colors.textPrimary,
                disabledContentColor = GlimpseTheme.colors.textSecondary
            )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(29.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            color = GlimpseTheme.colors.onAccent,
            fontSize = 12.sp
        )
    }
}

private fun formatSosCallDuration(seconds: Long): String {
    val duration = seconds.coerceAtLeast(0)
    return String.format(
        Locale.US,
        "%02d:%02d",
        duration / 60,
        duration % 60
    )
}