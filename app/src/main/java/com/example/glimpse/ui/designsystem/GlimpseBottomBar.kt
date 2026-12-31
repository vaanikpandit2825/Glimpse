package com.example.glimpse.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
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
    Row(
        modifier = modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.weight(1f).height(62.dp),
            color = c.surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(34.dp),
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = if (c.isDark) 0.dp else 4.dp
        ) {
            Row(Modifier.fillMaxSize().padding(3.dp)) {
                CoastalNavItem(MainTab.Map, selectedRoute, onSelect, Modifier.weight(1f))
                CoastalNavItem(MainTab.People, selectedRoute, onSelect, Modifier.weight(1f))
            }
        }
        Box(
            modifier = Modifier.size(width = 62.dp, height = 68.dp)
                .combinedClickable(
                    role = Role.Button,
                    onClick = { haptics.press(); onSelect(MainTab.Safety) },
                    onLongClick = { haptics.press(); onSosLongPress() }
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = "Emergency SOS. Tap to open Safety; press and hold for SOS on the map."
                },
            contentAlignment = Alignment.Center
        ) {
            if (selectedRoute == MainTab.Safety.route) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(c.safetySoft))
            }
            CoastalShield(Modifier.size(width = 58.dp, height = 64.dp), 13.sp)
        }
        Surface(
            modifier = Modifier.weight(1f).height(62.dp),
            color = c.surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(34.dp),
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = if (c.isDark) 0.dp else 4.dp
        ) {
            Row(Modifier.fillMaxSize().padding(3.dp)) {
                CoastalNavItem(MainTab.Places, selectedRoute, onSelect, Modifier.weight(1f))
                CoastalNavItem(MainTab.Me, selectedRoute, onSelect, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CoastalNavItem(
    tab: MainTab,
    selectedRoute: String?,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = GlimpseTheme.colors
    val haptics = rememberGlimpseHaptics()
    val selected = selectedRoute == tab.route
    val tint = if (selected) c.accent else c.textSecondary
    Column(
        modifier = modifier.fillMaxSize().clip(RoundedCornerShape(27.dp))
            .background(if (selected) c.accentSoft else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab) {
                if (!selected) { haptics.tick(); onSelect(tab) }
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(if (selected) tab.selectedIcon else tab.icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(tab.label, color = tint, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}
