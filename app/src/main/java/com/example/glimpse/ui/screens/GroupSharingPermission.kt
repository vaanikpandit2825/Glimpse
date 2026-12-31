package com.example.glimpse.ui.screens

import androidx.compose.foundation.background
import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSharingPermissionsScreen(
    groupId: String,
    onBack: () -> Unit,
    groupsViewModel: GroupsViewModel = viewModel()
) {
    val c = GlimpseTheme.colors
    val primary = if (c.isDark) c.accent else Color(0xFF0077BE)
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
    var location by remember(groupId, currentUid) { mutableStateOf(false) }
    var profile by remember(groupId, currentUid) { mutableStateOf(false) }
    var locationHistory by remember(groupId, currentUid) { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var active by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        active = true
        onDispose { active = false }
    }

    LaunchedEffect(groupId, currentUid, attempt) {
        isLoading = true
        loadError = null
        saveError = null
        val request = attempt
        if (currentUid == null) {
            loadError = "You're signed out. Log in again to change sharing."
            isLoading = false
            return@LaunchedEffect
        }
        groupsViewModel.getGroupSharingPermissions(
            groupId = groupId,
            uid = currentUid,
            onSuccess = { permissions ->
                if (active && request == attempt && FirebaseAuth.getInstance().currentUser?.uid == currentUid) {
                    location = permissions.location
                    profile = permissions.profile
                    locationHistory = permissions.locationHistory
                    isLoading = false
                }
            },
            onFailure = {
                if (active && request == attempt) {
                    Diag.fail("group.sharing.load", it)
                    loadError = Diag.friendly(it)
                    isLoading = false
                }
            }
        )
    }

    fun saveChanges() {
        val uid = currentUid ?: return
        if (isLoading || isSaving || loadError != null || FirebaseAuth.getInstance().currentUser?.uid != uid) return
        isSaving = true
        saveError = null
        groupsViewModel.updateGroupSharingPermissions(
            groupId = groupId,
            uid = uid,
            permissions = SharingPermissions(
                location = location,
                profile = profile,
                locationHistory = locationHistory
            ),
            onSuccess = {
                isSaving = false
                if (active) onBack()
            },
            onFailure = {
                Diag.fail("group.sharing.save", it)
                isSaving = false
                saveError = Diag.friendly(it)
            }
        )
    }

    Scaffold(
        modifier = Modifier.background(coastalCanvasBrush()),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Sharing Permissions",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = primary)
                }
            }
            loadError != null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(paddingValues).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = { attempt++ }) {
                        Text("Retry", color = primary)
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = "What you share with this group",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Choose what members of this group can access. These settings apply only to this group.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    SharingPermissionItem(
                        title = "Current location",
                        description = "Allow this group to see your current location.",
                        checked = location,
                        enabled = !isSaving,
                        primary = primary,
                        onCheckedChange = { location = it; saveError = null }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SharingPermissionItem(
                        title = "Name & profile photo",
                        description = "Allow this group to see your name and profile photo.",
                        checked = profile,
                        enabled = !isSaving,
                        primary = primary,
                        onCheckedChange = { profile = it; saveError = null }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SharingPermissionItem(
                        title = "Previous locations",
                        description = "Allow this group to access your location history.",
                        checked = locationHistory,
                        enabled = !isSaving,
                        primary = primary,
                        onCheckedChange = { locationHistory = it; saveError = null }
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    saveError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Button(
                        onClick = { saveChanges() },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = primary)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Save changes")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharingPermissionItem(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    primary: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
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
