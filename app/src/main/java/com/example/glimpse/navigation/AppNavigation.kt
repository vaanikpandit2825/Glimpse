package com.example.glimpse.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.glimpse.auth.AuthRepository
import com.example.glimpse.auth.EmailOtpBackend
import com.example.glimpse.auth.EmailOtpScreen
import com.example.glimpse.firebase.FCMTokenRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.glimpse.ui.designsystem.GlimpseBottomBar
import com.example.glimpse.ui.designsystem.MainTab
import com.example.glimpse.ui.screens.ConnectionDetailScreen
import com.example.glimpse.ui.screens.PeopleHubScreen
import com.example.glimpse.ui.screens.PlacesHubScreen
import com.example.glimpse.ui.screens.SafetyHubScreen
import com.example.glimpse.ui.theme.GlimpseTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.example.glimpse.Location.LocationRepository
import com.example.glimpse.Location.RequestLocationPermission
import com.example.glimpse.auth.LoginScreen
import com.example.glimpse.auth.SignupScreen
import com.example.glimpse.groups.GroupsViewModel
import com.example.glimpse.model.SavedPlace
import com.example.glimpse.model.SharingPermissions
import com.example.glimpse.places.PlaceSearchResult
import com.example.glimpse.places.SavedPlaceViewModel
import com.example.glimpse.ui.screens.AddPeopleToGroupScreen
import com.example.glimpse.ui.screens.AddPersonScreen
import com.example.glimpse.ui.screens.AddPlaceScreen
import com.example.glimpse.ui.screens.ConfirmPlaceScreen
import com.example.glimpse.ui.screens.ConnectionRequestScreen
import com.example.glimpse.ui.screens.ConnectionsRequestScreen
import com.example.glimpse.ui.screens.ConnectionsScreen
import com.example.glimpse.ui.screens.CreateGroupScreen
import com.example.glimpse.ui.screens.EditProfileScreen
import com.example.glimpse.ui.screens.GlimpseCodeScreen
import com.example.glimpse.ui.screens.GroupDetailScreen
import com.example.glimpse.ui.screens.GroupMapScreen
import com.example.glimpse.ui.screens.GroupsScreen
import com.example.glimpse.ui.screens.HomeScreen
import com.example.glimpse.ui.screens.PickPlaceOnMapScreen
import com.example.glimpse.ui.screens.PlaceDetailsScreen
import com.example.glimpse.ui.screens.ProfileScreen
import com.example.glimpse.ui.screens.PrivacyControlsScreen
import com.example.glimpse.ui.screens.TripsScreen
import com.example.glimpse.ui.screens.PlaceAlertsScreen
import com.example.glimpse.ui.screens.JourneyScreen
import com.example.glimpse.ui.screens.SpeedAlertsScreen
import com.example.glimpse.ui.screens.MeetupsScreen
import com.example.glimpse.ui.screens.TimelineScreen
import com.example.glimpse.ui.screens.ActivityScreen
import com.example.glimpse.ui.screens.SavedPlacesScreen
import com.example.glimpse.ui.screens.SharingPermissionsScreen
import com.google.firebase.auth.FirebaseAuth
import com.example.glimpse.ui.screens.GroupSharingPermissionsScreen
import com.example.glimpse.model.GroupMember
import com.example.glimpse.ui.screens.MemberProfileScreen
import com.example.glimpse.ui.screens.SafetyScreen
import androidx.compose.runtime.LaunchedEffect
import com.example.glimpse.ui.screens.EmergencyContactsScreen
import com.example.glimpse.ui.screens.AddEmergencyContactScreen
import com.example.glimpse.ui.screens.SosRecipientScreen
import androidx.compose.runtime.DisposableEffect
import com.example.glimpse.firebase.GlimpseMessagingService


