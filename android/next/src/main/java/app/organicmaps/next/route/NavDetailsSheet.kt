package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.theme.Motion

/** What a tap on the navigation card opens. */
enum class NavDetail(@StringRes val label: Int) {
    Route(R.string.nav_details_route),
    Elevation(R.string.nav_details_elevation),
    Weather(R.string.nav_details_weather),
}

/**
 * The trip in full, a tap away from the navigation card: where it goes and how to change it, the whole elevation
 * profile with the way behind marked, and the weather along the way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavDetailsSheet(model: RouteModel, initial: NavDetail, onDismiss: () -> Unit) {
    val tabs = buildList {
        add(NavDetail.Route)
        if (model.altitude?.let { it.size > 1 } == true) add(NavDetail.Elevation)
        if (model.weather != null) add(NavDetail.Weather)
    }
    var tab by remember { mutableStateOf(initial.takeIf { it in tabs } ?: NavDetail.Route) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            if (tabs.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    tabs.forEachIndexed { i, it ->
                        SegmentedButton(
                            selected = tab == it,
                            onClick = { tab = it },
                            shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                            icon = {},
                            label = { Text(stringResource(it.label)) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
                label = "navDetail",
            ) { shown ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    when (shown) {
                        NavDetail.Route -> RouteTab(model, onDismiss)
                        NavDetail.Elevation -> ElevationTab(model)
                        NavDetail.Weather -> model.weather?.let {
                            WeatherSection(
                                it,
                                onMap = model.weatherOnMap,
                                onEnable = model::enableWeather,
                                onRetry = model::loadWeather,
                                onToggleMap = model::showWeatherOnMap,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteTab(model: RouteModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val info = model.info
    if (info != null) {
        val seconds = info.totalTimeInSeconds
        Text(
            formatArrival(context, seconds),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.primary,
        )
        Text(
            listOfNotNull(
                formatDuration(context, seconds),
                info.distToTarget?.takeIf { it.isValid }?.toString(context),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
    }
    Waypoint(endpointName(model.start, isStart = true), hollow = true)
    Box(Modifier.padding(start = 5.dp).width(2.dp).height(14.dp).background(colors.outlineVariant))
    Waypoint(endpointName(model.end, isStart = false), hollow = false)
    model.transit?.let {
        Spacer(Modifier.height(16.dp))
        TransitTimeline(
            it,
            startName = endpointName(model.start, isStart = true),
            endName = endpointName(model.end, isStart = false),
        )
    }
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                onDismiss()
                model.editRoute()
            },
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nav_edit_route))
        }
        FilledTonalButton(
            onClick = {
                onDismiss()
                model.cancel()
            },
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.errorContainer,
                contentColor = colors.onErrorContainer,
            ),
            modifier = Modifier.height(48.dp),
        ) {
            Icon(Icons.Outlined.Close, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nav_end))
        }
    }
    Text(
        stringResource(R.string.nav_edit_route_hint),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Waypoint(label: String, hollow: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 28.dp)) {
        Box(
            Modifier
                .size(12.dp)
                .let {
                    if (hollow) {
                        it.border(3.dp, colors.primary, CircleShape)
                    } else {
                        it.background(colors.tertiary, CircleShape)
                    }
                },
        )
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ElevationTab(model: RouteModel) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val altitude = model.altitude ?: return
    val completion = (model.info?.completionPercent ?: 0.0) / 100.0
    val traveled = altitude.getDistance(altitude.size - 1) * completion
    ClimbStats(altitude)
    Spacer(Modifier.height(12.dp))
    ElevationProfile(altitude, height = 180.dp, progressM = traveled)
    Spacer(Modifier.height(12.dp))
    Text(
        "↑ " + formatAltitude(remainingAscent(altitude, traveled)) + " " + stringResource(R.string.nav_climb_left),
        style = MaterialTheme.typography.titleSmall,
        color = colors.primary,
    )
    nextClimb(altitude, traveled)?.let { climb ->
        Text(
            stringResource(
                R.string.nav_climb_ahead,
                formatLength(climb.inM, context),
                formatAltitude(climb.riseM),
                climb.maxGrade,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    var tile by remember { mutableStateOf<RouteTile?>(null) }
    tile?.let { RouteTilePopup(model, it, onDismiss = { tile = null }) }
    model.surfaces?.let {
        SurfaceBreakdown(
            it,
            onOpen = { kind -> tile = if (kind == SectionKind.Surface) RouteTile.Surface else RouteTile.Ways },
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}
