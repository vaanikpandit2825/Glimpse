package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.glimpse.ui.designsystem.*
import com.example.glimpse.ui.theme.GlimpseTheme
import kotlin.math.roundToInt
import com.example.glimpse.places.PlaceSearchResult
import com.example.glimpse.model.SavedPlace

private val categories = listOf("Home", "Work", "College", "Gym", "Custom")

/** Name, category and alert radius for a place. Save failures are shown here instead of being swallowed. */
@Composable
fun PlaceDetailsScreen(
    place: PlaceSearchResult,
    existingPlace: SavedPlace? = null,
    onBack: () -> Unit = {},
    saving: Boolean = false,
    error: String? = null,
    onSave: (name: String, type: String, radius: Double) -> Unit = { _, _, _ -> }
) {
    val c = GlimpseTheme.colors
    var placeName by remember { mutableStateOf(existingPlace?.name ?: place.name) }
    var selectedType by remember { mutableStateOf(existingPlace?.type ?: "Custom") }
    var radius by remember { mutableFloatStateOf(existingPlace?.radius?.toFloat() ?: 200f) }

    GlimpseScaffold(
        title = if (existingPlace != null) "Edit place" else "Place details",
        onBack = onBack,
        bottomBar = {
            GlimpseButton(
                text = if (existingPlace != null) "Save changes" else "Save place",
                loading = saving,
                enabled = placeName.trim().isNotEmpty() && !saving,
                onClick = { onSave(placeName.trim(), selectedType, radius.toDouble()) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (error != null) InlineBanner(text = error, tone = GlimpseTone.Safety)
            if (place.address.isNotBlank()) {
                Text(place.address, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            GlimpseField(value = placeName, onValueChange = { placeName = it.take(40) }, label = "Place name")

            Text("Category", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { type ->
                    GlimpseChoicePill(text = type, selected = selectedType == type) { selectedType = type }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Alert radius", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                Text(formatRadius(radius), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            }
            Slider(
                value = radius,
                onValueChange = { radius = it },
                valueRange = 50f..1000f,
                steps = 18,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.surfaceSunken
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Arrival and departure alerts, Safe Journey and meet-ups treat you as being at this place when you are inside this circle. Smaller is more precise; larger is more forgiving of GPS drift.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }
    }
}

private fun formatRadius(radius: Float): String =
    if (radius >= 1000f) "1 km" else "${radius.roundToInt()} m"
