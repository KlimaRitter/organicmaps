package app.organicmaps.next.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.routing.FollowedTrackInfo
import app.organicmaps.sdk.routing.ResultCodes
import app.organicmaps.sdk.routing.RouteMarkType
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val Modes =
    listOf(
        Triple(Router.Vehicle, Icons.Outlined.DirectionsCar, R.string.mode_car),
        Triple(Router.Pedestrian, Icons.AutoMirrored.Outlined.DirectionsWalk, R.string.mode_walk),
        Triple(Router.Bicycle, Icons.AutoMirrored.Outlined.DirectionsBike, R.string.mode_bike),
        Triple(Router.Transit, Icons.Outlined.DirectionsBus, R.string.mode_transit),
    )

private enum class Detent { Peek, Half, Full }

/**
 * Route preview as a sheet the user drags between three heights, like Komoot: just the summary and Start, the
 * summary with the elevation profile, or every detail. Dragging the content grows the sheet before it scrolls.
 */
@Composable
fun RoutePlanSheet(model: RouteModel, onStart: () -> Unit) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val maxPx = with(density) { (LocalConfiguration.current.screenHeightDp.dp * 0.66f).toPx() }

    // Content heights that end each detent, measured from the scrolled column.
    var contentPx by remember { mutableIntStateOf(0) }
    var peekPx by remember { mutableIntStateOf(0) }
    var halfPx by remember { mutableIntStateOf(0) }
    var detent by rememberSaveable { mutableStateOf(Detent.Half) }
    var heightPx by remember { mutableFloatStateOf(-1f) }
    var settling by remember { mutableStateOf<Job?>(null) }

    val fullAnchor = minOf(contentPx.toFloat(), maxPx)
    val anchors =
        mapOf(
            Detent.Peek to minOf(peekPx.toFloat(), fullAnchor),
            Detent.Half to minOf(halfPx.toFloat().takeIf { it > 0 } ?: fullAnchor, fullAnchor),
            Detent.Full to fullAnchor,
        )
    val minAnchor = anchors.getValue(Detent.Peek)
    // The nested scroll connection is remembered once and reads the latest anchors through these.
    val fullAnchorState = rememberUpdatedState(fullAnchor)
    val minAnchorState = rememberUpdatedState(minAnchor)
    val anchorsState = rememberUpdatedState(anchors)

    fun settle(velocity: Float) {
        val current = heightPx
        val sorted = anchorsState.value.entries.sortedBy { it.value }
        val target =
            when {
                // A quick flick moves one detent in its direction; otherwise the nearest one wins.
                velocity < -800f -> sorted.firstOrNull { it.value > current + 1 } ?: sorted.last()

                velocity > 800f -> sorted.lastOrNull { it.value < current - 1 } ?: sorted.first()

                else -> sorted.minBy { abs(it.value - current) }
            }
        detent = target.key
        settling?.cancel()
        settling =
            scope.launch {
                animate(current, target.value, animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f)) { v, _ ->
                    heightPx = v
                }
            }
    }

    fun dragBy(delta: Float): Float {
        settling?.cancel()
        val before = heightPx
        heightPx = (heightPx - delta).coerceIn(minAnchorState.value, fullAnchorState.value)
        return before - heightPx
    }

    // Follows content changes, such as a new route, without leaving the chosen detent.
    LaunchedEffect(anchors) {
        val target = anchors.getValue(detent)
        if (target <= 0f) return@LaunchedEffect
        if (heightPx < 0f) {
            heightPx = target
        } else {
            animate(heightPx, target, animationSpec = spring(stiffness = 500f)) { v, _ -> heightPx = v }
        }
    }

    val nested =
        remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    // Finger up: grow the sheet first, then let the content scroll.
                    if (available.y >= 0f || heightPx >= fullAnchorState.value) return Offset.Zero
                    return Offset(0f, -dragBy(available.y))
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    // Finger down with the content at its top: shrink the sheet.
                    if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                    return Offset(0f, -dragBy(available.y))
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val atRest = anchorsState.value.values.any { abs(it - heightPx) < 1f }
                    if (atRest && heightPx >= fullAnchorState.value && scroll.value > 0) return Velocity.Zero
                    if (atRest && available.y < 0f && heightPx >= fullAnchorState.value) return Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            DragHandle(
                Modifier.draggable(
                    rememberDraggableState { dragBy(it) },
                    Orientation.Vertical,
                    onDragStopped = { settle(it) },
                ),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .let { if (heightPx >= 0f) it.height(with(density) { heightPx.toDp() }) else it }
                    .nestedScroll(nested)
                    .verticalScroll(scroll),
            ) {
                Column(Modifier.onSizeChanged { contentPx = it.height }) {
                    PlanContent(
                        model,
                        onPeekEnd = { peekPx = it },
                        onHalfEnd = { halfPx = it },
                    )
                }
            }
            if ((model.summary != null || model.transitSeconds > 0) && !model.reordering) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Button(onClick = onStart, modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Outlined.Navigation, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.route_start), style = MaterialTheme.typography.titleSmall)
                    }
                    FilledTonalButton(onClick = model::startDemo, modifier = Modifier.height(52.dp)) {
                        Icon(Icons.Outlined.PlayCircle, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.route_demo), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DragHandle(modifier: Modifier) {
    val description = stringResource(R.string.route_sheet_handle)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = description },
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

/** Summary and way of travel first, so the smallest detent answers "how long, and how?"; then plan and details. */
@Composable
private fun PlanContent(model: RouteModel, onPeekEnd: (Int) -> Unit, onHalfEnd: (Int) -> Unit) {
    Status(model)
    Spacer(Modifier.height(12.dp))
    // The way of travel stays in the smallest detent: switching it is the first thing a plan is for.
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .onPlaced {
                if ((model.variants.size < 2 && model.roundTrip == null) ||
                    model.reordering
                ) {
                    onPeekEnd((it.positionInParent().y + it.size.height).toInt())
                }
            },
    ) {
        // A track or a loop is followed on foot, by bike or by car; there is no transit along it.
        val modes =
            if (model.track != null || model.roundTrip != null) Modes.filter { it.first != Router.Transit } else Modes
        modes.forEachIndexed { i, (router, icon, label) ->
            SegmentedButton(
                selected = model.router == router,
                onClick = { model.selectRouter(router) },
                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                icon = {},
                label = { Icon(icon, stringResource(label), Modifier.size(20.dp)) },
            )
        }
    }
    // A loop's length stays in the smallest detent too: tuning it is what a loop is planned with.
    val trip = model.roundTrip
    if (trip != null && !model.reordering) {
        RoundTripLength(
            trip,
            onResize = model::resizeRoundTrip,
            modifier =
                Modifier
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                    .onPlaced {
                        if (model.variants.size < 2) onPeekEnd((it.positionInParent().y + it.size.height).toInt())
                    },
        )
    }
    // Several routes on offer: they are the choice to make before anything else, so they stay in view too.
    if (model.variants.size > 1 && !model.reordering) {
        RouteVariants(
            model,
            Modifier
                .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                .onPlaced { onPeekEnd((it.positionInParent().y + it.size.height).toInt()) },
        )
    }
    Spacer(Modifier.height(8.dp))
    val track = model.track
    when {
        track != null -> TrackEndpoints(track, onReverse = model::reverseTrack)
        model.reordering -> StopOrderEditor(model)
        else -> Endpoints(model)
    }
    if (model.roundTrip != null && !model.reordering) {
        TextButton(onClick = model::shuffleRoundTrip, modifier = Modifier.padding(start = 8.dp)) {
            Icon(Icons.Outlined.Casino, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.round_trip_other))
        }
    }
    if (!model.reordering) RouteMapsCard(model.maps, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
    // Details stay one tap away, so the plan is short enough to read at a glance.
    var tile by remember { mutableStateOf<RouteTile?>(null) }
    tile?.let { RouteTilePopup(model, it, onDismiss = { tile = null }) }
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .onPlaced { onHalfEnd((it.positionInParent().y + it.size.height).toInt()) },
    ) {
        if (!model.reordering) RouteTiles(model, onOpen = { tile = it }, modifier = Modifier.padding(top = 12.dp))
        model.transit?.let {
            Spacer(Modifier.height(12.dp))
            TransitTimeline(
                it,
                startName = endpointName(model.start, isStart = true),
                endName = endpointName(model.end, isStart = false),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** Start, the stops on the way and the destination, with a way to add or drop a stop. */
@Composable
private fun Endpoints(model: RouteModel) {
    val colors = MaterialTheme.colorScheme
    val stops = model.points.filter { it.mPointType == RouteMarkType.Intermediate }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 8.dp)) {
        Column(Modifier.weight(1f)) {
            EndpointRow(dot = true, label = endpointName(model.start, isStart = true))
            stops.forEach { stop ->
                Rail()
                StopRow(
                    label = stop.mTitle?.ifBlank { null } ?: stop.mSubtitle?.ifBlank { null }
                        ?: stringResource(R.string.route_stop),
                    onRemove = { model.removeStop(stop) },
                )
            }
            Rail()
            EndpointRow(dot = false, label = endpointName(model.end, isStart = false))
        }
        IconButton(onClick = model::swap) { Icon(Icons.Outlined.SwapVert, stringResource(R.string.route_swap)) }
    }
    Row(Modifier.padding(start = 8.dp)) {
        if (model.canAddStop && model.end != null) {
            TextButton(onClick = model::startStopPick) {
                Icon(Icons.Outlined.AddLocationAlt, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.route_add_stop))
            }
        }
        if (stops.isNotEmpty()) {
            TextButton(onClick = model::startReorder) {
                Icon(Icons.Outlined.Reorder, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.route_reorder))
            }
        }
    }
    if (model.stopLimitReached) {
        Text(
            stringResource(R.string.route_stop_limit),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

/** Following a saved track: the way leads from here to the track, then along it. */
@Composable
private fun TrackEndpoints(track: FollowedTrackInfo, onReverse: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 8.dp)) {
        Column(Modifier.weight(1f)) {
            EndpointRow(dot = true, label = stringResource(R.string.route_my_position))
            Rail()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                Icon(Icons.Outlined.Route, null, tint = colors.primary, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        track.name.ifBlank { stringResource(R.string.track_unnamed) },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            if (track.isReversed) R.string.track_follow_reversed else R.string.track_follow_hint,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        if (track.canReverse()) {
            IconButton(onClick = onReverse) { Icon(Icons.Outlined.SwapVert, stringResource(R.string.track_reverse)) }
        }
    }
    if (track.endsAtGap()) {
        Text(
            stringResource(R.string.track_ends_at_gap),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Rail() {
    Box(
        Modifier.padding(start = 5.dp).width(2.dp).height(14.dp).background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun StopRow(label: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 32.dp)) {
        Box(Modifier.padding(horizontal = 2.dp).size(8.dp).background(colors.outline, CircleShape))
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Outlined.Close,
                stringResource(R.string.route_remove_stop),
                Modifier.size(18.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun endpointName(point: MapObject?, isStart: Boolean): String = when {
    point == null -> stringResource(if (isStart) R.string.route_choose_start else R.string.route_choose_end)
    point.isMyPosition -> stringResource(R.string.route_my_position)
    else -> point.title.ifBlank { point.subtitle }
}

@Composable
private fun EndpointRow(dot: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 32.dp)) {
        val color = MaterialTheme.colorScheme.primary
        Box(
            Modifier
                .size(12.dp)
                .let {
                    if (dot) {
                        it.border(
                            3.dp,
                            color,
                            CircleShape,
                        )
                    } else {
                        it.background(MaterialTheme.colorScheme.tertiary, CircleShape)
                    }
                },
        )
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private enum class Phase { Building, Ready, Failed, Idle }

@Composable
private fun Status(model: RouteModel) {
    val context = LocalContext.current
    val phase =
        when {
            model.error != null -> Phase.Failed
            model.building -> Phase.Building
            model.summary != null || model.transitSeconds > 0 -> Phase.Ready
            else -> Phase.Idle
        }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 20.dp, end = 8.dp)) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
            label = "routeStatus",
            modifier = Modifier.weight(1f),
        ) { shown ->
            when (shown) {
                Phase.Building -> {
                    val progress by animateFloatAsState(model.progress / 100f, Motion.standard(), label = "build")
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(stringResource(R.string.route_building), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                }

                Phase.Ready -> {
                    val info = model.summary
                    val seconds = info?.totalTimeInSeconds ?: model.transitSeconds
                    Column {
                        Text(
                            formatDuration(context, seconds),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        val distance = info?.distToTarget?.takeIf { it.isValid }?.toString(context)
                        Text(
                            listOfNotNull(
                                distance,
                                stringResource(R.string.route_arrive, formatArrival(context, seconds)),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        model.transit?.let { TransitStrip(it, Modifier.padding(top = 8.dp)) }
                    }
                }

                Phase.Failed -> {
                    val error = model.error
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(
                            stringResource(errorText(error?.code ?: 0)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!error?.missingMaps.isNullOrEmpty()) {
                                Button(onClick = model::downloadMissingMaps) {
                                    Text(stringResource(R.string.route_download_maps))
                                }
                            }
                            FilledTonalButton(onClick = model::retry) { Text(stringResource(R.string.route_retry)) }
                        }
                    }
                }

                Phase.Idle ->
                    Text(
                        stringResource(R.string.route_pick_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
            }
        }
        IconButton(
            onClick = model::cancel,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        ) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
    }
}

private fun errorText(code: Int): Int = when (code) {
    ResultCodes.NO_POSITION -> R.string.route_error_no_position
    ResultCodes.NEED_MORE_MAPS, ResultCodes.FILE_TOO_OLD -> R.string.route_error_maps
    ResultCodes.START_POINT_NOT_FOUND, ResultCodes.END_POINT_NOT_FOUND -> R.string.route_error_point
    ResultCodes.TRANSIT_ROUTE_NOT_FOUND_NO_NETWORK -> R.string.route_error_transit
    else -> R.string.route_error_generic
}

/** While a stop is being picked: the map stays free, with a word on what to do and a way out. */
@Composable
fun StopPickCard(onSearch: () -> Unit, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerLow,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AddLocationAlt, null, Modifier.size(22.dp), tint = colors.primary)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.route_add_stop), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                stringResource(R.string.route_pick_stop_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, end = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                FilledTonalButton(onClick = onSearch) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.route_pick_stop_search))
                }
            }
        }
    }
}
