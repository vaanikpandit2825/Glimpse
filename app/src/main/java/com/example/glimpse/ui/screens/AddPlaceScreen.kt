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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.glimpse.Location.LocationRepository
import com.example.glimpse.Location.RequestLocationPermission
import com.example.glimpse.firebase.Diag
import com.example.glimpse.places.PlaceSearchRepository
import com.example.glimpse.places.PlaceSearchResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val GlimpseNavy: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textPrimary else Color(0xFF101E2B)
private val GlimpseBlue: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accent else Color(0xFF0077BE)
private val GlimpseBlueLight: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.accentSoft else Color(0xFFDFEFF8)
private val GlimpseTextGray: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.textSecondary else Color(0xFF53677B)
private val GlimpseBackground: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.canvas else Color(0xFFF5F8FC)
private val GlimpseBorder: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.hairlineStrong else Color(0xFFE2EAF1)
private val GlimpseSurface: Color
    @Composable @ReadOnlyComposable get() = if (GlimpseTheme.colors.isDark) GlimpseTheme.colors.surface else Color.White

data class PlaceSearchItem(
    val name: String,
    val address: String
)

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
    var requestVersion by remember { mutableIntStateOf(0) }
    var lat by remember { mutableStateOf<Double?>(null) }
    var lng by remember { mutableStateOf<Double?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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

    fun updateQuery(value: String) {
        if (query == value) return
        query = value
        requestVersion++
        results = emptyList()
        searchError = null
        searching = query.trim().length >= 2
    }

    LaunchedEffect(query, requestVersion) {
        val requestedQuery = query.trim()
        val version = requestVersion
        if (requestedQuery.length < 2) {
            results = emptyList()
            searching = false
            searchError = null
            return@LaunchedEffect
        }

        searching = true
        searchError = null
        delay(400)

        searchRepository.searchPlaces(
            query = requestedQuery,
            latitude = lat,
            longitude = lng,
            onResult = { matches ->
                scope.launch {
                    if (version == requestVersion && query.trim() == requestedQuery) {
                        results = matches
                        searching = false
                    }
                }
            },
            onFailure = { exception ->
                scope.launch {
                    if (version == requestVersion && query.trim() == requestedQuery) {
                        results = emptyList()
                        searching = false
                        searchError = Diag.friendly(exception)
                    }
                }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize().background(coastalCanvasBrush()),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = GlimpseNavy
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "G L I M P S E",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                    color = GlimpseNavy
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Add a place",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = GlimpseNavy
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Find somewhere you want to keep close.",
                fontSize = 15.sp,
                color = GlimpseTextGray
            )

            Spacer(modifier = Modifier.height(22.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { updateQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GlimpseBlue,
                    unfocusedBorderColor = GlimpseBorder,
                    focusedTextColor = GlimpseNavy,
                    unfocusedTextColor = GlimpseNavy,
                    cursorColor = GlimpseBlue
                ),
                placeholder = {
                    Text(
                        text = "Search places",
                        color = GlimpseTextGray
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = GlimpseNavy
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                updateQuery("")
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = GlimpseTextGray
                            )
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                QuickAction(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.LocationOn,
                    title = "Use current location",
                    subtitle = "Use your location",
                    onClick = { onUseCurrentLocation(lat, lng) }
                )

                QuickAction(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Map,
                    title = "Pick on map",
                    subtitle = "Choose manually",
                    onClick = onPickOnMap
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            if (searching) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = GlimpseBlue,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Searching...",
                            fontSize = 14.sp,
                            color = GlimpseTextGray
                        )
                    }
                }

            } else if (searchError != null) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = searchError ?: "Couldn't search for places",
                            fontSize = 14.sp,
                            color = GlimpseTextGray,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        TextButton(
                            onClick = {
                                searching = true
                                searchError = null
                                requestVersion++
                            }
                        ) {
                            Text("Retry", color = GlimpseBlue)
                        }
                    }
                }

            } else if (results.isNotEmpty()) {

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {

                    Text(
                        text = "Matched locations",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GlimpseTextGray
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(results) { place ->

                            SearchResultItem(
                                place = place,
                                onClick = {
                                    onPlaceSelected(place)
                                }
                            )
                        }
                    }
                }

            } else if (query.trim().length >= 2) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No places found",
                        fontSize = 14.sp,
                        color = GlimpseTextGray
                    )
                }

            } else {

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(GlimpseBlueLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Place,
                                contentDescription = null,
                                tint = GlimpseBlue,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Search for a place",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GlimpseNavy
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Or choose a location directly on the map.",
                            fontSize = 13.sp,
                            color = GlimpseTextGray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(GlimpseSurface)
            .border(
                width = 1.dp,
                color = GlimpseBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = 14.dp,
                vertical = 13.dp
            )
    ) {

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = GlimpseBlue,
            modifier = Modifier.size(21.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = GlimpseNavy
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = GlimpseTextGray
        )
    }
}

@Composable
private fun SearchResultItem(
    place: PlaceSearchResult,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(
                horizontal = 10.dp,
                vertical = 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(GlimpseBlueLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Place,
                contentDescription = null,
                tint = GlimpseBlue,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = place.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = GlimpseNavy
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = place.address,
                fontSize = 12.sp,
                color = GlimpseTextGray
            )
        }
    }
}
