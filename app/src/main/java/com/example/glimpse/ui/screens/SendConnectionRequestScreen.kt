package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.theme.GlimpseTheme

@Composable
fun ConnectionRequestScreen(navController: NavController, receiverUid: String) {
    val viewModel: ConnectionRequestViewModel = viewModel()
    val context = LocalContext.current
    val c = GlimpseTheme.colors

    var name by remember { mutableStateOf("") }
    var profilePhotoUrl by remember { mutableStateOf("") }
    var profileLoaded by remember { mutableStateOf(false) }
    var profileLoading by remember { mutableStateOf(true) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var location by remember { mutableStateOf(true) }
    var profile by remember { mutableStateOf(true) }
    var history by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(receiverUid, loadAttempt) {
        profileLoading = true
        profileLoaded = false
        error = null
        viewModel.getUserProfile(
            uid = receiverUid,
            onResult = { n, p ->
                name = n
                profilePhotoUrl = p
                profileLoading = false
                profileLoaded = true
            },
            onFailure = {
                error = Diag.friendly(it)
                profileLoading = false
            }
        )
    }

    val background = MaterialTheme.colorScheme.background
    val surface = if (c.isDark) c.surface else Color.White
    val textColor = MaterialTheme.colorScheme.onSurface
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = if (c.isDark) c.accent else Color(0xFF005E97)
    val primaryContainer = if (c.isDark) c.accent else Color(0xFF0077BE)
    val outline = MaterialTheme.colorScheme.outline

    fun sendRequest() {
        if (sending || !profileLoaded) return
        val entry = navController.currentBackStackEntry
        sending = true
        error = null
        viewModel.sendConnectionRequest(
            receiverUid = receiverUid,
            permissions = SharingPermissions(location = location, profile = profile, locationHistory = history),
            onSuccess = {
                sending = false
                Toast.makeText(context, "Request sent. They'll see it in their People tab.", Toast.LENGTH_LONG).show()
                if (navController.currentBackStackEntry === entry) {
                    if (!navController.popBackStack("addperson", true)) navController.popBackStack()
                }
            },
            onFailure = { e ->
                sending = false
                val known = setOf("Connection request already sent", "You cannot connect with yourself")
                error = if (e.message in known) e.message else Diag.friendly(e)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(
                    start = 16.dp,
                    end = 16.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (!sending) navController.popBackStack()
                },
                enabled = !sending,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = primaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = "Identity Verification",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 20.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = primary
            )

            Spacer(
                modifier = Modifier.size(40.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 8.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(surface)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (profileLoading) {
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = primaryContainer)
                    }
                } else if (profilePhotoUrl.isNotEmpty()) {
                    AsyncImage(
                        model = profilePhotoUrl,
                        contentDescription = "Profile photo",
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(if (c.isDark) c.accentSoft else Color(0xFFE5F1F8)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonOutline,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = primaryContainer
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.height(16.dp)
                )

                Text(
                    text = when {
                        profileLoading -> "Loading profile…"
                        !profileLoaded -> "Profile unavailable"
                        else -> name.ifBlank { "GLIMPSE member" }
                    },
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    textAlign = TextAlign.Center
                )
                if (!profileLoaded && !profileLoading) {
                    TextButton(onClick = { loadAttempt++ }) {
                        Text("Retry", color = primaryContainer)
                    }
                }
            }

            if (error != null && !profileLoaded) {
                Text(
                    text = error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(surface)
                    .padding(24.dp)
            ) {
                Text(
                    text = "You're about to connect",
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )

                Spacer(
                    modifier = Modifier.height(4.dp)
                )

                Text(
                    text = "Send a request to add this person to your trusted circle. Nothing is shared until they accept.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = secondary
                )

                Spacer(
                    modifier = Modifier.height(16.dp)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(outline.copy(alpha = 0.4f))
                )

                Spacer(
                    modifier = Modifier.height(14.dp)
                )

                Text(
                    text = "WHAT HAPPENS NEXT",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primary,
                    letterSpacing = 0.6.sp
                )

                Spacer(
                    modifier = Modifier.height(10.dp)
                )

                ConnectionStep(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = primary
                        )
                    },
                    title = "Request is sent",
                    description = "They'll receive your connection request."
                )

                Spacer(
                    modifier = Modifier.height(10.dp)
                )

                ConnectionStep(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = primary
                        )
                    },
                    title = "They choose whether to accept",
                    description = "The connection isn't created until they accept."
                )

                Spacer(
                    modifier = Modifier.height(10.dp)
                )

                ConnectionStep(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = primary
                        )
                    },
                    title = "You both decide what to share",
                    description = "Each person controls what information and location they share."
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(surface)
                    .padding(24.dp)
            ) {
                Text(
                    text = "What you choose to share",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "These permissions take effect only after your request is accepted. You can change them any time.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = secondary
                )
                Spacer(Modifier.height(12.dp))
                RequestPermissionRow(
                    title = "Live location",
                    description = "Where you are while sharing is on",
                    checked = location,
                    enabled = !sending && profileLoaded,
                    primary = primaryContainer,
                    onCheckedChange = { location = it }
                )
                HorizontalDivider(color = outline.copy(alpha = 0.25f))
                RequestPermissionRow(
                    title = "Name and photo",
                    description = "Your profile details",
                    checked = profile,
                    enabled = !sending && profileLoaded,
                    primary = primaryContainer,
                    onCheckedChange = { profile = it }
                )
                HorizontalDivider(color = outline.copy(alpha = 0.25f))
                RequestPermissionRow(
                    title = "Location history",
                    description = "Places you have recently visited",
                    checked = history,
                    enabled = !sending && profileLoaded,
                    primary = primaryContainer,
                    onCheckedChange = { history = it }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 16.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (error != null && profileLoaded) {
                Text(
                    text = error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    textAlign = TextAlign.Center
                )
            }
            Button(
                onClick = { sendRequest() },
                enabled = profileLoaded && !sending,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryContainer)
            ) {
                if (sending) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(
                    modifier = Modifier.width(8.dp)
                )

                Text(
                    text = if (sending) "Sending request…" else "Send Connection Request",
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            TextButton(
                onClick = { navController.popBackStack() },
                enabled = !sending,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel", fontSize = 14.sp, color = secondary)
            }
        }
    }
}

@Composable
private fun ConnectionStep(
    icon: @Composable () -> Unit,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFCFE5FF)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }

        Spacer(
            modifier = Modifier.width(16.dp)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(
                modifier = Modifier.height(3.dp)
            )

            Text(
                text = description,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RequestPermissionRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    primary: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = primary)
        )
    }
}
