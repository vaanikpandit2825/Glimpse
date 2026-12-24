package com.example.glimpse.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.glimpse.cloudinary.CloudinaryRepository
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseButtonStyle
import com.example.glimpse.ui.designsystem.GlimpseField
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.SkeletonBox
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private const val MAX_NAME = 40

@Composable
fun EditProfileScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val repo = remember { FirebaseRepository() }
    val cloudinary = remember { CloudinaryRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var originalName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
        loading = true
        loadError = null
        repo.getCurrentUserProfile(
            onResult = { n, p ->
                originalName = n
                name = n
                photoUrl = p
                loading = false
            },
            onFailure = {
                Diag.fail("profile.load", it)
                loadError = Diag.friendly(it)
                loading = false
            }
        )
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null || uid == null) return@rememberLauncherForActivityResult
        uploading = true
        message = null
        cloudinary.uploadProfilePhoto(
            imageUri = uri,
            onSuccess = { url ->
                repo.updateProfilePhoto(
                    uid = uid,
                    photoUrl = url,
                    onSuccess = {
                        photoUrl = url
                        uploading = false
                        messageIsError = false
                        message = "Photo updated."
                    },
                    onFailure = {
                        Diag.fail("profile.photo.save", it)
                        uploading = false
                        messageIsError = true
                        message = "The photo uploaded but could not be saved. ${Diag.friendly(it)}"
                    }
                )
            },
            onFailure = { reason ->
                uploading = false
                messageIsError = true
                message = reason.ifBlank { "The photo could not be uploaded. Try a smaller image." }
            }
        )
    }

    val trimmed = name.trim()
    val nameError = when {
        trimmed.isEmpty() -> "Enter a name."
        trimmed.length < 2 -> "Use at least 2 characters."
        else -> null
    }
    val dirty = trimmed != originalName.trim()

    GlimpseScaffold(title = "Edit profile", onBack = { navController.popBackStack() }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (loading) {
                SkeletonBox(width = 112.dp, height = 112.dp, circle = true)
                SkeletonBox(modifier = Modifier.fillMaxWidth(), height = 56.dp)
                return@Column
            }
            loadError?.let { err ->
                InlineBanner(text = err, tone = GlimpseTone.Safety)
                GlimpseButton(text = "Retry", onClick = { attempt++ }, style = GlimpseButtonStyle.Tonal)
                return@Column
            }

            GlimpseAvatar(name = name.ifBlank { "You" }, photoUrl = photoUrl.ifBlank { null }, size = 112.dp)
            GlimpseButton(
                text = if (uploading) "Uploading…" else if (photoUrl.isBlank()) "Add photo" else "Change photo",
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                style = GlimpseButtonStyle.Text,
                enabled = !uploading,
                loading = uploading
            )

            GlimpseField(
                value = name,
                onValueChange = { name = it.take(MAX_NAME); message = null },
                label = "Name",
                errorText = if (dirty) nameError else null,
                helperText = "Shown to people you connect with. ${name.length}/$MAX_NAME"
            )

            message?.let {
                InlineBanner(text = it, tone = if (messageIsError) GlimpseTone.Safety else GlimpseTone.Success)
            }

            Spacer(Modifier.height(4.dp))
            GlimpseButton(
                text = "Save changes",
                modifier = Modifier.fillMaxWidth(),
                loading = saving,
                enabled = dirty && nameError == null && !uploading && uid != null,
                onClick = {
                saving = true
                message = null
                repo.updateProfileName(
                    uid = uid!!,
                    name = trimmed,
                    onSuccess = {
                        saving = false
                        navController.popBackStack()
                    },
                    onFailure = {
                        Diag.fail("profile.name.save", it)
                        saving = false
                        messageIsError = true
                        message = Diag.friendly(it)
                    }
                )
                }
            )
            Text(
                "Your GLIMPSE ID and email can't be changed here.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
    }
}