@Composable
fun AppNavigation(
    incomingSenderUid: String? = null,
    incomingEventId: String? = null,
    incomingRequestId: Long = 0L,
    onIncomingSosConsumed: (Long) -> Unit = {}
) {
    if (EmailOtpBackend.isEnabledForProject()) {
        val auth = remember { FirebaseAuth.getInstance() }
        var sessionUid by remember { mutableStateOf(auth.currentUser?.uid) }
        var admittedUid by remember { mutableStateOf<String?>(null) }

        DisposableEffect(auth) {
            val listener = FirebaseAuth.AuthStateListener { state ->
                val uid = state.currentUser?.uid
                if (uid != sessionUid) {
                    admittedUid = null
                    sessionUid = uid
                }
                if (state.currentUser?.isEmailVerified != true) admittedUid = null
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }

        val uid = sessionUid
        if (uid == null || admittedUid != uid || auth.currentUser?.uid != uid) {
            StagingAuthGate(
                auth = auth,
                onAdmitted = { verifiedUid ->
                    if (auth.currentUser?.uid == verifiedUid &&
                        auth.currentUser?.isEmailVerified == true
                    ) {
                        sessionUid = verifiedUid
                        admittedUid = verifiedUid
                    }
                }
            )
        } else {
            key(uid) {
                MainAppNavigation(
                    incomingSenderUid = incomingSenderUid,
                    incomingEventId = incomingEventId,
                    incomingRequestId = incomingRequestId,
                    onIncomingSosConsumed = onIncomingSosConsumed
                )
            }
        }
        return
    }

    MainAppNavigation(
        incomingSenderUid = incomingSenderUid,
        incomingEventId = incomingEventId,
        incomingRequestId = incomingRequestId,
        onIncomingSosConsumed = onIncomingSosConsumed
    )
}

@Composable
private fun StagingAuthGate(
    auth: FirebaseAuth,
    onAdmitted: (String) -> Unit
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val latestAdmitted by rememberUpdatedState(onAdmitted)
    val startDestination = remember {
        if (auth.currentUser == null) "login" else "emailOtp"
    }
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var initialRouteChecked by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }

    fun navigateToLogin() {
        navController.navigate("login") {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun exitAccount() {
        if (exiting) return
        exiting = true
        val uid = auth.currentUser?.uid
        scope.launch {
            try {
                if (uid != null) {
                    withTimeoutOrNull(3000L) {
                        suspendCancellableCoroutine<Unit> { continuation ->
                            val done = {
                                if (continuation.isActive) continuation.resume(Unit)
                            }
                            FCMTokenRepository().removeCurrentDeviceToken(
                                onSuccess = { done() },
                                onFailure = { done() }
                            )
                        }
                    }
                    if (auth.currentUser?.uid == uid) auth.signOut()
                }
                navigateToLogin()
            } finally {
                exiting = false
            }
        }
    }

    LaunchedEffect(route) {
        if (route != null && !initialRouteChecked) {
            initialRouteChecked = true
            if (startDestination == "emailOtp" && route != "emailOtp") {
                navController.navigate("emailOtp") {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            } else if (startDestination == "login" && route == "emailOtp") {
                navigateToLogin()
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        composable("login") {
            LoginScreen(navController)
        }
        composable("signup") {
            SignupScreen(navController)
        }
        composable("emailOtp") {
            if (exiting) {
                BackHandler { }
                StagingGateStatus(message = "Signing out...")
            } else {
                StagingVerificationDestination(
                    auth = auth,
                    onAdmitted = { uid -> latestAdmitted(uid) },
                    onExit = ::exitAccount
                )
            }
        }
    }
}

@Composable
private fun StagingVerificationDestination(
    auth: FirebaseAuth,
    onAdmitted: (String) -> Unit,
    onExit: () -> Unit
) {
    val user = auth.currentUser
    val uid = user?.uid
    val latestAdmitted by rememberUpdatedState(onAdmitted)
    val latestExit by rememberUpdatedState(onExit)

    if (user == null || uid == null || user.email.isNullOrBlank()) {
        LaunchedEffect(Unit) { latestExit() }
        StagingGateStatus(message = "Returning to sign in...")
        return
    }

    key(uid, user.email) {
        var verified by remember { mutableStateOf(user.isEmailVerified) }
        var error by remember { mutableStateOf<String?>(null) }
        var attempt by remember { mutableStateOf(0) }
        val repository = remember { AuthRepository() }

        if (!verified) {
            EmailOtpScreen(
                onVerified = { verified = true },
                onExit = onExit
            )
        } else {
            LaunchedEffect(attempt) {
                error = null
                try {
                    val completed = withTimeoutOrNull(30_000L) {
                        suspendCancellableCoroutine<Unit> { continuation ->
                            repository.completeVerifiedAccountSetup(
                                onSuccess = {
                                    if (continuation.isActive) continuation.resume(Unit)
                                },
                                onFailure = {
                                    if (continuation.isActive) continuation.resumeWithException(it)
                                }
                            )
                        }
                        true
                    } ?: false

                    if (!completed) {
                        error = "Account setup is taking longer than expected. Try again."
                    } else if (auth.currentUser?.uid == uid) {
                        latestAdmitted(uid)
                    } else {
                        error = "Your account has changed. Sign in again."
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    if (auth.currentUser?.uid == uid &&
                        auth.currentUser?.isEmailVerified == false
                    ) {
                        verified = false
                    } else {
                        error = "Unable to finish account setup. Check your connection and try again."
                    }
                }
            }

            BackHandler {
                if (error != null) latestExit()
            }

            StagingGateStatus(
                message = error ?: "Preparing your GLIMPSE account...",
                onRetry = if (error != null) ({ attempt++ }) else null,
                onExit = if (error != null) ({ latestExit() }) else null
            )
        }
    }
}

@Composable
private fun StagingGateStatus(
    message: String,
    onRetry: (() -> Unit)? = null,
    onExit: (() -> Unit)? = null
) {
    val blue = Color(0xFF0077BE)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F9FF))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (onRetry == null) {
            CircularProgressIndicator(color = blue)
            Spacer(Modifier.height(18.dp))
        }
        Text(
            text = message,
            color = Color(0xFF151C24),
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = blue, contentColor = Color.White)
            ) {
                Text("Try again")
            }
        }
        if (onExit != null) {
            TextButton(onClick = onExit) {
                Text("Return to sign in", color = blue)
            }
        }
    }
}

@Composable
private fun MainAppNavigation(
    incomingSenderUid: String? = null,
    incomingEventId: String? = null,
    incomingRequestId: Long = 0L,
    onIncomingSosConsumed: (Long) -> Unit = {}
) {

    val navController =
        rememberNavController()

    val context =
        LocalContext.current

    val auth = remember {
        FirebaseAuth.getInstance()
    }

    var authenticatedUid by remember {

        mutableStateOf(
            auth.currentUser?.uid
        )
    }

    val currentBackStackEntry by
    navController.currentBackStackEntryAsState()

    val currentRoute =
        currentBackStackEntry
            ?.destination?.route

    DisposableEffect(auth) {

        val listener =
            FirebaseAuth.AuthStateListener {

                authenticatedUid =
                    it.currentUser?.uid
            }

        auth.addAuthStateListener(listener)

        onDispose {

            auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(
        incomingSenderUid,
        incomingEventId,
        incomingRequestId,
        authenticatedUid,
        currentRoute
    ) {

        val senderUid =
            incomingSenderUid
                ?: return@LaunchedEffect

        val eventId =
            incomingEventId
                ?: return@LaunchedEffect

        val uid =
            authenticatedUid
                ?: return@LaunchedEffect

        val validKey =
            Regex("[A-Za-z0-9_-]{1,128}")

        if (
            !validKey.matches(senderUid) ||
            !validKey.matches(eventId)
        ) {

            onIncomingSosConsumed(
                incomingRequestId
            )

            return@LaunchedEffect
        }

        if (
            currentRoute == null ||
            currentRoute == "login" ||
            currentRoute == "signup"
        ) {
            return@LaunchedEffect
        }

        if (auth.currentUser?.uid != uid) {
            return@LaunchedEffect
        }

        val destination =
            if (senderUid == uid) {
                "safety"
            } else {
                "safety/$senderUid/$eventId"
            }

        navController.navigate(destination) {

            launchSingleTop = true
        }

        GlimpseMessagingService
            .clearSosNotifications(
                context,
                senderUid,
                eventId
            )

        onIncomingSosConsumed(
            incomingRequestId
        )
    }


    var currentLatitude by remember {
        mutableStateOf<Double?>(null)
    }

    var currentLongtitude by remember {
        mutableStateOf<Double?>(null)
    }

    val locationRepository = remember {
        LocationRepository(context)
    }

    val savedPlaceViewModel: SavedPlaceViewModel = viewModel()
    val groupsViewModel: GroupsViewModel = viewModel()

    RequestLocationPermission(
        onPermissionGranted = {
            locationRepository.getCurrentLocation { location ->
                currentLatitude = location?.latitude
                currentLongtitude = location?.longitude
            }
        }
    )

    var placeSaving by remember { mutableStateOf(false) }
    var placeSaveError by remember { mutableStateOf<String?>(null) }
    var selectedPlace by remember {
        mutableStateOf<PlaceSearchResult?>(null)
    }

    var selectedLatitude by remember {
        mutableStateOf<Double?>(null)
    }

    var selectedLongtitude by remember {
        mutableStateOf<Double?>(null)
    }

    var editingPlace by remember {
        mutableStateOf<SavedPlace?>(null)
    }

    val initialDestination = remember {
        if (auth.currentUser != null) {
            "home"
        } else {
            "login"
        }
    }
    val isMapRoute = currentRoute == MainTab.Map.route || currentRoute?.startsWith("groupMap") == true
    val showShellBar = currentRoute != null &&
            currentRoute != MainTab.Map.route &&
            currentRoute in MainTab.rootRoutes
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        containerColor = GlimpseTheme.colors.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showShellBar && !keyboardOpen) {
                GlimpseBottomBar(
                    selectedRoute = currentRoute,
                    onSelect = { navController.navigateToTab(it) },
                    onSosLongPress = { navController.navigateToTab(MainTab.Safety) }
                )
            }
        }
    ) { shellPadding ->
        NavHost(
            navController = navController,
            startDestination = initialDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = shellPadding.calculateBottomPadding())
                .then(
                    if (isMapRoute) Modifier
                    else Modifier
                        .statusBarsPadding()
                        .then(if (showShellBar) Modifier else Modifier.navigationBarsPadding())
                        .imePadding()
                )
        ) {

            composable("people") { PeopleHubScreen(navController) }
            composable("places") { PlacesHubScreen(navController) }
            composable("safetyHub") { SafetyHubScreen(navController) }

            composable("signup") {
                SignupScreen(navController)
            }

            composable("login") {
                LoginScreen(navController)
            }

            composable("home") {
                HomeScreen(navController)
            }


            composable("profile") {
                ProfileScreen(navController)
            }

            composable("activity") {
                ActivityScreen(navController)
            }

            composable("timeline") {
                TimelineScreen(navController)
            }

            composable("meetups") {
                MeetupsScreen(navController)
            }

            composable("speedAlerts") {
                SpeedAlertsScreen(navController)
            }

            composable("journey") {
                JourneyScreen(navController)
            }

            composable("placeAlerts") {
                PlaceAlertsScreen(navController)
            }

            composable("trips") {
                TripsScreen(navController)
            }

            composable("privacyControls") {
                PrivacyControlsScreen(navController)
            }

            composable("editProfile") {
                EditProfileScreen(
                    navController = navController
                )
            }


            composable("glimpseCode") {
                GlimpseCodeScreen(
                    navController = navController
                )
            }


            composable("addperson") {
                AddPersonScreen(
                    navController = navController
                )
            }

            composable(
                route = "connectionRequest/{receiverUid}"
            ) { backStackEntry ->

                val receiverUid =
                    backStackEntry.arguments?.getString("receiverUid")

                if (receiverUid != null) {
                    ConnectionRequestScreen(
                        navController = navController,
                        receiverUid = receiverUid
                    )
                }
            }

            composable("connectionRequests") {
                ConnectionsRequestScreen(
                    navController = navController
                )
            }

            composable(
                route = "sharingPermissions/{senderUid}?location={location}&profile={profile}&locationHistory={locationHistory}"
            ) { backStackEntry ->

                val senderUid =
                    backStackEntry.arguments?.getString("senderUid") ?: ""

                val location =
                    backStackEntry.arguments
                        ?.getString("location")
                        ?.toBoolean() ?: false

                val profile =
                    backStackEntry.arguments
                        ?.getString("profile")
                        ?.toBoolean() ?: false

                val locationHistory =
                    backStackEntry.arguments
                        ?.getString("locationHistory")
                        ?.toBoolean() ?: false

                SharingPermissionsScreen(
                    navController = navController,
                    senderUid = senderUid,
                    senderSharing = SharingPermissions(
                        location = location,
                        profile = profile,
                        locationHistory = locationHistory
                    )
                )
            }

            composable(
                route = "sendConnectionPermission/{receiverUid}"
            ) { backStackEntry ->

                val receiverUid =
                    backStackEntry.arguments?.getString("receiverUid")

                if (receiverUid != null) {
                    ConnectionRequestScreen(
                        navController = navController,
                        receiverUid = receiverUid
                    )
                }
            }

            composable("connections") {
                ConnectionsScreen(navController)
            }

            composable("connection/{uid}") { backStackEntry ->
                val uid = backStackEntry.arguments?.getString("uid") ?: ""
                ConnectionDetailScreen(navController, uid)
            }

            composable("savedPlaces") {

                SavedPlacesScreen(
                    onBack = {
                        navController.popBackStack()
                    },

                    onAddPlace = {
                        editingPlace = null
                        navController.navigate("addPlace")
                    },

                    onEditPlace = { place ->

                        editingPlace = place

                        selectedPlace = PlaceSearchResult(
                            id = place.id,
                            name = place.name,
                            address = "Saved place",
                            latitude = place.latitude,
                            longitude = place.longtitude
                        )

                        navController.navigate("placeDetails")
                    }
                )
            }

            composable("addPlace") {

                AddPlaceScreen(

                    onBack = {
                        navController.popBackStack()
                    },

                    onUseCurrentLocation = { screenLat, screenLng ->
                        val useLat = screenLat ?: currentLatitude
                        val useLng = screenLng ?: currentLongtitude
                        if (useLat != null && useLng != null) {
                            selectedPlace = PlaceSearchResult(
                                id = "current_${System.currentTimeMillis()}",
                                name = "Current location",
                                address = "Your current location",
                                latitude = useLat,
                                longitude = useLng
                            )
                            navController.navigate("confirmPlace")
                        } else {
                            android.widget.Toast.makeText(
                                navController.context,
                                "Still finding your location. Check that location is on and try again.",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onPickOnMap = {
                        navController.navigate("pickPlaceOnMap")
                    },

                    onPlaceSelected = { place ->

                        selectedPlace = place

                        navController.navigate("confirmPlace")
                    }
                )
            }


            composable("pickPlaceOnMap") {

                PickPlaceOnMapScreen(

                    latitude =
                        selectedPlace?.latitude
                            ?: currentLatitude,

                    longitude =
                        selectedPlace?.longitude
                            ?: currentLongtitude,

                    onBack = {
                        navController.popBackStack()
                    },

                    onLocationSelected = { latitude, longtitude ->

                        selectedLatitude = latitude
                        selectedLongtitude = longtitude

                        val currentPlace = selectedPlace

                        selectedPlace = PlaceSearchResult(
                            id = currentPlace?.id
                                ?: "picked_${System.currentTimeMillis()}",

                            name = currentPlace?.name
                                ?: "Selected location",

                            address = currentPlace?.address
                                ?: "Location picked on map",

                            latitude = latitude,
                            longitude = longtitude
                        )

                        navController.navigate("confirmPlace")
                    }
                )
            }


            composable("confirmPlace") {

                val place = selectedPlace

                if (place != null) {

                    ConfirmPlaceScreen(

                        place = place,

                        onBack = {
                            navController.popBackStack()
                        },

                        onUseLocation = { confirmedPlace ->

                            selectedPlace = confirmedPlace

                            navController.navigate("placeDetails")
                        },

                        onAdjustPin = {
                            navController.navigate("pickPlaceOnMap")
                        }
                    )
                }
            }


            composable("placeDetails") {

                val place = selectedPlace
                val existingPlace = editingPlace

                if (place != null) {

                    PlaceDetailsScreen(

                        place = place,

                        existingPlace = existingPlace,

                        saving = placeSaving,
                        error = placeSaveError,

                        onBack = {
                            navController.popBackStack()
                        },

                        onSave = { name, type, radius ->
                            placeSaving = true
                            placeSaveError = null

                            if (existingPlace != null) {

                                val updatedPlace = existingPlace.copy(
                                    name = name,
                                    type = type,
                                    radius = radius
                                )

                                savedPlaceViewModel.updateSavedPlace(
                                    place = updatedPlace,

                                    onSuccess = {

                                        placeSaving = false
                                        editingPlace = null

                                        navController.navigate("savedPlaces") {
                                            popUpTo("placeDetails") {
                                                inclusive = true
                                            }
                                        }
                                    },

                                    onFailure = {
                                        placeSaving = false
                                        placeSaveError = com.example.glimpse.firebase.Diag.friendly(it)
                                    }
                                )

                            } else {

                                val savedPlace = SavedPlace(
                                    id = java.util.UUID.randomUUID().toString(),
                                    name = name,
                                    type = type,
                                    latitude = place.latitude,
                                    longtitude = place.longitude,
                                    radius = radius,
                                    createdAt = System.currentTimeMillis()
                                )

                                savedPlaceViewModel.savePlace(
                                    place = savedPlace,

                                    onSuccess = {
                                        placeSaving = false

                                        navController.navigate("savedPlaces") {
                                            popUpTo("addPlace") {
                                                inclusive = true
                                            }
                                        }
                                    },

                                    onFailure = {
                                        placeSaving = false
                                        placeSaveError = com.example.glimpse.firebase.Diag.friendly(it)
                                    }
                                )
                            }
                        }
                    )
                }
            }

            composable("groups") {

                GroupsScreen(
                    onBack = {
                        navController.popBackStack()
                    },

                    onCreateGroup = {
                        navController.navigate("createGroup")
                    },

                    onGroupClick = { group ->
                        navController.navigate(
                            "groupDetail/${group.id}"
                        )
                    },

                    groupsViewModel = groupsViewModel
                )
            }

            composable("groupDetail/{groupId}") { backStackEntry ->

                val groupId =
                    backStackEntry.arguments?.getString("groupId")
                        ?: return@composable

                GroupDetailScreen(
                    groupId = groupId,
                    onBack = {
                        navController.popBackStack()
                    },
                    onAddPeople = {
                        navController.navigate("addPeopleToGroup/$groupId")
                    },
                    onViewMap = {
                        navController.navigate("groupMap/$groupId")
                    },
                    onSharingPermissions = {
                        navController.navigate("groupSharingPermissions/$groupId")
                    }
                )
            }
            composable("groupSharingPermissions/{groupId}") { backStackEntry ->

                val groupId =
                    backStackEntry.arguments?.getString("groupId")
                        ?: return@composable

                GroupSharingPermissionsScreen(
                    groupId = groupId,
                    onBack = {
                        navController.popBackStack()
                    },
                    groupsViewModel = groupsViewModel
                )
            }



            composable("groupMap/{groupId}") { backStackEntry ->
                val groupId =
                    backStackEntry.arguments?.getString("groupId")
                        ?: return@composable

                GroupMapScreen(
                    groupId = groupId,
                    onBack = {
                        navController.popBackStack()
                    },
                    onViewMemberProfile = { member ->
                        navController.currentBackStackEntry
                            ?.savedStateHandle
                            ?.set("member", member)

                        navController.navigate("memberProfile")
                    }
                )
            }


            composable("createGroup") {

                CreateGroupScreen(

                    onBack = {
                        navController.popBackStack()
                    },

                    onGroupCreated = {

                        navController.navigate("groups") {

                            popUpTo("createGroup") {
                                inclusive = true
                            }
                        }
                    },

                    groupsViewModel = groupsViewModel
                )
            }

            composable("memberProfile") {
                val member =
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.get<GroupMember>("member")
                        ?: return@composable

                MemberProfileScreen(
                    member = member,
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                "addPeopleToGroup/{groupId}"
            ) { backStackEntry ->

                val groupId =
                    backStackEntry.arguments?.getString("groupId")
                        ?: return@composable

                AddPeopleToGroupScreen(

                    groupId = groupId,

                    onBack = {
                        navController.popBackStack()
                    },

                    onPeopleAdded = {

                        navController.navigate(
                            "groupDetail/$groupId"
                        ) {
                            popUpTo(
                                "addPeopleToGroup/{groupId}"
                            ) {
                                inclusive = true
                            }
                        }
                    }
                )
            }
            composable("safety") {
                SafetyScreen(
                    navController = navController
                )
            }
            composable("emergencyContacts") {
                EmergencyContactsScreen(
                    navController = navController,
                    onBack = {
                        navController.popBackStack()
                    },
                    onAddContact = {
                        navController.navigate("addEmergencyContact") {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable("addEmergencyContact") {
                AddEmergencyContactScreen(
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }



            composable(
                route = "safety/{senderUid}/{eventId}",
                arguments = listOf(
                    navArgument("senderUid") {
                        type = NavType.StringType
                    },
                    navArgument("eventId") {
                        type = NavType.StringType
                    }
                )
            ) { backStackEntry ->

                val senderUid = backStackEntry.arguments
                    ?.getString("senderUid")
                    ?: return@composable

                val eventId = backStackEntry.arguments
                    ?.getString("eventId")
                    ?: return@composable

                SosRecipientScreen(
                    navController = navController,
                    senderUid = senderUid,
                    eventId = eventId
                )
            }
        }
    }
}
