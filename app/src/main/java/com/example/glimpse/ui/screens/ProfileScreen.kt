package com.example.glimpse.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.glimpse.cloudinary.CloudinaryRepository
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.privacy.PrivacyViewModel
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.HubRow
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.SectionHeader
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import java.text.DateFormat
import java.util.Date

/** Me tab: identity, visibility status (from real privacy state), and account. */
@Composable
fun ProfileScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val firebaseRepository = remember { FirebaseRepository() }
    val cloudinaryRepository = remember { CloudinaryRepository() }
    val privacyViewModel: PrivacyViewModel = viewModel()
    val privacy by privacyViewModel.state.collectAsState()
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var userName by remember { mutableStateOf("") }
    var profilePhotoUrl by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            uploading = true
            message = null
            cloudinaryRepository.uploadProfilePhoto(
                imageUri = uri,
                onSuccess = { secureUrl ->
                    if (uid == null) {
                        uploading = false
                        message = "You are signed out. Log in again to change your photo."
                    } else {
                        firebaseRepository.updateProfilePhoto(
                            uid = uid,
                            photoUrl = secureUrl,
                            onSuccess = {
                                profilePhotoUrl = secureUrl
                                uploading = false
                            },
                            onFailure = {
                                uploading = false
                                message = "The photo uploaded but could not be saved. Try again."
                            }
                        )
                    }
                },
                onFailure = {
                    uploading = false
                    message = "Photo upload failed. Check your connection and try again."
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        firebaseRepository.getCurrentUserProfile(
            onResult = { name, photoUrl ->
                userName = name
                profilePhotoUrl = photoUrl
            },
            onFailure = { message = "Could not load your profile. Pull back to this tab to retry." }
        )
    }

    val shareUntil = privacy.shareUntil
    val sharingEndsAt = if (shareUntil != null && shareUntil > ServerClock.now()) shareUntil else null
    val statusText = when {
        privacy.invisible -> "Invisible"
        sharingEndsAt != null ->
            "Sharing until " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(sharingEndsAt))
        else -> "Visible to your connections"
    }
    val statusTone = if (privacy.invisible) GlimpseTone.Safety else GlimpseTone.Success

    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxWidth().background(c.canvas),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp)
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 32.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .semantics { contentDescription = "Change profile photo" }
                ) {
                    GlimpseAvatar(
                        name = userName.ifBlank { "You" },
                        photoUrl = profilePhotoUrl.ifBlank { null },
                        size = 104.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                        } else {
                            Icon(Icons.Rounded.CameraAlt, null, tint = c.onAccent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = userName.ifBlank { "Your profile" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.textPrimary
                )
                Spacer(Modifier.height(8.dp))
                GlimpseChip(statusText, tone = statusTone)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlimpseButton(
                        text = "Edit profile",
                        onClick = { navController.navigate("editProfile") },
                        style = GlimpseButtonStyle.Secondary
                    )
                    GlimpseButton(
                        text = "My code",
                        onClick = { navController.navigate("glimpseCode") },
                        style = GlimpseButtonStyle.Tonal
                    )
                }
            }
        }
        if (message != null) {
            item {
                InlineBanner(
                    text = message ?: "",
                    tone = GlimpseTone.Warning,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
                )
            }
        }
        item { SectionHeader("Visibility") }
        item {
            GroupedCard {
                HubRow(
                    icon = Icons.Rounded.Security,
                    title = "Privacy and sharing",
                    subtitle = if (privacy.invisible) {
                        "Invisible Mode is on. Nobody can see your location"
                    } else {
                        "Invisible Mode, timers, quiet hours, blocked people"
                    },
                    onClick = { navController.navigate("privacyControls") }
                )
                HubRow(
                    icon = Icons.Rounded.Add,
                    title = "Add someone you trust",
                    subtitle = "Share only with people you choose",
                    onClick = { navController.navigate("addperson") }
                )
                HubRow(
                    icon = Icons.Rounded.History,
                    title = "Activity",
                    subtitle = "Recent alerts, journeys and meet-ups",
                    onClick = { navController.navigate("activity") },
                    showDivider = false
                )
            }
        }
        // Phone-call SOS uses paid voice functions; only shown in debug and staging builds.
        if (com.example.glimpse.BuildConfig.DEBUG) {
            item {
                Spacer(Modifier.height(24.dp))
                Column(Modifier.padding(horizontal = 16.dp)) { EmergencyPhoneSettingsCard() }
            }
        }
        item { SectionHeader("Account") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) { AccountSection(navController) }
        }
    }
}
