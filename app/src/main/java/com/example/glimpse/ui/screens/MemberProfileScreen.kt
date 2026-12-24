package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.model.GroupMember
import com.example.glimpse.ui.designsystem.GlimpseAvatar
import com.example.glimpse.ui.designsystem.GlimpseChip
import com.example.glimpse.ui.designsystem.GlimpseScaffold
import com.example.glimpse.ui.designsystem.GlimpseTone
import com.example.glimpse.ui.theme.GlimpseTheme

@Composable
fun MemberProfileScreen(
    member: GroupMember,
    onBack: () -> Unit
) {
    val c = GlimpseTheme.colors
    val displayName = member.name.ifBlank { "GLIMPSE member" }
    GlimpseScaffold(title = "Profile", onBack = onBack) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlimpseAvatar(name = displayName, photoUrl = member.profilePhotoUrl.ifBlank { null }, size = 128.dp)
            Spacer(Modifier.height(8.dp))
            Text(displayName, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            GlimpseChip(text = "GLIMPSE member", tone = GlimpseTone.Accent)
            Text(
                "You can see a member's location only if they share it with you.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
    }
}
