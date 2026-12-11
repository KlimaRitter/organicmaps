package app.organicmaps.next.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Navigation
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.routing.ResultCodes

private val Modes =
    listOf(
        Triple(Router.Vehicle, Icons.Outlined.DirectionsCar, R.string.mode_car),
        Triple(Router.Pedestrian, Icons.AutoMirrored.Outlined.DirectionsWalk, R.string.mode_walk),
        Triple(Router.Bicycle, Icons.AutoMirrored.Outlined.DirectionsBike, R.string.mode_bike),
        Triple(Router.Transit, Icons.Outlined.DirectionsBus, R.string.mode_transit),
    )

/** Route preview: endpoints, travel mode, the summary and a single big Start. */
@Composable
fun RoutePlanSheet(model: RouteModel, onStart: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(top = 20.dp, bottom = 16.dp)) {
            Endpoints(model)
            Spacer(Modifier.height(16.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Modes.forEachIndexed { i, (router, icon, label) ->
                    SegmentedButton(
                        selected = model.router == router,
                        onClick = { model.selectRouter(router) },
                        shape = SegmentedButtonDefaults.itemShape(i, Modes.size),
                        icon = {},
                        label = { Icon(icon, stringResource(label), Modifier.size(20.dp)) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Status(model, onStart)
        }
    }
}

@Composable
private fun Endpoints(model: RouteModel) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 8.dp)) {
        Column(Modifier.weight(1f)) {
            EndpointRow(dot = true, label = endpointName(model.start, isStart = true))
            Box(
                Modifier.padding(
                    start = 5.dp,
                ).width(2.dp).height(14.dp).background(MaterialTheme.colorScheme.outlineVariant),
            )
            EndpointRow(dot = false, label = endpointName(model.end, isStart = false))
        }
        Column {
            IconButton(
                onClick = model::cancel,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            ) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
            IconButton(onClick = model::swap) { Icon(Icons.Outlined.SwapVert, stringResource(R.string.route_swap)) }
        }
    }
}

@Composable
private fun endpointName(point: MapObject?, isStart: Boolean): String = when {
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
private fun Status(model: RouteModel, onStart: () -> Unit) {
    val context = LocalContext.current
    val phase =
        when {
            model.error != null -> Phase.Failed
            model.building -> Phase.Building
            model.summary != null || model.transitSeconds > 0 -> Phase.Ready
            else -> Phase.Idle
        }
    AnimatedContent(
        targetState = phase,
        transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
        label = "routeStatus",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) { shown ->
        when (shown) {
            Phase.Building -> {
                val progress by animateFloatAsState(model.progress / 100f, Motion.standard(), label = "build")
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text(stringResource(R.string.route_building), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
            Phase.Ready -> {
                val info = model.summary
                val seconds = info?.totalTimeInSeconds ?: model.transitSeconds
                Column {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            formatDuration(context, seconds),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        val distance = info?.distToTarget?.takeIf { it.isValid }?.toString(context)
                        Text(
                            listOfNotNull(
                                distance,
                                stringResource(R.string.route_arrive, formatArrival(context, seconds)),
                            )
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    // Walking and cycling routes show their climb, profile and ground, like a tour planner.
                    val altitude = model.altitude
                    val surfaces = model.surfaces
                    if (altitude != null || surfaces != null) {
                        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                            if (altitude != null) {
                                ClimbStats(altitude, Modifier.padding(bottom = 10.dp))
                                ElevationProfile(altitude)
                                Spacer(Modifier.height(8.dp))
                            }
                            if (surfaces != null) SurfaceBreakdown(surfaces)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Outlined.Navigation, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.route_start), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Phase.Failed -> {
                val error = model.error
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(stringResource(errorText(error?.code ?: 0)), style = MaterialTheme.typography.bodyMedium)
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
            Phase.Idle -> {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.route_pick_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }
}

private fun errorText(code: Int): Int = when (code) {
    ResultCodes.NO_POSITION -> R.string.route_error_no_position
    ResultCodes.NEED_MORE_MAPS, ResultCodes.FILE_TOO_OLD -> R.string.route_error_maps
    ResultCodes.START_POINT_NOT_FOUND, ResultCodes.END_POINT_NOT_FOUND -> R.string.route_error_point
    ResultCodes.TRANSIT_ROUTE_NOT_FOUND_NO_NETWORK -> R.string.route_error_transit
    else -> R.string.route_error_generic
}
