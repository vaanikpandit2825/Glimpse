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
    Box(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 3.dp).height(83.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(66.dp),
            color = c.surface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, c.hairline),
            shadowElevation = 8.dp
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                MainTab.values().forEach { tab ->
                    if (tab == MainTab.Safety) {
                        Spacer(Modifier.weight(1.15f))
                    } else {
                        val selected = selectedRoute == tab.route
                        val tint = if (selected) (if (c.isDark) c.accent else Color(0xFF4F46E5)) else c.textSecondary
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .selectable(selected = selected, role = Role.Tab) {
                                    if (!selected) { haptics.tick(); onSelect(tab) }
                                }.padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                Modifier.size(width = 44.dp, height = 28.dp).clip(CircleShape)
                                    .background(if (selected) (if (c.isDark) c.accentSoft else Color(0xFFEDEBFF)) else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (selected) tab.selectedIcon else tab.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                            }
                            Text(tab.label, color = tint, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
                        }
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).size(70.dp)
                .clip(CircleShape).combinedClickable(
                    role = Role.Button,
                    onClick = { haptics.press(); onSelect(MainTab.Safety) },
                    onLongClick = { haptics.press(); onSosLongPress() }
                ).semantics { contentDescription = "Emergency SOS. Tap to open Safety; press and hold to start SOS on the map." },
            color = c.safety, shape = CircleShape,
            border = BorderStroke(4.dp, c.surface), shadowElevation = 10.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(MainTab.Safety.icon, contentDescription = null, tint = c.onSafety, modifier = Modifier.size(34.dp))
            }
        }
    }
}
