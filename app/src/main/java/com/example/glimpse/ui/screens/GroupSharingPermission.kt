package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.ui.designsystem.ErrorState
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseToggleRow
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.designsystem.GroupedCard
import com.example.glimpse.ui.designsystem.InlineBanner
import com.example.glimpse.ui.designsystem.SkeletonList
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

@Composable
fun GroupSharingPermissionsScreen(
    groupId: String,
    onBack: () -> Unit,
    groupsViewModel: GroupsViewModel = viewModel()
) {
    val c = GlimpseTheme.colors
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid

    var location by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf(true) }
    var locationHistory by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(groupId, currentUid, attempt) {
        isLoading = true
        loadError = null
        if (currentUid == null) {
            loadError = "You're signed out. Log in again to change sharing."
            isLoading = false
            return@LaunchedEffect
        }
        groupsViewModel.getGroupSharingPermissions(
            groupId = groupId,
            uid = currentUid,
            onSuccess = { permissions ->
                location = permissions.location
                profile = permissions.profile
                locationHistory = permissions.locationHistory
                isLoading = false
            },
            onFailure = {
                Diag.fail("group.sharing.load", it)
                loadError = Diag.friendly(it)
                isLoading = false
            }
        )
    }

    GlimpseScaffold(title = "What I share here", onBack = onBack) { padding ->
        when {
            isLoading -> SkeletonList(count = 3, modifier = Modifier.padding(padding))
            loadError != null -> ErrorState(
                message = loadError.orEmpty(),
                onRetry = { attempt++ },
                modifier = Modifier.padding(padding)
            )
            else -> Column(
                modifier = Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    "Choose what members of this group can see. This applies only to this group.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                GroupedCard {
                    GlimpseToggleRow(
                        title = "Live location",
                        subtitle = "Members see where you are right now.",
                        icon = Icons.Rounded.LocationOn,
                        checked = location,
                        onCheckedChange = { location = it; saveError = null }
                    )
                    GlimpseToggleRow(
                        title = "Profile",
                        subtitle = "Your name and photo.",
                        icon = Icons.Rounded.Person,
                        checked = profile,
                        onCheckedChange = { profile = it; saveError = null }
                    )
                    GlimpseToggleRow(
                        title = "Location history",
                        subtitle = "Where you've been recently.",
                        icon = Icons.Rounded.History,
                        checked = locationHistory,
                        onCheckedChange = { locationHistory = it; saveError = null }
                    )
                }
                saveError?.let {
                    InlineBanner(
                        text = it,
                        tone = GlimpseTone.Safety,
                        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()
                    )
                }
                GlimpseButton(
                    text = "Save changes",
                    loading = isSaving,
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    onClick = {
                        val uid = currentUid ?: return@GlimpseButton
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
                                onBack()
                            },
                            onFailure = {
                                Diag.fail("group.sharing.save", it)
                                isSaving = false
                                saveError = Diag.friendly(it)
                            }
                        )
                    }
                )
            }
        }
    }
}
