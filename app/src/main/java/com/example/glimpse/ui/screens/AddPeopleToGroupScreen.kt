package com.example.glimpse.ui.screens

import com.example.glimpse.ui.designsystem.coastalCanvasBrush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.glimpse.connection.ConnectionRequestViewModel
import com.example.glimpse.firebase.Diag
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.ConnectionRequest
import com.example.glimpse.ui.theme.GlimpseTheme
import com.google.firebase.auth.FirebaseAuth

private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val AddPeopleSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White
private val AddPeopleText: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val AddPeopleMuted: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val AddPeopleBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary.copy(alpha = 0.25f) else Color(0xFFE2EAF1)

@Composable
fun AddPeopleToGroupScreen(
    groupId: String,
    onBack: () -> Unit,
    onPeopleAdded: () -> Unit,
    connectionViewModel: ConnectionRequestViewModel = viewModel(),
    groupsViewModel: GroupsViewModel = viewModel()
) {
    var connections by remember(groupId) { mutableStateOf<List<ConnectionRequest>?>(null) }
    var existing by remember(groupId) { mutableStateOf<Set<String>>(emptySet()) }
    var membersLoaded by remember(groupId) { mutableStateOf(false) }
    var selectedUids by remember(groupId) { mutableStateOf<Set<String>>(emptySet()) }
    var searchQuery by remember { mutableStateOf("") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var addError by remember { mutableStateOf<String?>(null) }
    var isAdding by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        active = true
        onDispose { active = false }
    }

    LaunchedEffect(groupId, attempt) {
        loadError = null
        addError = null
        connections = null
        membersLoaded = false
        val request = attempt
        val me = FirebaseAuth.getInstance().currentUser?.uid
        if (me == null) {
            loadError = "Please log in to add group members."
            return@LaunchedEffect
        }
        groupsViewModel.getGroup(
            uid = me,
            onSuccess = { groups ->
                if (request != attempt || !active) return@getGroup
                val group = groups.firstOrNull { it.id == groupId }
                if (group == null) {
                    loadError = "This group no longer exists, or you are not in it."
                } else {
                    existing = group.members.filterValues { it }.keys
                    selectedUids = selectedUids - existing
                    membersLoaded = true
                }
            },
            onFailure = {
                if (request == attempt && active) loadError = Diag.friendly(it)
            }
        )
        connectionViewModel.getConnections(
            onResult = {
                if (request == attempt && active) {
                    connections = it.sortedBy { person -> person.name.lowercase() }
                    selectedUids = selectedUids.intersect(it.map { person -> person.senderUid }.toSet())
                }
            },
            onFailure = {
                if (request == attempt && active) loadError = Diag.friendly(it)
            }
        )
    }

    val list = connections.orEmpty()
    val isLoading = connections == null || !membersLoaded
    val filteredConnections = list.filter {
        searchQuery.isBlank() || it.name.contains(searchQuery.trim(), ignoreCase = true)
    }
    val eligible = selectedUids - existing

    fun toggleSelection(uid: String) {
        if (isAdding || isLoading || loadError != null || uid in existing) return
        selectedUids = if (uid in selectedUids) selectedUids - uid else selectedUids + uid
        addError = null
    }

    fun addSelectedPeople() {
        if (isAdding || isLoading || loadError != null) return
        val targets = (selectedUids - existing).toList()
        if (targets.isEmpty()) return
        isAdding = true
        addError = null
        var successes = 0
        var failures = 0
        var firstError: String? = null

        fun addNext(index: Int) {
            if (index == targets.size) {
                isAdding = false
                if (failures == 0) {
                    if (active) onPeopleAdded()
                } else {
                    addError = "$successes added, $failures failed. Retry the remaining people. ${firstError.orEmpty()}"
                }
                return
            }
            val uid = targets[index]
            groupsViewModel.addMemberToGroup(
                uid = uid,
                groupId = groupId,
                onSuccess = {
                    successes++
                    existing = existing + uid
                    selectedUids = selectedUids - uid
                    addNext(index + 1)
                },
                onFailure = {
                    failures++
                    if (firstError == null) firstError = Diag.friendly(it)
                    addNext(index + 1)
                }
            )
        }
        addNext(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(coastalCanvasBrush())
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = !isAdding
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = AddPeopleText
                )
            }

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Add people",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AddPeopleText
                )

                Text(
                    text = "Choose people to add to your group",
                    fontSize = 11.sp,
                    color = GlimpseBlue
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            enabled = !isAdding,
            onValueChange = {
                searchQuery = it
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 18.dp,
                    vertical = 8.dp
                ),
            singleLine = true,
            placeholder = {
                Text(
                    text = "Search people",
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = GlimpseBlue
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GlimpseBlue,
                unfocusedBorderColor = AddPeopleBorder
            )
        )

        when {
            loadError != null -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(loadError.orEmpty(), fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { attempt++ }) { Text("Retry", color = GlimpseBlue) }
                }
            }
            isLoading -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = GlimpseBlue
                    )
                }
            }

            list.isEmpty() -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    EmptyGroupPeopleState()
                }
            }

            filteredConnections.isEmpty() -> {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No people found",
                        fontSize = 15.sp,
                        color = AddPeopleMuted
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        horizontal = 18.dp,
                        vertical = 8.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = "${list.size} connections",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = AddPeopleMuted,
                            modifier = Modifier.padding(
                                bottom = 2.dp
                            )
                        )
                    }

                    items(
                        items = filteredConnections,
                        key = { it.senderUid }
                    ) { connection ->

                        PersonSelectionItem(
                            connection = connection,
                            selected = connection.senderUid in eligible,
                            inGroup = connection.senderUid in existing,
                            enabled = !isAdding && connection.senderUid !in existing,
                            onClick = {
                                toggleSelection(
                                    connection.senderUid
                                )
                            }
                        )
                    }
                }
            }
        }

        if (!isLoading && loadError == null && list.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AddPeopleSurface)
                    .padding(
                        horizontal = 18.dp,
                        vertical = 14.dp
                    )
            ) {
                if (addError != null) {
                    Text(
                        text = addError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text(
                    text = if (eligible.isEmpty()) {
                        "Select people to continue"
                    } else {
                        "${eligible.size} selected"
                    },
                    fontSize = 12.sp,
                    color = AddPeopleMuted,
                    modifier = Modifier.padding(
                        bottom = 8.dp
                    )
                )

                Button(
                    onClick = {
                        addSelectedPeople()
                    },
                    enabled =
                        eligible.isNotEmpty() &&
                                !isAdding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GlimpseBlue,
                        disabledContainerColor = if (GlimpseTheme.colors.isDark) AddPeopleBorder else Color(0xFFD5DEE4)
                    )
                ) {
                    if (isAdding) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text =
                                if (eligible.isEmpty()) {
                                    "Add people"
                                } else {
                                    "Add people (${eligible.size})"
                                },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonSelectionItem(
    connection: ConnectionRequest,
    selected: Boolean,
    inGroup: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) {
                    GlimpseBlue.copy(alpha = 0.06f)
                } else {
                    AddPeopleSurface
                }
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    GlimpseBlue.copy(alpha = 0.35f)
                } else {
                    AddPeopleBorder
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = 14.dp,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (connection.profilePhotoUrl.isNotEmpty()) {
            AsyncImage(
                model = connection.profilePhotoUrl,
                contentDescription = "Profile photo",
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    modifier = Modifier.size(27.dp),
                    tint = GlimpseBlue
                )
            }
        }

        Spacer(
            modifier = Modifier.width(12.dp)
        )

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = connection.name.ifEmpty {
                    "Unknown user"
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = AddPeopleText
            )

            Spacer(
                modifier = Modifier.height(3.dp)
            )

            Text(
                text = if (inGroup) "Already in group" else "Connected",
                fontSize = 11.sp,
                color = AddPeopleMuted
            )
        }

        if (inGroup) {
            Text(
                text = "In group",
                color = AddPeopleMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        } else Box(
            modifier = Modifier
                .size(25.dp)
                .clip(CircleShape)
                .background(
                    if (selected) {
                        GlimpseBlue
                    } else {
                        Color.Transparent
                    }
                )
                .border(
                    width = 1.5.dp,
                    color = if (selected) {
                        GlimpseBlue
                    } else {
                        Color(0xFFB7C2C9)
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    modifier = Modifier.size(16.dp),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun EmptyGroupPeopleState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .border(
                    width = 1.dp,
                    color = GlimpseBlue.copy(alpha = 0.20f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = GlimpseBlue
            )
        }

        Spacer(
            modifier = Modifier.height(22.dp)
        )

        Text(
            text = "No connections yet",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = AddPeopleText
        )

        Spacer(
            modifier = Modifier.height(8.dp)
        )

        Text(
            text = "Connect with people on GLIMPSE before adding them to a group.",
            fontSize = 13.sp,
            color = AddPeopleMuted
        )
    }
}
