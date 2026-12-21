package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.theme.GlimpseTheme
import com.example.glimpse.ui.theme.rememberGlimpseHaptics

/** The five root destinations. The centre slot is the safety hub, shown as the SOS button. */
enum class MainTab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    Map("home", "Map", Icons.Outlined.Map, Icons.Rounded.Map),
    People("people", "People", Icons.Outlined.People, Icons.Rounded.People),
    Safety("safetyHub", "Safety", Icons.Rounded.GppMaybe, Icons.Rounded.GppMaybe),
    Places("places", "Places", Icons.Outlined.Place, Icons.Rounded.Place),
    Me("profile", "Me", Icons.Outlined.Person, Icons.Rounded.Person);

    companion object {
        val rootRoutes: Set<String> = values().map { it.route }.toSet()
    }
}

/**
 * Bottom navigation shared by every root screen. Tap selects a tab; the centre button opens the
 * safety hub on tap and runs [onSosLongPress] on press-and-hold (the map uses it to start SOS).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlimpseBottomBar(
    selectedRoute: String?,
    onSelect: (MainTab) -> Unit,
    onSosLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = c.surface,
        border = BorderStroke(1.dp, c.hairline),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MainTab.values().forEach { tab ->
                val selected = selectedRoute == tab.route
                if (tab == MainTab.Safety) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Surface(
                            modifier = Modifier
                                .offset(y = (-10).dp)
                                .size(60.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = { haptics.press(); onSelect(tab) },
                                    onLongClick = { haptics.press(); onSosLongPress() }
                                )
                                .semantics {
                                    contentDescription =
                                        "Safety. Tap to open safety tools. On the map, press and hold to start an SOS."
                                },
                            shape = CircleShape,
                            color = c.safety,
                            border = BorderStroke(4.dp, c.surface),
                            shadowElevation = 6.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(tab.icon, contentDescription = null, tint = c.onSafety, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                } else {
                    val tint = if (selected) c.accent else c.textSecondary
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .selectable(selected = selected, role = Role.Tab) {
                                if (!selected) { haptics.tick(); onSelect(tab) }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}
