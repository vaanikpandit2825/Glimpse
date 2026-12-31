package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.glimpse.cloudinary.CloudinaryRepository
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private const val MAX_NAME = 40

@Composable
fun EditProfileScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val background = if (c.isDark) c.canvas else Color(0xFFF5F8FC)
    val blue = if (c.isDark) c.accent else Color(0xFF00689B)
    val textColor = if (c.isDark) c.textPrimary else Color(0xFF2B2A28)
    val photoBackground = if (c.isDark) c.accentSoft else Color(0xFFE8EEF5)

    val firebaseRepository = remember { FirebaseRepository() }
    val cloudinaryRepository = remember { CloudinaryRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var originalName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var profilePhotoUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    LaunchedEffect(uid, attempt) {
        loading = true
        loadError = null
        if (uid == null) {
            loading = false
            loadError = "You are signed out. Log in again."
            return@LaunchedEffect
        }

        firebaseRepository.getCurrentUserProfile(
            onResult = { name, photoUrl ->
                originalName = name
                username = name
                profilePhotoUrl = photoUrl
                loading = false
            },
            onFailure = {
                Diag.fail("profile.load", it)
                loadError = Diag.friendly(it)
                loading = false
            }
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null || uid == null || uploading || saving) return@rememberLauncherForActivityResult

        uploading = true
        message = null

        cloudinaryRepository.uploadProfilePhoto(
            imageUri = uri,
            onSuccess = { secureUrl ->
                firebaseRepository.updateProfilePhoto(
                    uid = uid,
                    photoUrl = secureUrl,
                    onSuccess = {
                        profilePhotoUrl = secureUrl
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

    val trimmed = username.trim()
    val nameError = when {
        trimmed.isEmpty() -> "Enter a name."
        trimmed.length < 2 -> "Use at least 2 characters."
        trimmed.length > MAX_NAME -> "Use no more than $MAX_NAME characters."
        else -> null
    }

    val dirty = trimmed != originalName.trim()
    val canChangePhoto = uid != null && !loading && !uploading && !saving && loadError == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = textColor)
            }

            Text(
                text = "Edit Profile",
                fontSize = 26.sp,
                color = textColor
            )
        }

        Spacer(Modifier.height(32.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (loading) {
                CircularProgressIndicator(color = blue)
            } else if (loadError != null) {
                Text(loadError.orEmpty(), color = c.safety, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { attempt++ }) {
                    Text("Retry", color = blue)
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(photoBackground)
                        .clickable(enabled = canChangePhoto) {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (profilePhotoUrl.isNotEmpty()) {
                        AsyncImage(
                            model = profilePhotoUrl,
                            contentDescription = "Profile photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text("Add Photo", color = blue, fontSize = 13.sp)
                    }

                    if (uploading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = blue
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                TextButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = canChangePhoto
                ) {
                    Text(
                        text = if (uploading) "Uploading…" else "Change Photo",
                        color = blue
                    )
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.take(MAX_NAME)
                        message = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Name") },
                    enabled = !saving,
                    isError = dirty && nameError != null,
                    supportingText = if (dirty && nameError != null) {
                        { Text(nameError.orEmpty()) }
                    } else {
                        null
                    }
                )

                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        color = if (messageIsError) c.safety else c.live,
                        fontSize = 13.sp
                    )
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = {
                        if (uid != null && dirty && nameError == null && !saving && !uploading) {
                            saving = true
                            message = null
                            firebaseRepository.updateProfileName(
                                uid = uid,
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
                    },
                    enabled = uid != null && dirty && nameError == null && !saving && !uploading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = blue,
                        contentColor = if (c.isDark) c.onAccent else Color.White
                    )
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (c.isDark) c.onAccent else Color.White
                        )
                    } else {
                        Text("Save Changes")
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
