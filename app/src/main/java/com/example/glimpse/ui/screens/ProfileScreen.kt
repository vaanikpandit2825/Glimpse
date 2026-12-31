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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.glimpse.BuildConfig
import com.example.glimpse.cloudinary.CloudinaryRepository
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.FirebaseRepository
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.privacy.PrivacyViewModel
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import java.text.DateFormat
import java.util.Date

@Composable
fun ProfileScreen(navController: NavController) {
    val c = GlimpseTheme.colors
    val background = if (c.isDark) c.canvas else Color(0xFFF5F8FC)
    val surface = if (c.isDark) c.surface else Color.White
    val blue = if (c.isDark) c.accent else Color(0xFF00689B)
    val textColor = if (c.isDark) c.textPrimary else Color(0xFF2B2A28)
    val muted = if (c.isDark) c.textSecondary else Color.Gray
    val iconBackground = if (c.isDark) c.accentSoft else Color(0xFFE8EEF5)

    val firebaseRepository = remember { FirebaseRepository() }
    val cloudinaryRepository = remember { CloudinaryRepository() }
    val privacyViewModel: PrivacyViewModel = viewModel()
    val connectionViewModel: ConnectionRequestViewModel = viewModel()
    val privacy by privacyViewModel.state.collectAsState()
    val uid = FirebaseAuth.getInstance().currentUser?.uid

    var userName by remember { mutableStateOf("") }
    var profilePhotoUrl by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var connectionCount by remember { mutableStateOf<Int?>(null) }
    var showMenu by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            if (uid == null) {
                message = "You are signed out. Log in again to change your photo."
            } else if (!uploading) {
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
                            },
                            onFailure = {
                                uploading = false
                                message = "The photo uploaded but could not be saved. Try again."
                            }
                        )
                    },
                    onFailure = {
                        uploading = false
                        message = "Photo upload failed. Check your connection and try again."
                    }
                )
            }
        }
    }

    LaunchedEffect(uid, retry) {
        if (uid != null) {
            loadError = false
            firebaseRepository.getCurrentUserProfile(
                onResult = { name, photoUrl ->
                    userName = name
                    profilePhotoUrl = photoUrl
                },
                onFailure = {
                    loadError = true
                }
            )
            connectionViewModel.getConnections(
                onResult = { connectionCount = it.size },
                onFailure = { connectionCount = null }
            )
        }
    }

    val shareUntil = privacy.shareUntil
    val sharingEndsAt =
        if (shareUntil != null && shareUntil > ServerClock.now()) shareUntil else null

    val sharingStatus = when {
        privacy.invisible -> "Invisible Mode"
        sharingEndsAt != null -> "Sharing until " +
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(sharingEndsAt))
        else -> "Sharing with approved connections"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (!navController.popBackStack()) {
                        navController.navigate("home") { launchSingleTop = true }
                    }
                }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = textColor)
                }

                Text("Me", fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = textColor, modifier = Modifier.weight(1f))

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = textColor)
                    }

                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Activity") },
                            onClick = {
                                showMenu = false
                                navController.navigate("activity")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Privacy & Security") },
                            onClick = {
                                showMenu = false
                                navController.navigate("privacyControls")
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(surface)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(iconBackground)
                        .clickable(enabled = uid != null && !uploading, role = Role.Button) {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .semantics { contentDescription = "Change profile photo" },
                    contentAlignment = Alignment.Center
                ) {
                    if (profilePhotoUrl.isNotEmpty()) {
                        AsyncImage(
                            model = profilePhotoUrl,
                            contentDescription = "Profile photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (uploading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = blue
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = userName.ifBlank { "Your profile" },
                    fontSize = 24.sp,
                    color = textColor
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "● $sharingStatus",
                    fontSize = 13.sp,
                    color = if (privacy.invisible) c.safety else if (c.isDark) c.live else Color(0xFF4CAF50)
                )

                Spacer(Modifier.height(16.dp))

                OutlinedButton(
                    onClick = { navController.navigate("editProfile") },
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Text("Edit Profile", color = blue)
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = { navController.navigate("glimpseCode") },
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Text("Your Glimpse Code", color = blue)
                }

                if (loadError) {
                    Spacer(Modifier.height(8.dp))
                    Text("Could not load your profile.", color = c.safety, fontSize = 13.sp)
                    TextButton(onClick = { retry++ }) {
                        Text("Retry", color = blue)
                    }
                }

                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = c.safety, fontSize = 13.sp)
                }

                Spacer(Modifier.height(28.dp))

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Your Glimpse", fontSize = 20.sp, color = textColor)
                    Spacer(Modifier.height(4.dp))
                    Text("Who can currently see your location", fontSize = 13.sp, color = muted)
                    Spacer(Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = if (c.isDark) c.accentSoft else blue.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (privacy.invisible) "Your location is private" else "You control your location",
                                fontSize = 18.sp,
                                color = textColor
                            )

                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = if (privacy.invisible) {
                                    "Invisible Mode is on."
                                } else {
                                    "Only the people you choose can access what you share."
                                },
                                fontSize = 13.sp,
                                color = muted
                            )

                            Spacer(Modifier.height(20.dp))

                            TextButton(onClick = { navController.navigate("privacyControls") }) {
                                Text("Manage sharing →", color = blue)
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Text("People You Trust", fontSize = 20.sp, color = textColor)
                    Spacer(Modifier.height(4.dp))
                    Text("People you've approved as trusted connections", fontSize = 13.sp, color = muted)
                    Spacer(Modifier.height(14.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { navController.navigate("connections") }
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(iconBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("+", fontSize = 24.sp, color = blue)
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (connectionCount) {
                                        null -> "Your trusted people"
                                        0 -> "No trusted people yet"
                                        1 -> "1 trusted connection"
                                        else -> "$connectionCount trusted connections"
                                    },
                                    fontSize = 15.sp,
                                    color = textColor
                                )

                                Spacer(Modifier.height(3.dp))

                                Text(
                                    text = if (connectionCount == 0) {
                                        "Add someone you trust to start sharing."
                                    } else {
                                        "Tap to manage your connections."
                                    },
                                    fontSize = 12.sp,
                                    color = muted
                                )
                            }

                            TextButton(onClick = { navController.navigate("addperson") }) {
                                Text("Add", color = blue)
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    if (BuildConfig.DEBUG) {
                        EmergencyPhoneSettingsCard()
                        Spacer(Modifier.height(28.dp))
                    }

                    Text("Privacy", fontSize = 20.sp, color = textColor)
                    Spacer(Modifier.height(12.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navController.navigate("privacyControls") },
                        shape = RoundedCornerShape(18.dp),
                        color = surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(iconBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = "Privacy and Security",
                                    tint = blue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text("Privacy & Security", fontSize = 15.sp, color = textColor)
                                Spacer(Modifier.height(3.dp))
                                Text("Control who can access your Glimpse", fontSize = 12.sp, color = muted)
                            }

                            Text("›", fontSize = 24.sp, color = muted)
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Text("Account", fontSize = 20.sp, color = textColor)
                    Spacer(Modifier.height(12.dp))
                    AccountSection(navController)

                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}
