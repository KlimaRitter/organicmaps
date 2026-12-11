package app.organicmaps.next.home

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.organicmaps.next.R
import app.organicmaps.next.map.LocationUi
import app.organicmaps.next.map.MapHost
import app.organicmaps.next.map.MapWidgetInsets
import app.organicmaps.next.map.mapStyleFor
import app.organicmaps.next.search.Categories
import app.organicmaps.next.search.SearchModel
import app.organicmaps.next.search.SearchScreen
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.location.LocationState

enum class Tab(val label: Int, val icon: ImageVector) {
    Map(R.string.tab_map, Icons.Outlined.Map),
    Search(R.string.tab_search, Icons.Outlined.Search),
    Saved(R.string.tab_saved, Icons.Outlined.Bookmarks),
    Route(R.string.tab_route, Icons.Outlined.Directions),
}

private val PillHeight = 56.dp
private val ChipRowHeight = 48.dp
private val NavBarHeight = 80.dp

/** The map with everything that floats over it, and the screens that slide in on top. */
@Composable
fun HomeScreen(sdk: OrganicMaps) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val search = remember { SearchModel(context.applicationContext, sdk) }
    val location = remember { LocationUi(context.applicationContext, sdk) }

    var tab by rememberSaveable { mutableStateOf(Tab.Map) }
    var autoFocusSearch by remember { mutableStateOf(true) }
    var outdoors by rememberSaveable { mutableStateOf(false) }

    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            location.onPermissionResult(result.values.any { it })
        }
    DisposableEffect(lifecycle) {
        location.requestPermission = {
            permissions.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
        lifecycle.addObserver(location)
        search.attach()
        onDispose {
            search.detach()
            lifecycle.removeObserver(location)
        }
    }

    BackHandler(enabled = tab != Tab.Map) { tab = Tab.Map }

    fun openSearch(focus: Boolean) {
        autoFocusSearch = focus
        tab = Tab.Search
    }

    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val widgetInsets =
        with(density) {
            MapWidgetInsets(
                compassRight = 16.dp.roundToPx(),
                compassTop = statusTop + (PillHeight + ChipRowHeight + 72.dp).roundToPx(),
                bottomLeft = 0,
                bottom = navBottom + (NavBarHeight + 8.dp).roundToPx(),
            )
        }

    Box(Modifier.fillMaxSize()) {
        MapHost(
            sdk = sdk,
            style = mapStyleFor(isSystemInDarkTheme(), outdoors),
            widgetInsets = widgetInsets,
            modifier = Modifier.fillMaxSize(),
        )

        Column(Modifier.statusBarsPadding().padding(top = 8.dp)) {
            SearchPill(
                query = search.query,
                onClick = { openSearch(focus = true) },
                onClear = { search.clear() },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.height(ChipRowHeight).padding(top = 8.dp),
            ) {
                items(Categories) { category ->
                    MapChip(stringResource(category.label), category.icon) {
                        search.search(context.getString(category.query), isCategory = true)
                        openSearch(focus = false)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 12.dp, end = 16.dp), contentAlignment = Alignment.TopEnd) {
                LayersButton(outdoors = outdoors, onOutdoors = { outdoors = it })
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = with(density) { navBottom.toDp() } + NavBarHeight + 16.dp),
        ) {
            ZoomGroup()
            PositionButton(location.mode, onClick = location::onPositionButton)
        }

        AnimatedVisibility(
            visible = tab == Tab.Saved || tab == Tab.Route,
            enter = slideInVertically(Motion.sheet()) { it / 3 } + fadeIn(Motion.standard()),
            exit = slideOutVertically(Motion.exit()) { it / 3 } + fadeOut(Motion.exit()),
        ) {
            // Keep the last pane while it animates out.
            var shown by remember { mutableStateOf(Tab.Saved) }
            if (tab == Tab.Saved || tab == Tab.Route) shown = tab
            Placeholder(shown)
        }

        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Tab.entries.forEach { item ->
                NavigationBarItem(
                    selected = tab == item,
                    onClick = { if (item == Tab.Search) openSearch(focus = true) else tab = item },
                    icon = { Icon(item.icon, null) },
                    label = { Text(stringResource(item.label)) },
                )
            }
        }

        AnimatedVisibility(
            visible = tab == Tab.Search,
            enter = slideInVertically(Motion.sheet()) { it / 4 } + fadeIn(Motion.standard()),
            exit = slideOutVertically(Motion.exit()) { it / 4 } + fadeOut(Motion.exit()),
        ) {
            SearchScreen(
                model = search,
                autoFocus = autoFocusSearch,
                onClose = { tab = Tab.Map },
                onShowOnMap = {
                    search.showAllOnMap()
                    tab = Tab.Map
                },
            )
        }
    }
}

@Composable
private fun SearchPill(query: String, onClick: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth().height(PillHeight),
    ) {
        val colors = MaterialTheme.colorScheme
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 4.dp)) {
            Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(
                query.ifEmpty { stringResource(R.string.search_hint) },
                style = MaterialTheme.typography.bodyLarge,
                color = if (query.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.search_clear))
                }
            }
        }
    }
}

@Composable
private fun MapChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.press(), label = "chip")
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier.scale(scale).height(36.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RoundMapButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, description) }
    }
}

@Composable
private fun LayersButton(outdoors: Boolean, onOutdoors: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundMapButton(Icons.Outlined.Layers, stringResource(R.string.layers)) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.medium) {
            listOf(false to R.string.layer_standard, true to R.string.layer_outdoors).forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    trailingIcon = { if (outdoors == value) Icon(Icons.Outlined.Check, null) },
                    onClick = {
                        onOutdoors(value)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ZoomGroup() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = { Map.zoomIn() }) { Icon(Icons.Outlined.Add, stringResource(R.string.zoom_in)) }
            HorizontalDivider(Modifier.width(24.dp), color = MaterialTheme.colorScheme.outlineVariant)
            IconButton(onClick = { Map.zoomOut() }) { Icon(Icons.Outlined.Remove, stringResource(R.string.zoom_out)) }
        }
    }
}

@Composable
private fun PositionButton(mode: Int, onClick: () -> Unit) {
    val icon =
        when (mode) {
            LocationState.FOLLOW -> Icons.Filled.MyLocation
            LocationState.FOLLOW_AND_ROTATE -> Icons.Filled.Navigation
            LocationState.NOT_FOLLOW -> Icons.Outlined.MyLocation
            else -> Icons.Outlined.LocationSearching
        }
    // A slow breath while the position is being found.
    val pulse by rememberInfiniteTransition(label = "pending").animateFloat(
        initialValue = 1f,
        targetValue = 0.4f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.press(), label = "fab")
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 3.dp,
        modifier = Modifier.scale(scale).size(56.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                stringResource(R.string.my_position),
                modifier = if (mode == LocationState.PENDING_POSITION) Modifier.alpha(pulse) else Modifier,
            )
        }
    }
}

@Composable
private fun Placeholder(tab: Tab) {
    val (title, body, emptyTitle) =
        when (tab) {
            Tab.Route -> Triple(R.string.route_title, R.string.route_empty_body, null)
            else -> Triple(R.string.saved_title, R.string.saved_empty_body, R.string.saved_empty_title)
        }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(32.dp))
            Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(0.6f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            tab.icon,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (emptyTitle != null) {
                    Text(stringResource(emptyTitle), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    stringResource(body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
        }
    }
}
