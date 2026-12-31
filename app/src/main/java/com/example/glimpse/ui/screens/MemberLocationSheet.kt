package com.example.glimpse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.glimpse.domain.Freshness
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.model.GroupMember
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.model.UserLocation
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val GlimpseBlue = Color(0xFF0077BE)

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
    val primary = if (c.isDark) c.accent else GlimpseBlue
    val muted = if (c.isDark) c.textSecondary else Color.Gray
    val currentUid = FirebaseAuth.getInstance().currentUser?.uid
    val isMe = currentUid != null && currentUid == member.uid
    val canViewProfile = isMe || permissions.profile
    val canViewLocation = isMe || permissions.location
    val displayName = if (canViewProfile) member.name.ifBlank { "GLIMPSE member" } else "Group member"
    var nowMs by remember(location.timestamp) { mutableStateOf(ServerClock.synchronizedNow()) }

    LaunchedEffect(location.timestamp, canViewLocation) {
        if (canViewLocation) {
            while (true) {
                nowMs = ServerClock.synchronizedNow()
                delay(10_000L)
            }
        }
    }

    val age = Freshness.age(nowMs, location.timestamp)
    val freshness = Freshness.of(age)
    val isLive = canViewLocation && freshness == Freshness.LIVE
    val locationStatus = if (canViewLocation) Freshness.label(age) else "Location not shared"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.isDark) c.surface else Color.White,
        contentColor = if (c.isDark) c.textPrimary else Color(0xFF101E2B),
        shape = RoundedCornerShape(
            topStart = 28.dp,
            topEnd = 28.dp
        ),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(
                        width = 40.dp,
                        height = 4.dp
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (c.isDark) c.textSecondary else Color.LightGray)
            )
        }
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = 24.dp
                )
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(
                            primary.copy(alpha = 0.12f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (canViewProfile && member.profilePhotoUrl.isNotBlank()) {
                        AsyncImage(
                            model = member.profilePhotoUrl,
                            contentDescription = "Profile photo",
                            modifier = Modifier.size(58.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = displayName.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.size(14.dp)
                )

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(
                        modifier = Modifier.height(3.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isLive) {
                                        primary
                                    } else {
                                        muted
                                    }
                                )
                        )

                        Spacer(
                            modifier = Modifier.size(6.dp)
                        )

                        Text(
                            text = locationStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isLive) {
                                primary
                            } else {
                                muted
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = muted
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(24.dp)
            )

            Text(
                text = "Location",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            primary.copy(alpha = 0.10f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = primary
                    )
                }

                Spacer(
                    modifier = Modifier.size(12.dp)
                )

                Column {
                    Text(
                        text = when {
                            !canViewLocation -> "Location not shared"
                            freshness == Freshness.UNKNOWN -> "No location available"
                            else -> placeName?.takeIf { it.isNotBlank() } ?: if (isLive) "Recent location" else "Last known location"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )

                    if (canViewLocation && freshness != Freshness.UNKNOWN) {
                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = Freshness.elapsedLabel(age)?.let { "Updated $it" } ?: "Update time unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
                        )
                    }
                }
            }

            Spacer(
                modifier = Modifier.height(24.dp)
            )

            HorizontalDivider(
                color = if (c.isDark) c.hairlineStrong else Color(0xFFEAEAEA)
            )

            Spacer(
                modifier = Modifier.height(20.dp)
            )

            Text(
                text = "Sharing",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            SharingRow(
                title = "Current location",
                enabled = permissions.location
            )

            SharingRow(
                title = "Previous locations",
                enabled = permissions.locationHistory
            )

            SharingRow(
                title = "Name & profile",
                enabled = permissions.profile
            )

            Spacer(
                modifier = Modifier.height(22.dp)
            )

            if (canViewProfile) {
                Button(
                    onClick = onViewProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primary,
                        contentColor = if (c.isDark) c.onAccent else Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null
                    )

                    Spacer(
                        modifier = Modifier.size(8.dp)
                    )

                    Text(
                        text = "View profile",
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(
                modifier = Modifier.height(10.dp)
            )

            Spacer(
                modifier = Modifier.height(4.dp)
            )
        }
    }
}

@Composable
private fun SharingRow(
    title: String,
    enabled: Boolean
) {
    val c = GlimpseTheme.colors
    val primary = if (c.isDark) c.accent else GlimpseBlue
    val muted = if (c.isDark) c.textSecondary else Color.Gray
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    if (enabled) {
                        primary
                    } else {
                        if (c.isDark) c.textSecondary else Color.LightGray
                    }
                )
        )

        Spacer(
            modifier = Modifier.size(12.dp)
        )

        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )

        Text(
            text = if (enabled) "Shared" else "Not shared",
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) {
                primary
            } else {
                muted
            }
        )
    }
}
