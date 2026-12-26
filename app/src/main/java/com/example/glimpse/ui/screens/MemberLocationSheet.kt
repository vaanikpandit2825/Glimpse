package com.example.glimpse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.glimpse.domain.Freshness
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.model.GroupMember
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.model.UserLocation
import com.example.glimpse.ui.designsystem.FreshnessLabel
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseButton
import com.example.glimpse.ui.designsystem.GlimpseCard
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseIconBadge
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.theme.GlimpseTheme

/** A member's position on the group map: who, where, how fresh, and what they share with me. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberLocationSheet(
    member: GroupMember,
    location: UserLocation,
    permissions: SharingPermissions,
    placeName: String?,
    onDismiss: () -> Unit,
    onViewProfile: () -> Unit
) {
    val c = GlimpseTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val age = ServerClock.now() - location.timestamp
    val freshness = Freshness.of(age)
    val displayName = member.name.ifBlank { "GLIMPSE member" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.canvas,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.hairlineStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlimpseAvatar(
                    name = displayName,
                    photoUrl = member.profilePhotoUrl.ifBlank { null },
                    size = 60.dp,
                    presence = freshness
                )
                Column(Modifier.weight(1f)) {
                    Text(displayName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, maxLines = 1)
                    FreshnessLabel(ageMillis = age)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }

            GlimpseCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlimpseIconBadge(icon = Icons.Rounded.LocationOn)
                    Column {
                        Text(
                            placeName?.takeIf { it.isNotBlank() } ?: "Current location",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary
                        )
                        Text(
                            if (freshness == Freshness.LIVE) "Updated just now" else "Last seen ${Freshness.label(age).lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
            }

            Text("What they share with you", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
            GlimpseCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SharedRow("Current location", permissions.location)
                    SharedRow("Previous locations", permissions.locationHistory)
                    SharedRow("Name and profile", permissions.profile)
                }
            }

            GlimpseButton(
                text = "View profile",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = Icons.Rounded.Person,
                onClick = onViewProfile
            )
        }
    }
}

@Composable
private fun SharedRow(title: String, shared: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = GlimpseTheme.colors.textPrimary)
        GlimpseChip(text = if (shared) "Shared" else "Not shared", tone = if (shared) GlimpseTone.Success else GlimpseTone.Neutral)
    }
}
