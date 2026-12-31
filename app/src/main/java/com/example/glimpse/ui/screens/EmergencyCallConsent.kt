package com.example.glimpse.ui.screens

import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.firebase.GlimpseFunctions
import com.example.glimpse.ui.theme.OceanBlue
import com.google.firebase.auth.FirebaseAuth

@Composable
fun EmergencyCallConsent(verifiedPhone: String) {
    val c = GlimpseTheme.colors
    val functions = remember { GlimpseFunctions.instance }
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            uid = it.currentUser?.uid
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }
    key(uid, verifiedPhone) {
        val currentUid = uid
        var voiceConsent by remember { mutableStateOf(false) }
        var callbackConsent by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        var settingsLoaded by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var isError by remember { mutableStateOf(false) }
        fun loadSettings() {
            loading = true
            settingsLoaded = false
            message = ""
            functions.getHttpsCallable("getSosPhoneSettings")
                .call()
                .addOnSuccessListener { result ->
                    if (auth.currentUser?.uid == currentUid) {
                        val data = result.data as? Map<*, *>
                        voiceConsent = data?.get("voiceCallConsent") == true
                        callbackConsent = data?.get("callbackConsent") == true
                        settingsLoaded = data?.get("verified") == true
                        loading = false
                        isError = !settingsLoaded
                        message = if (settingsLoaded) "" else "Verify your phone number first."
                    }
                }
                .addOnFailureListener {
                    if (auth.currentUser?.uid == currentUid) {
                        loading = false
                        settingsLoaded = false
                        isError = true
                        message = "Unable to load emergency phone settings."
                    }
                }
        }
        fun updateConsent(enabled: Boolean, callback: Boolean) {
            if (currentUid == null || auth.currentUser?.uid != currentUid || loading) return
            loading = true
            message = ""
            val functionName = if (callback) {
                "setSosCallbackConsent"
            } else {
                "setSosVoiceConsent"
            }
            functions.getHttpsCallable(functionName)
                .call(mapOf("enabled" to enabled))
                .addOnSuccessListener { result ->
                    if (auth.currentUser?.uid == currentUid) {
                        val data = result.data as? Map<*, *>
                        if (data?.get("success") == true) {
                            if (callback) {
                                callbackConsent = data["callbackConsent"] == true
                            } else {
                                voiceConsent = data["voiceCallConsent"] == true
                            }
                            isError = false
                            message = "Emergency settings updated."
                        } else {
                            settingsLoaded = false
                            isError = true
                            message = "Unable to confirm consent settings."
                        }
                        loading = false
                    }
                }
                .addOnFailureListener {
                    if (auth.currentUser?.uid == currentUid) {
                        loading = false
                        settingsLoaded = false
                        isError = true
                        message = "Unable to confirm consent changes. Reload settings."
                    }
                }
        }
        LaunchedEffect(currentUid, verifiedPhone) {
            if (currentUid != null && verifiedPhone.isNotBlank()) {
                loadSettings()
            } else {
                loading = false
            }
        }
        val controlsEnabled = !loading && settingsLoaded &&
                currentUid != null && verifiedPhone.isNotBlank()
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            EmergencyConsentRow(
                title = "Emergency Voice Calls",
                description = "Allow GLIMPSE to call you automatically when an accepted emergency contact sends an unanswered SOS.",
                checked = voiceConsent,
                enabled = controlsEnabled,
                onCheckedChange = { updateConsent(it, false) }
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            EmergencyConsentRow(
                title = "Emergency Callback",
                description = "Allow selected emergency contacts to retrieve your verified phone number and call you during an active SOS. They may retain your number after the emergency.",
                checked = callbackConsent,
                enabled = controlsEnabled,
                onCheckedChange = { updateConsent(it, true) }
            )
            if (loading) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    fontSize = 13.sp,
                    color = if (isError) {
                        if (c.isDark) c.safety else Color(0xFFD32F2F)
                    } else {
                        if (c.isDark) c.live else Color(0xFF388E3C)
                    }
                )
            }
            if (!settingsLoaded && !loading && currentUid != null && verifiedPhone.isNotBlank()) {
                TextButton(onClick = { loadSettings() }) {
                    Text("Reload emergency settings")
                }
            }
        }
    }
}

@Composable
private fun EmergencyConsentRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = GlimpseTheme.colors
    val blue = if (c.isDark) c.accent else OceanBlue
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 16.sp, color = blue)
            Spacer(Modifier.height(4.dp))
            Text(text = description, fontSize = 13.sp, color = if (c.isDark) c.textSecondary else Color.Gray)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (c.isDark) c.onAccent else Color.White,
                checkedTrackColor = blue
            )
        )
    }
}
