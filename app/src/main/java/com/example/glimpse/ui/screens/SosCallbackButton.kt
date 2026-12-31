package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.firebase.SosCallbackRepository
import com.google.firebase.auth.FirebaseAuth

@Composable
fun SosCallbackButton(
    senderUid: String,
    eventId: String,
    enabled: Boolean
) {
    val c = GlimpseTheme.colors
    val purple = if (c.isDark) c.accent else Color(0xFF0077BE)
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val repository = remember { SosCallbackRepository() }
    val latestEnabled by rememberUpdatedState(enabled)
    val uid = auth.currentUser?.uid
    key(senderUid, eventId, uid) {
        var loading by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var mounted by remember { mutableStateOf(false) }
        DisposableEffect(Unit) {
            mounted = true
            onDispose {
                mounted = false
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (!loading && latestEnabled && uid != null) {
                        loading = true
                        error = null
                        repository.getCallbackNumber(
                            senderUid = senderUid,
                            eventId = eventId,
                            onSuccess = { phoneNumber ->
                                if (mounted) {
                                    loading = false
                                    if (latestEnabled && auth.currentUser?.uid == uid) {
                                        try {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_DIAL,
                                                    Uri.fromParts("tel", phoneNumber, null)
                                                )
                                            )
                                        } catch (exception: Exception) {
                                            error = "No compatible phone application is available."
                                        }
                                    } else {
                                        error = "Emergency access has changed."
                                    }
                                }
                            },
                            onFailure = { message ->
                                if (mounted) {
                                    loading = false
                                    error = message
                                }
                            }
                        )
                    }
                },
                enabled = enabled && !loading && uid != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = purple,
                    contentColor = if (c.isDark) c.onAccent else Color.White
                )
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = if (c.isDark) c.onAccent else Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Call Sender")
                }
            }
            error?.let {
                Text(
                    text = it,
                    color = GlimpseTheme.colors.safety,
                    fontSize = 12.sp
                )
            }
            Text(
                text = "Available when the sender has enabled emergency callbacks.",
                color = if (c.isDark) c.textSecondary else Color(0xFF53677B),
                fontSize = 12.sp
            )
        }
    }
}
