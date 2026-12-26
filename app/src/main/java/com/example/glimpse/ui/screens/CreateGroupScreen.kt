package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.firebase.Diag
import com.example.glimpse.firebase.ServerClock
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.GlimpseGroup
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth
import java.util.UUID

private val groupTypes = listOf("Family", "Friends", "College", "Work", "Trips")

/** Name a group and pick what kind it is. You add people on the next screen. */
@Composable
fun CreateGroupScreen(
    onBack: () -> Unit,
    onGroupCreated: (GlimpseGroup) -> Unit,
    groupsViewModel: GroupsViewModel
) {
    val c = GlimpseTheme.colors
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

    GlimpseScaffold(
        title = "Create group",
        onBack = onBack,
        bottomBar = {
            GlimpseButton(
                text = "Create group",
                loading = isCreating,
                enabled = groupName.trim().isNotEmpty() && !isCreating,
                onClick = { create() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (errorMessage != null) {
                InlineBanner(text = errorMessage ?: "", tone = GlimpseTone.Safety)
            }
            GlimpseField(
                value = groupName,
                onValueChange = { groupName = it.take(40); errorMessage = null },
                label = "Group name"
            )
            Text("Type", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groupTypes.forEach { type ->
                    GlimpseChoicePill(text = type, selected = selectedType == type) { selectedType = type }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "You will be the only member to start. After creating it you can add people you are already connected to, and each person chooses what they share with the group.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
    }
}
