package app.organicmaps.next.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.organicmaps.next.R
import app.organicmaps.next.downloads.BrowsePage
import app.organicmaps.next.downloads.DownloadDialogs
import app.organicmaps.next.downloads.DownloadPrompt
import app.organicmaps.next.downloads.DownloadSeam
import app.organicmaps.next.downloads.DownloadsModel
import app.organicmaps.next.downloads.DownloadsPage
import app.organicmaps.next.downloads.MapLeases
import app.organicmaps.next.downloads.MapTear
import app.organicmaps.next.map.LocationUi
import app.organicmaps.next.map.MapHost
import app.organicmaps.next.map.MapWidgetInsets
import app.organicmaps.next.map.mapStyleFor
import app.organicmaps.next.place.PlaceModel
import app.organicmaps.next.place.PlaceSheet
import app.organicmaps.next.record.FinishRecordingSheet
import app.organicmaps.next.record.RecordButton
import app.organicmaps.next.record.Recording
import app.organicmaps.next.route.NavigationOverlay
import app.organicmaps.next.route.NearbyTrailCard
import app.organicmaps.next.route.NearbyTrailsSheet
import app.organicmaps.next.route.ReplanEstimate
import app.organicmaps.next.route.ReplanSheet
import app.organicmaps.next.route.RouteModel
import app.organicmaps.next.route.RoutePlanSheet
import app.organicmaps.next.route.RouteTabPage
import app.organicmaps.next.route.RouteWeather
import app.organicmaps.next.route.StopPickCard
import app.organicmaps.next.route.TrackCard
import app.organicmaps.next.route.Trail
import app.organicmaps.next.route.WeatherMapLabels
import app.organicmaps.next.saved.EditSavedSheet
import app.organicmaps.next.saved.EditTarget
import app.organicmaps.next.saved.SaveToListSheet
import app.organicmaps.next.saved.SavedListPage
import app.organicmaps.next.saved.SavedListsPage
import app.organicmaps.next.saved.SavedModel
import app.organicmaps.next.search.SearchModel
import app.organicmaps.next.search.SearchScreen
import app.organicmaps.next.settings.MapStylePreference
import app.organicmaps.next.settings.Prefs
import app.organicmaps.next.settings.SettingsPage
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.bookmarks.data.Bookmark
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.bookmarks.data.Track
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.maplayer.isolines.IsolinesManager
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private data class TrailsRequest(val lat: Double, val lon: Double, val winter: Boolean)

/** Full-screen pages that slide over the map. */
sealed interface Screen {
    data object Search : Screen

    data object Saved : Screen

    data class SavedList(val id: Long) : Screen

    data object RouteTab : Screen

    data object Settings : Screen

    data object Downloads : Screen

    data class Browse(val root: String, val title: String) : Screen
}

private fun Screen?.tab(): Tab? = when (this) {
    null -> Tab.Map
    Screen.Search -> Tab.Search
    Screen.Saved -> Tab.Saved
    Screen.RouteTab -> Tab.Route
    else -> null
}

private val bottomBarScreens = setOf(null, Screen.Saved, Screen.RouteTab)

