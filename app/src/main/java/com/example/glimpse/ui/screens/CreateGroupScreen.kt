package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CardTravel
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import java.util.UUID

private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val Background: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val GroupCreateSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White

@Composable
fun CreateGroupScreen(
    onBack: () -> Unit,
    onGroupCreated: (GlimpseGroup) -> Unit,
    groupsViewModel: GroupsViewModel
) {
    var groupName by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("Friends") }
    var isCreating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun create() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            errorMessage = "Please log in to create a group."
            return
        }
        val name = groupName.trim()
        if (name.isEmpty() || isCreating) return
        isCreating = true
        errorMessage = null
        val group = GlimpseGroup(
            id = UUID.randomUUID().toString(),
            name = name,
            type = selectedType,
            createdBy = uid,
            createdAt = ServerClock.now(),
            members = mapOf(uid to true)
        )
        groupsViewModel.createGroup(
            group = group,
            onSuccess = { isCreating = false; onGroupCreated(group) },
            onFailure = { isCreating = false; errorMessage = Diag.friendly(it) }
        )
    }

    val groupTypes = listOf(
        CreateGroupTypeOption(
            type = "Family",
            icon = Icons.Default.FamilyRestroom
        ),
        CreateGroupTypeOption(
            type = "Friends",
            icon = Icons.Default.Groups
        ),
        CreateGroupTypeOption(
            type = "College",
            icon = Icons.Default.School
        ),
        CreateGroupTypeOption(
            type = "Work",
            icon = Icons.Default.BusinessCenter
        ),
        CreateGroupTypeOption(
            type = "Trips",
            icon = Icons.Default.CardTravel
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = 14.dp,
                        bottom = 20.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(GroupCreateSurface)
                        .clickable(enabled = !isCreating) { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(
                    modifier = Modifier.width(14.dp)
                )

                Text(
                    text = "Create group",
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp)
            ) {
                Text(
                    text = "Group name",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                OutlinedTextField(
                    value = groupName,
                    onValueChange = {
                        groupName = it.take(40)
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCreating,
                    placeholder = {
                        Text(
                            text = "Group name",
                            color = TextSecondary.copy(alpha = 0.55f)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp)
                )

                Spacer(
                    modifier = Modifier.height(24.dp)
                )

                Text(
                    text = "Type",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                Spacer(
                    modifier = Modifier.height(12.dp)
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GroupTypeCard(
                            option = groupTypes[0],
                            enabled = !isCreating,
                            selected = selectedType == groupTypes[0].type,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedType = groupTypes[0].type
                            }
                        )

                        GroupTypeCard(
                            option = groupTypes[1],
                            enabled = !isCreating,
                            selected = selectedType == groupTypes[1].type,
                            modifier = Modifier.weight(1.45f),
                            onClick = {
                                selectedType = groupTypes[1].type
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GroupTypeCard(
                            option = groupTypes[2],
                            enabled = !isCreating,
                            selected = selectedType == groupTypes[2].type,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedType = groupTypes[2].type
                            }
                        )

                        GroupTypeCard(
                            option = groupTypes[3],
                            enabled = !isCreating,
                            selected = selectedType == groupTypes[3].type,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedType = groupTypes[3].type
                            }
                        )

                        GroupTypeCard(
                            option = groupTypes[4],
                            enabled = !isCreating,
                            selected = selectedType == groupTypes[4].type,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedType = groupTypes[4].type
                            }
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = "You will be the only member to start. Add your connections after creating the group. Everyone chooses what they share.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = TextSecondary
                )

            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        if (groupName.trim().isNotEmpty() && !isCreating) {
                            GlimpseBlue
                        } else {
                            if (GlimpseTheme.colors.isDark) GroupCreateSurface else Color(0xFFB8C7D1)
                        }
                    )
                    .clickable(
                        enabled = groupName.trim().isNotEmpty() && !isCreating
                    ) { create() },
                contentAlignment = Alignment.Center
            ) {
                if (isCreating) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(23.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Create group",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(
                            modifier = Modifier.width(12.dp)
                        )

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(19.dp))
                                .background(
                                    Color.White.copy(alpha = 0.18f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowForwardIos,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class CreateGroupTypeOption(
    val type: String,
    val icon: ImageVector
)

@Composable
private fun GroupTypeCard(
    option: CreateGroupTypeOption,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(96.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) {
                    if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)
                } else {
                    GroupCreateSurface.copy(alpha = 0.7f)
                }
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    GlimpseBlue
                } else {
                    if (GlimpseTheme.colors.isDark) TextSecondary.copy(alpha = 0.3f) else Color(0xFFE4E9ED)
                },
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = option.type,
                tint = if (selected) {
                    GlimpseBlue
                } else {
                    if (GlimpseTheme.colors.isDark) TextSecondary else Color(0xFF45627D)
                },
                modifier = Modifier.size(25.dp)
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Text(
                text = option.type,
                fontSize = 13.sp,
                fontWeight = if (selected) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Medium
                },
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
        }
    }
}
