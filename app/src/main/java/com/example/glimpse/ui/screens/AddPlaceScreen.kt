package com.example.glimpse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Map
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.glimpse.firebase.Diag
import com.example.glimpse.ui.designsystem.*
import kotlinx.coroutines.delay
import com.example.glimpse.Location.RequestLocationPermission
import com.example.glimpse.places.PlaceSearchRepository
import com.example.glimpse.places.PlaceSearchResult
import com.example.glimpse.Location.LocationRepository

data class PlaceSearchItem(
    val name: String,
    val address: String
)

/** Find a place by name, use where you are, or drop a pin on the map. */
@Composable
fun AddPlaceScreen(
    onBack: () -> Unit = {},
    onUseCurrentLocation: (latitude: Double?, longitude: Double?) -> Unit = { _, _ -> },
    onPickOnMap: () -> Unit = {},
    onPlaceSelected: (PlaceSearchResult) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var lat by remember { mutableStateOf<Double?>(null) }
    var lng by remember { mutableStateOf<Double?>(null) }

    val context = LocalContext.current
    val searchRepository = remember { PlaceSearchRepository() }
    val locationRepository = remember { LocationRepository(context) }

    RequestLocationPermission(
        onPermissionGranted = {
            locationRepository.getCurrentLocation { location ->
                lat = location?.latitude
                lng = location?.longitude
            }
        }
    )

    LaunchedEffect(query, retry) {
        if (query.trim().length < 2) {
            results = emptyList(); searching = false; searchError = null
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        searchError = null
        searchRepository.searchPlaces(
            query = query,
            latitude = lat,
            longitude = lng,
            onResult = { results = it; searching = false },
            onFailure = { results = emptyList(); searching = false; searchError = Diag.friendly(it) }
        )
    }

    GlimpseScaffold(title = "Add a place", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            GlimpseField(
                value = query,
                onValueChange = { query = it },
                label = "Search for a place",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            GroupedCard {
                HubRow(Icons.Rounded.MyLocation, "Use my current location", "Save where you are right now",
                    onClick = { onUseCurrentLocation(lat, lng) })
                HubRow(Icons.Rounded.Map, "Choose on the map", "Move the pin to the exact spot",
                    onClick = onPickOnMap, showDivider = false)
            }
            when {
                searching -> SkeletonList(count = 3)
                searchError != null -> ErrorState(
                    message = searchError ?: "",
                    onRetry = { retry++ }
                )
                results.isNotEmpty() -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(results, key = { it.id }) { place ->
                        GlimpseCard(onClick = { onPlaceSelected(place) }) {
                            GlimpseListRow(
                                title = place.name,
                                subtitle = place.address,
                                leading = { GlimpseIconBadge(Icons.Rounded.LocationOn) }
                            )
                        }
                    }
                }
                query.trim().length >= 2 -> EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No places found",
                    message = "Try a different name, or choose the spot on the map."
                )
                else -> EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "Search for a place",
                    message = "Home, college, work, a friend's house. You can also pick a spot on the map."
                )
            }
        }
    }
}