@Composable
@OptIn(FlowPreview::class)
fun HomeScreen(sdk: OrganicMaps, prefs: Prefs, dark: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val app = context.applicationContext
    val search = remember { SearchModel(app, sdk) }
    val location = remember { LocationUi(app, sdk) }
    val place = remember { PlaceModel() }
    val route = remember { RouteModel(app, sdk, prefs) }
    val saved = remember { SavedModel() }
    val downloads = remember { DownloadsModel(sdk, prefs, MapLeases(app)) }
    LaunchedEffect(prefs.mapStyle) {
        val terrain = prefs.mapStyle != MapStylePreference.Standard
        if (IsolinesManager.isEnabled() != terrain) IsolinesManager.setEnabled(terrain)
    }

    val stack = remember { mutableStateListOf<Screen>() }
    var forward by remember { mutableStateOf(true) }
    var autoFocusSearch by remember { mutableStateOf(true) }
    val top = stack.lastOrNull()

    fun go(screen: Screen) {
        forward = true
        stack.add(screen)
    }

    fun back() {
        forward = false
        stack.removeLastOrNull()
    }

    fun toMap() {
        forward = false
        stack.clear()
    }

    fun openSearch(focus: Boolean) {
        autoFocusSearch = focus
        forward = true
        stack.clear()
        stack.add(Screen.Search)
    }

    // Permissions: location for the position and routing, notifications for the navigation card.
    var pendingStart by remember { mutableStateOf(false) }
    var pendingRecord by remember { mutableStateOf(false) }
    var finishingRecord by remember { mutableStateOf(false) }
    var editingPlace by remember { mutableStateOf<Long?>(null) }
    var trailsAround by remember { mutableStateOf<TrailsRequest?>(null) }
    var choosingList by remember { mutableStateOf(false) }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val locationGranted =
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (locationGranted) location.onPermissionResult(true)
            if (pendingRecord) {
                pendingRecord = false
                if (locationGranted) Recording.start(app, sdk)
            }
            if (pendingStart) {
                pendingStart = false
                route.startNavigation()
            }
        }
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    val locationPermissions =
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun startNavigation() {
        val missing = locationPermissions.filterNot(::granted).toMutableList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            missing += Manifest.permission.POST_NOTIFICATIONS
        }
        if (missing.isEmpty()) {
            route.startNavigation()
        } else {
            pendingStart = true
            permissions.launch(missing.toTypedArray())
        }
    }

    fun startRecording() {
        val missing = locationPermissions.filterNot(::granted).toMutableList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            missing += Manifest.permission.POST_NOTIFICATIONS
        }
        if (missing.isEmpty()) {
            Recording.start(app, sdk)
        } else {
            pendingRecord = true
            permissions.launch(missing.toTypedArray())
        }
    }

    fun followTrack(trackId: Long) {
        if (locationPermissions.none(::granted)) permissions.launch(locationPermissions)
        place.close()
        if (route.followTrack(trackId)) {
            toMap()
        } else {
            Toast.makeText(context, R.string.track_follow_failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun routeTo(target: MapObject) {
        if (locationPermissions.none(::granted)) permissions.launch(locationPermissions)
        route.routeTo(target)
        toMap()
    }

    DisposableEffect(lifecycle) {
        location.requestPermission = { permissions.launch(locationPermissions) }
        lifecycle.addObserver(location)
        lifecycle.addObserver(route)
        search.attach()
        Recording.sync(app)
        place.attach()
        saved.attach()
        downloads.attach()
        onDispose {
            downloads.detach()
            saved.detach()
            place.detach()
            search.detach()
            lifecycle.removeObserver(route)
            lifecycle.removeObserver(location)
        }
    }

    if (choosingList) {
        SaveToListSheet(
            saved.lists,
            onDismiss = { choosingList = false },
            onPick = { listId ->
                choosingList = false
                place.save(listId)
            },
            onCreate = { name ->
                choosingList = false
                place.save(BookmarkManager.INSTANCE.createCategory(name))
            },
        )
    }

    // A loop starts at once from a sensible length; length and way of travel are tuned on the planned route.
    val planRoundTrip = {
        if (locationPermissions.none(::granted)) {
            permissions.launch(locationPermissions)
        } else if (route.planRoundTrip()) {
            toMap()
        } else {
            // The position comes a moment after the button turns it on.
            location.onPositionButton()
            Toast.makeText(context, R.string.round_trip_no_position, Toast.LENGTH_SHORT).show()
        }
    }

    trailsAround?.let { request ->
        NearbyTrailsSheet(
            request.lat,
            request.lon,
            onDismiss = { trailsAround = null },
            onSaved = {
                trailsAround = null
                toMap()
                go(Screen.Saved)
            },
            onShowMap = { focus ->
                trailsAround = null
                toMap()
                focus?.let(place::focusTrack)
            },
            winter = request.winter,
        )
    }

    fun showNearbyTrails(winter: Boolean = false) {
        if (winter) prefs.updateMapStyle(MapStylePreference.Winter)
        val here = sdk.locationHelper.myPosition
        if (here != null) {
            trailsAround = TrailsRequest(here.lat, here.lon, winter)
        } else if (locationPermissions.none(::granted)) {
            permissions.launch(locationPermissions)
        } else {
            location.onPositionButton()
            Toast.makeText(context, R.string.round_trip_no_position, Toast.LENGTH_SHORT).show()
        }
    }

    editingPlace?.let { id ->
        EditSavedSheet(
            EditTarget.Place(id),
            saved.lists,
            onDismiss = { editingPlace = null },
            onSaved = {
                editingPlace = null
                saved.refresh()
                place.reloadBookmark(id)
            },
        )
    }

    if (finishingRecord) {
        FinishRecordingSheet(
            onDismiss = { finishingRecord = false },
            onSaved = { finishingRecord = false },
        )
    }

    // Places, routes and files other apps hand over.
    val incoming = Incoming.intent
    LaunchedEffect(incoming) {
        incoming ?: return@LaunchedEffect
        Incoming.consume()
        when (val result = handleIncoming(context, incoming)) {
            IncomingResult.Map -> toMap()

            is IncomingResult.Search -> {
                openSearch(focus = false)
                search.search(result.query)
            }

            IncomingResult.Imported -> {
                toMap()
                go(Screen.Saved)
            }

            IncomingResult.Nothing -> Unit
        }
    }

    // Keep the screen awake while guiding.
    val view = LocalView.current
    DisposableEffect(route.navigating) {
        view.keepScreenOn = route.navigating
        onDispose { view.keepScreenOn = false }
    }
    // Like a car navigator: waking the phone shows the guidance; leaving it brings up the lock screen.
    val activity = LocalActivity.current
    DisposableEffect(route.navigating, activity) {
        activity?.showOverLockScreen(route.navigating)
        onDispose { activity?.showOverLockScreen(false) }
    }

    val navigating = route.navigating
    val planning = route.planning && !navigating
    // A place tapped beside a shown route offers to reshape the route; Details opens its full card instead.
    var detailsFor by remember { mutableStateOf<MapObject?>(null) }
    val replanPlace = place.place?.takeIf {
        it !== detailsFor && !route.pickingStop && !it.isMyPosition && it.routePointInfo == null
    }
    val replan = replanPlace?.let(route::estimate)?.takeIf { route.canAddStop || it.destinationSeconds != null }
    var lastReplan by remember { mutableStateOf<Pair<MapObject, ReplanEstimate>?>(null) }
    if (replanPlace != null && replan != null) lastReplan = replanPlace to replan
    val selected = place.place
    val showBottomBar = !navigating && top in bottomBarScreens && (top != null || (!planning && selected == null))
    // Keeps the card filled while it slides away.
    var lastPlace by remember { mutableStateOf<MapObject?>(null) }
    if (selected != null) lastPlace = selected
    val selectedTrail = place.trail.takeIf { !navigating }
    var lastTrail by remember { mutableStateOf<Trail?>(null) }
    if (selectedTrail != null) lastTrail = selectedTrail
    // Any other track on the map gets a plain card to follow it.
    val selectedTrack = place.track.takeIf { !navigating && selectedTrail == null }
    var lastTrack by remember { mutableStateOf<Track?>(null) }
    if (selectedTrack != null) lastTrack = selectedTrack

    BackHandler(enabled = stack.isNotEmpty()) { back() }
    BackHandler(enabled = stack.isEmpty() && (selected != null || place.track != null)) { place.close() }
    BackHandler(enabled = stack.isEmpty() && selected == null && route.pickingStop) { route.cancelStopPick() }
    BackHandler(enabled = stack.isEmpty() && selected == null && route.reordering) { route.cancelReorder() }
    BackHandler(enabled = stack.isEmpty() && selected == null && planning) {
        route.cancel()
    }

    // Heights of whatever sits at the bottom, so controls and map widgets stay clear of it.
    val density = LocalDensity.current
    var sheetHeight by remember { mutableIntStateOf(0) }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var barHeight by remember { mutableIntStateOf(0) }
    var navCovered by remember { mutableIntStateOf(0) }
    LaunchedEffect(navigating) { if (!navigating) navCovered = 0 }
    val bottomPx = maxOf(
        if (showBottomBar) barHeight else 0,
        if (selected != null || planning ||
            navigating
        ) {
            sheetHeight
        } else {
            0
        },
    )
    val screenPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val sheetTall = bottomPx > screenPx * 0.5f
    val controlsBottom by animateDpAsState(
        with(density) {
            bottomPx.toDp()
        } + 16.dp,
        Motion.standard(),
        label = "controls",
    )

    val statusTop = WindowInsets.statusBars.getTop(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val widgetInsets =
        with(density) {
            MapWidgetInsets(
                compassRight = 16.dp.roundToPx(),
                compassTop = statusTop + (if (navigating) 196.dp else 176.dp).roundToPx(),
                bottomLeft = 0,
                bottom = maxOf(bottomPx, navBottom) + 8.dp.roundToPx(),
                // Room between the arrival card and the arrow while navigating.
                arrowBottom = maxOf(navCovered, bottomPx, navBottom) + 24.dp.roundToPx(),
            )
        }

    Box(Modifier.fillMaxSize()) {
        MapHost(
            sdk = sdk,
            style = mapStyleFor(
                dark,
                style = if (navigating && route.router != Router.Vehicle &&
                    prefs.mapStyle == MapStylePreference.Standard
                ) {
                    MapStylePreference.Outdoors
                } else {
                    prefs.mapStyle
                },
                vehicle = navigating && route.router == Router.Vehicle,
            ),
            widgetInsets = widgetInsets,
            modifier = Modifier.fillMaxSize().onSizeChanged { mapSize = it },
        )

        // While planning, only the map between the top chrome and the sheet counts as visible, so the route
        // overview fits there and follows the sheet height.
        val planTop = statusTop + with(density) { 120.dp.roundToPx() }
        LaunchedEffect(planning, mapSize, planTop, bottomPx) {
            if (mapSize.height <= bottomPx) return@LaunchedEffect
            if (planning) {
                Framework.nativeSetVisibleRect(0, planTop, mapSize.width, mapSize.height - bottomPx)
            } else {
                Framework.nativeSetVisibleRect(0, 0, mapSize.width, mapSize.height)
            }
        }
        val currentBottomPx by rememberUpdatedState(bottomPx)
        LaunchedEffect(route.overviewRequest) {
            if (route.overviewRequest == 0) return@LaunchedEffect
            // Wait until the sheet has folded down and settled at its new height, then fit the route above it.
            withTimeoutOrNull(1500) { snapshotFlow { currentBottomPx }.debounce(250).first() }
            Framework.nativeShowRouteOverview()
        }

        LaunchedEffect(prefs.navHeadingCompass) {
            Framework.nativeSetRoutingHeadingFromCompass(prefs.navHeadingCompass)
        }

        val weather = route.weather
        if (prefs.weatherOnMap && (planning || navigating) && weather is RouteWeather.Ready) {
            val lengthM = weather.places.lastOrNull()?.sample?.distanceM ?: 0.0
            WeatherMapLabels(
                weather,
                traveledM = if (navigating) lengthM * (route.info?.completionPercent ?: 0.0) / 100 else null,
            )
        }

        if (!navigating) {
            DownloadSeam(downloads)
            MapTear(downloads)
        }

        // Top chrome: search, categories, the download prompt and layers.
        AnimatedVisibility(
            visible = !navigating,
            enter = slideInVertically(Motion.sheet()) { -it } + fadeIn(Motion.standard()),
            exit = slideOutVertically(Motion.exit()) { -it } + fadeOut(Motion.exit()),
        ) {
            Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
                SearchPill(
                    query = search.query,
                    onClick = { openSearch(focus = true) },
                    onClear = { search.clear() },
                    onSettings = { go(Screen.Settings) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                CategoryChips { query ->
                    search.search(query, isCategory = true)
                    openSearch(focus = false)
                }
                AnimatedVisibility(
                    visible = downloads.promptVisible && selected == null && !planning &&
                        downloads.seam != downloads.currentRegion?.id,
                    enter = expandVertically(Motion.standard()) + fadeIn(Motion.standard()),
                    exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
                ) {
                    DownloadPrompt(downloads, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
                }
                Box(Modifier.fillMaxWidth().padding(top = 12.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                    // The nearby trails a look at the map left there, with a way to take them off again.
                    val trailsPrefix = stringResource(R.string.trails_map_list, "")
                    val trailsList = saved.lists.firstOrNull { it.visible && it.name.startsWith(trailsPrefix) }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = trailsList != null && selected == null,
                        enter = fadeIn(Motion.standard()),
                        exit = fadeOut(Motion.exit()),
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp),
                    ) {
                        trailsList?.let { list ->
                            HideTrailsChip(list.name, onHide = { saved.deleteList(list.id) })
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LayersButton(selected = prefs.mapStyle, onSelect = prefs::updateMapStyle)
                        RecordButton(onStart = ::startRecording, onOpen = { finishingRecord = true })
                    }
                }
            }
        }

        if (navigating) {
            NavigationOverlay(
                route,
                following = location.mode == LocationState.FOLLOW_AND_ROTATE || location.mode == LocationState.FOLLOW,
                onRecenter = location::onPositionButton,
                headingFromCompass = prefs.navHeadingCompass,
                onHeadingChange = prefs::updateNavHeadingCompass,
                // The arrow keeps its place when the card grows or shrinks, so the map doesn't drift up and down.
                onCovered = { navCovered = maxOf(navCovered, it) },
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = controlsBottom),
        ) {
            AnimatedVisibility(
                !navigating && !sheetTall,
                enter = fadeIn(Motion.standard()),
                exit = fadeOut(Motion.exit()),
            ) {
                ZoomGroup()
            }
            // While navigating, the overlay offers its own way back to following.
            AnimatedVisibility(
                !navigating && !sheetTall,
                enter = fadeIn(Motion.standard()),
                exit = fadeOut(Motion.exit()),
            ) {
                PositionButton(location.mode, onClick = location::onPositionButton)
            }
        }

        // A region without its map tears the map open right away, while nothing else is on it.
        val calm = top == null && selected == null && place.track == null && !planning && !navigating
        LaunchedEffect(downloads.currentRegion?.id, calm) { if (calm) downloads.offerCurrent() }

        // Bottom sheets over the map: the place card, the route preview, or nothing.
        val sheet =
            when {
                replan != null -> Sheet.Replan
                selected != null -> Sheet.Place
                selectedTrail != null -> Sheet.Trail
                selectedTrack != null -> Sheet.Track
                navigating -> Sheet.Navigation
                planning && route.pickingStop -> Sheet.PickStop
                planning -> Sheet.Plan
                else -> Sheet.None
            }
        AnimatedContent(
            targetState = sheet,
            transitionSpec = {
                (slideInVertically(Motion.sheet()) { it } + fadeIn(Motion.standard())) togetherWith
                    (slideOutVertically(Motion.exit()) { it } + fadeOut(Motion.exit()))
            },
            contentAlignment = Alignment.BottomCenter,
            label = "sheet",
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { sheetHeight = it.height },
        ) { shown ->
            when (shown) {
                Sheet.Place ->
                    lastPlace?.let { current ->
                        PlaceSheet(
                            place = current,
                            location = sdk.locationHelper,
                            onClose = place::close,
                            onRoute = {
                                if (planning || navigating) {
                                    route.appendDestination(current)
                                    place.close()
                                } else {
                                    routeTo(current)
                                }
                            },
                            onToggleSaved = {
                                if (current.isBookmark) place.unsave() else choosingList = true
                            },
                            onEdit = { (current as? Bookmark)?.let { editingPlace = it.bookmarkId } },
                            weatherEnabled = prefs.routeWeather,
                            onEnableWeather = { prefs.updateRouteWeather(true) },
                            onAddStop = if ((planning || navigating) && route.canAddStop) {
                                {
                                    route.addStop(current)
                                    place.close()
                                }
                            } else {
                                null
                            },
                        )
                    }

                Sheet.Replan ->
                    lastReplan?.let { (current, estimate) ->
                        ReplanSheet(
                            place = current,
                            estimate = estimate,
                            remainingSeconds = route.remainingSeconds,
                            destinationName = route.points.lastOrNull()?.let { it.mTitle?.ifBlank { null } },
                            canAddStop = route.canAddStop,
                            onStop = { route.addStop(current) },
                            onDestination = { route.replaceDestination(current) },
                            onStart = { route.replaceStart(current) },
                            onDetails = { detailsFor = current },
                            onClose = place::close,
                        )
                    }

                Sheet.Trail ->
                    lastTrail?.let { trail ->
                        NearbyTrailCard(
                            trail,
                            location = sdk.locationHelper,
                            onClose = place::close,
                            onNavigate = { place.track?.let { followTrack(it.trackId) } },
                            onSaved = {
                                place.close()
                                go(Screen.Saved)
                            },
                        )
                    }

                Sheet.Track ->
                    lastTrack?.let { track ->
                        TrackCard(track, onClose = place::close, onNavigate = { followTrack(track.trackId) })
                    }

                Sheet.Plan -> RoutePlanSheet(route, onStart = ::startNavigation)

                Sheet.PickStop -> StopPickCard(onSearch = {
                    openSearch(focus = true)
                }, onCancel = route::cancelStopPick)

                // The navigation overlay measures itself; this keeps the controls above its ETA bar.
                Sheet.Navigation -> Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 132.dp))

                Sheet.None -> Box(Modifier.fillMaxWidth())
            }
        }

        // Pages.
        AnimatedContent(
            targetState = top,
            transitionSpec = { pageTransition(initialState, targetState, forward) },
            label = "pages",
        ) { screen ->
            when (screen) {
                null -> Box(Modifier.fillMaxSize())

                Screen.Search ->
                    SearchScreen(
                        model = search,
                        autoFocus = autoFocusSearch,
                        onClose = ::back,
                        onShowOnMap = {
                            search.showAllOnMap()
                            toMap()
                        },
                    )

                Screen.Saved -> SavedListsPage(saved, onBack = ::toMap, onOpen = { go(Screen.SavedList(it)) })

                is Screen.SavedList ->
                    SavedListPage(
                        saved,
                        screen.id,
                        onBack = ::back,
                        onShowOnMap = ::toMap,
                        onFollowTrack = ::followTrack,
                    )

                Screen.RouteTab -> {
                    val shortcuts = remember(saved.version) { saved.lists.flatMap { saved.places(it.id) }.take(8) }
                    RouteTabPage(
                        saved = shortcuts,
                        recents = search.recents.take(5),
                        onSearch = { openSearch(focus = true) },
                        onRecent = { query ->
                            search.search(query)
                            openSearch(focus = false)
                        },
                        onPlace = {
                            routeTo(MapObject.createMapObject(MapObject.BOOKMARK, it.name, it.type, it.lat, it.lon))
                        },
                        onRoundTrip = planRoundTrip,
                        onNearbyTrails = { showNearbyTrails() },
                        onWinterTrails = { showNearbyTrails(winter = true) },
                    )
                }

                Screen.Settings -> SettingsPage(prefs, onBack = ::back, onDownloads = { go(Screen.Downloads) })

                Screen.Downloads -> DownloadsPage(downloads, onBack = ::back, onBrowse = {
                    go(Screen.Browse(CountryItem.getRootId(), ""))
                })

                is Screen.Browse ->
                    BrowsePage(downloads, screen.root, screen.title, onBack = ::back, onOpen = { id, name ->
                        go(Screen.Browse(id, name))
                    })
            }
        }

        DownloadDialogs(downloads)

        AnimatedVisibility(
            visible = showBottomBar,
            enter = slideInVertically(Motion.sheet()) { it },
            exit = slideOutVertically(Motion.exit()) { it },
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height },
        ) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                val current = top.tab()
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = current == item,
                        onClick = {
                            when (item) {
                                Tab.Map -> toMap()

                                Tab.Search -> openSearch(focus = true)

                                Tab.Saved -> {
                                    forward = true
                                    stack.clear()
                                    stack.add(Screen.Saved)
                                }

                                Tab.Route -> {
                                    forward = true
                                    stack.clear()
                                    stack.add(Screen.RouteTab)
                                }
                            }
                        },
                        icon = { Icon(item.icon, null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        }
    }
}

private enum class Sheet { None, Place, Trail, Track, Replan, Plan, PickStop, Navigation }

/** Pages rise from the map, and slide sideways when one leads to the next. */
private fun pageTransition(from: Screen?, to: Screen?, forward: Boolean): ContentTransform = when {
    from == null ->
        (slideInVertically(Motion.sheet()) { it / 4 } + fadeIn(Motion.standard())) togetherWith
            fadeOut(Motion.exit())

    to == null ->
        fadeIn(Motion.standard()) togetherWith
            (slideOutVertically(Motion.exit()) { it / 4 } + fadeOut(Motion.exit()))

    forward ->
        (slideInHorizontally(Motion.standard()) { it / 3 } + fadeIn(Motion.standard())) togetherWith
            (slideOutHorizontally(Motion.standard()) { -it / 6 } + fadeOut(Motion.exit()))

    else ->
        (slideInHorizontally(Motion.standard()) { -it / 6 } + fadeIn(Motion.standard())) togetherWith
            (slideOutHorizontally(Motion.standard()) { it / 3 } + fadeOut(Motion.exit()))
}

private fun android.app.Activity.showOverLockScreen(show: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        setShowWhenLocked(show)
    } else {
        @Suppress("DEPRECATION")
        val flag = android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
        if (show) window.addFlags(flag) else window.clearFlags(flag)
    }
}

/** A chip over the map naming the shown nearby trails; a tap takes them off the map. */
@Composable
private fun HideTrailsChip(name: String, onHide: () -> Unit) {
    InputChip(
        selected = false,
        onClick = onHide,
        label = { Text(name) },
        trailingIcon = {
            Icon(Icons.Outlined.Close, stringResource(R.string.trails_hide), Modifier.size(18.dp))
        },
        colors = InputChipDefaults.inputChipColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = InputChipDefaults.inputChipElevation(elevation = 3.dp),
    )
}
