package app.organicmaps.next.home

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import app.organicmaps.next.settings.MapStylePreference
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.location.LocationState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab(val label: Int, val icon: ImageVector) {
    Map(R.string.tab_map, Icons.Outlined.Map),
    Search(R.string.tab_search, Icons.Outlined.Search),
    Saved(R.string.tab_saved, Icons.Outlined.Bookmarks),
    Route(R.string.tab_route, Icons.Outlined.Directions),
}

private val PillHeight = 56.dp
private val ChipRowHeight = 48.dp

@Composable
internal fun SearchPill(
    query: String,
    onClick: () -> Unit,
    onClear: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            } else {
                IconButton(onClick = onSettings) {
                    Icon(
                        Icons.Outlined.Settings,
                        stringResource(R.string.settings_title),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CategoryChips(onCategory: (String) -> Unit) {
    val context = LocalContext.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.height(ChipRowHeight).padding(top = 8.dp),
    ) {
        items(Categories) { category ->
            MapChip(stringResource(category.label), category.icon) { onCategory(context.getString(category.query)) }
        }
    }
}

@Composable
internal fun MapChip(label: String, icon: ImageVector, onClick: () -> Unit) {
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
internal fun LayersButton(selected: MapStylePreference, onSelect: (MapStylePreference) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun select(style: MapStylePreference) {
        onSelect(style)
        scope.launch {
            delay(180)
            open = false
        }
    }

    Box {
        RoundMapButton(Icons.Outlined.Layers, stringResource(R.string.layers)) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)) {
                Text(stringResource(R.string.layer_map_style), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StyleTile(
                        R.drawable.map_style_standard,
                        R.string.layer_standard,
                        R.string.layer_standard_body,
                        selected = selected == MapStylePreference.Standard,
                    ) {
                        select(MapStylePreference.Standard)
                    }
                    StyleTile(
                        R.drawable.map_style_outdoors,
                        R.string.layer_outdoors,
                        R.string.layer_outdoors_body,
                        selected = selected == MapStylePreference.Outdoors,
                    ) {
                        select(MapStylePreference.Outdoors)
                    }
                    StyleTile(
                        R.drawable.map_style_winter,
                        R.string.layer_winter,
                        R.string.layer_winter_body,
                        selected = selected == MapStylePreference.Winter,
                    ) {
                        select(MapStylePreference.Winter)
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleTile(
    @DrawableRes preview: Int,
    @StringRes label: Int,
    @StringRes body: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.standard(), label = "tilePress")
    val border by animateColorAsState(if (selected) colors.primary else colors.outlineVariant, label = "tileBorder")
    val borderWidth by animateDpAsState(if (selected) 3.dp else 1.dp, label = "tileBorderWidth")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .width(88.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .semantics { this.selected = selected },
    ) {
        Box(Modifier.size(88.dp)) {
            Image(
                painterResource(preview),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).border(
                    borderWidth,
                    border,
                    RoundedCornerShape(18.dp),
                ),
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = scaleIn(Motion.standard()) + fadeIn(Motion.standard()),
                exit = scaleOut(Motion.exit()) + fadeOut(Motion.exit()),
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(22.dp)
                            .background(colors.primary, CircleShape)
                            .border(2.dp, colors.surfaceContainerLow, CircleShape),
                ) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = colors.onPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) colors.primary else colors.onSurface,
        )
        Text(stringResource(body), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun ZoomGroup() {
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
internal fun PositionButton(mode: Int, onClick: () -> Unit) {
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
