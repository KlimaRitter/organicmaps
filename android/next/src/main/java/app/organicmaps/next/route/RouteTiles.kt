package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.pressScale
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.routing.RouteAltitudeData
import app.organicmaps.sdk.routing.RouteSurfaceStats
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The details of a route that open from a tile. */
enum class RouteTile(@StringRes val label: Int) {
    Elevation(R.string.route_tile_elevation),
    Weather(R.string.route_tile_weather),
    Ways(R.string.route_tile_ways),
    Surface(R.string.route_tile_surface),
}

/**
 * One number per detail of the route, side by side: the climb, the weather, the main way type and how much is paved.
 * Each opens its full detail as a card over the map, so the plan stays short.
 */
@Composable
fun RouteTiles(model: RouteModel, onOpen: (RouteTile) -> Unit, modifier: Modifier = Modifier) {
    val altitude = model.altitude?.takeIf { it.size > 1 }
    val surfaces = model.surfaces?.takeIf { it.surfaceMeters.sum() > 0 }
    val weather = model.weather
    if (altitude == null && surfaces == null && weather == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        altitude?.let {
            Tile(RouteTile.Elevation, upAndDown(it), { onOpen(RouteTile.Elevation) }) {
                Sparkline(it)
            }
        }
        weather?.let {
            val ready = it as? RouteWeather.Ready
            val now = ready?.samples?.firstOrNull()
            val value = when {
                now != null -> "${now.temperature.roundToInt()}° · ${ready.samples.maxOf { s -> s.rainChance }} %"
                it is RouteWeather.Loading -> "…"
                it is RouteWeather.Off -> stringResource(R.string.route_tile_weather_off)
                else -> "–"
            }
            Tile(RouteTile.Weather, value, { onOpen(RouteTile.Weather) }) {
                Icon(
                    now?.let { s -> weatherIcon(s) } ?: Icons.Outlined.Cloud,
                    null,
                    Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        surfaces?.let {
            val ways = it.metersOf(SectionKind.Way)
            val top = SectionKind.Way.classes().maxBy { c -> ways[c.index] }
            val share = (ways[top.index] / ways.sum() * 100).roundToInt()
            Tile(RouteTile.Ways, "$share % " + stringResource(top.label), { onOpen(RouteTile.Ways) }) {
                ShareBar(it, SectionKind.Way)
            }
            val paved = it.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_GOOD] +
                it.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_BAD]
            Tile(
                RouteTile.Surface,
                stringResource(R.string.route_tile_paved, (paved / it.surfaceMeters.sum() * 100).roundToInt()),
                { onOpen(RouteTile.Surface) },
            ) {
                ShareBar(it, SectionKind.Surface)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tile(
    tile: RouteTile,
    value: String,
    onClick: () -> Unit,
    graphic: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .weight(1f)
            .height(88.dp)
            .scale(pressScale(interaction))
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainer)
            .clickable(interaction, LocalIndication.current, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(stringResource(tile.label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.CenterStart) { graphic() }
        val style = MaterialTheme.typography.titleSmall
        // Shrinks before it cuts, so "↑ 120 ↓ 340 m" stays whole in a quarter of the width.
        BasicText(
            value,
            style = style.copy(color = colors.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        )
    }
}

/** "↑15 ↓32 m": both ways in the width of a tile, the unit said once. */
private fun upAndDown(data: RouteAltitudeData): String {
    val up = formatAltitude(data.totalAscent)
    val down = formatAltitude(data.totalDescent)
    val unit = down.takeLastWhile { !it.isDigit() }
    return "↑" + up.removeSuffix(unit).trim() + " ↓" + down
}

@Composable
private fun Sparkline(data: RouteAltitudeData) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val total = data.getDistance(data.size - 1).coerceAtLeast(1.0)
        val minAlt = (0 until data.size).minOf { data.getAltitude(it) }
        val span = ((0 until data.size).maxOf { data.getAltitude(it) } - minAlt).coerceAtLeast(20)
        val path = Path()
        for (i in 0 until data.size) {
            val x = (data.getDistance(i) / total).toFloat() * size.width
            val y = size.height - (data.getAltitude(i) - minAlt).toFloat() / span * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun ShareBar(stats: RouteSurfaceStats, kind: SectionKind) {
    val meters = stats.metersOf(kind)
    val total = meters.sum()
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
    ) {
        kind.classes().filter { meters[it.index] >= 1 }.forEach {
            Box(
                Modifier
                    .weight((meters[it.index] / total).toFloat().coerceAtLeast(0.01f))
                    .height(8.dp)
                    .background(it.color),
            )
        }
    }
}

/** A tile's full detail, floating over a dimmed map. */
@Composable
fun RouteTilePopup(model: RouteModel, tile: RouteTile, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(
            visibleState = shown,
            enter = scaleIn(Motion.sheet(), initialScale = 0.92f) + fadeIn(Motion.standard()),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainerLow,
                shadowElevation = 16.dp,
                // The card fits its content without scrolling; on a short screen the sketch gives up height.
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .heightIn(max = LocalConfiguration.current.screenHeightDp.dp - 64.dp),
            ) {
                Column(Modifier.padding(start = 20.dp, end = 12.dp, bottom = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Text(
                            stringResource(tile.label),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = colors.surfaceContainerHighest,
                            ),
                        ) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                        TileDetail(model, tile, onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TileDetail(model: RouteModel, tile: RouteTile, onDismiss: () -> Unit) {
    // A picked row keeps its stretches in colour in the sketch; picking it again lets go.
    var focus by remember(tile) { mutableStateOf<Int?>(null) }
    val pick = { key: Int -> focus = if (focus == key) null else key }
    when (tile) {
        RouteTile.Elevation -> model.altitude?.let { data ->
            val runs = remember(data) { data.gradeRuns() }
            Sketch(runs, data.getDistance(data.size - 1), stringResource(R.string.route_tile_elevation), focus)
            ClimbStats(data)
            Spacer(Modifier.height(14.dp))
            ElevationProfile(data, height = 120.dp)
            Spacer(Modifier.height(10.dp))
            val labels =
                listOf(
                    R.string.route_grade_flat,
                    R.string.route_grade_moderate,
                    R.string.route_grade_steep,
                    R.string.route_grade_very_steep,
                )
            val bands = GradeColors.indices.mapNotNull { band ->
                val meters = runs.filter { it.key == band }.sumOf { it.endM - it.startM }
                if (meters <
                    1
                ) {
                    null
                } else {
                    LegendItem(band, GradeColors[band].second, stringResource(labels[band]), meters)
                }
            }
            Legend(bands, focus, pick)
        }
        RouteTile.Weather -> model.weather?.let { weather ->
            val samples = (weather as? RouteWeather.Ready)?.samples.orEmpty()
            val length = model.altitude?.let { it.getDistance(it.size - 1) }
                ?: model.surfaces?.runEndMeters?.lastOrNull()
                ?: samples.lastOrNull()?.distanceM
            if (length != null) {
                val color = MaterialTheme.colorScheme.primary
                Sketch(
                    listOf(SketchRun(0.0, length, 0, color)),
                    length,
                    stringResource(R.string.route_tile_weather),
                    null,
                    weatherMarkers(samples),
                )
            }
            WeatherSection(
                weather,
                onMap = model.weatherOnMap,
                onEnable = model::enableWeather,
                onRetry = model::loadWeather,
                onToggleMap = model::showWeatherOnMap,
            )
        }
        RouteTile.Ways -> model.surfaces?.let {
            Sketch(
                it.sketchRuns(SectionKind.Way),
                it.runEndMeters.lastOrNull() ?: 0.0,
                stringResource(R.string.route_way_types),
                focus,
            )
            BreakdownSection(
                it,
                SectionKind.Way,
                summary = null,
                startOpen = true,
                selected = focus,
                onSelect = pick,
            )
        }
        RouteTile.Surface -> model.surfaces?.let {
            val total = it.surfaceMeters.sum()
            val paved = it.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_GOOD] +
                it.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_BAD]
            val unpaved = it.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_GOOD] +
                it.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_BAD]
            Sketch(
                it.sketchRuns(SectionKind.Surface),
                it.runEndMeters.lastOrNull() ?: 0.0,
                stringResource(R.string.route_surfaces),
                focus,
            )
            BreakdownSection(
                it,
                SectionKind.Surface,
                summary = stringResource(
                    R.string.route_paved_summary,
                    (paved / total * 100).roundToInt(),
                    (unpaved / total * 100).roundToInt(),
                ),
                startOpen = true,
                selected = focus,
                onSelect = pick,
            )
        }
    }
}

private fun RouteSurfaceStats.sketchRuns(kind: SectionKind): List<SketchRun> {
    val colors = kind.classes().associate { it.index to it.color }
    return runs(kind).map { SketchRun(it.startM, it.endM, it.classIndex, colors[it.classIndex] ?: Color.Gray) }
}

/** A few forecasts spread along the route, so the sketch says where it rains, not only whether. */
private fun weatherMarkers(samples: List<WeatherSample>): List<SketchMarker> {
    if (samples.isEmpty()) return emptyList()
    val count = min(4, samples.size)
    val picked = if (count ==
        1
    ) {
        listOf(samples.first())
    } else {
        List(count) { samples[it * (samples.size - 1) / (count - 1)] }
    }
    return picked.distinct().map { sample ->
        SketchMarker(sample.distanceM) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                ) {
                    Icon(weatherIcon(sample), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("${sample.temperature.roundToInt()}°", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** The route's outline above a breakdown, when the route can be read; it is the same for every tile. */
@Composable
private fun ColumnScope.Sketch(
    runs: List<SketchRun>,
    lengthM: Double,
    description: String,
    focus: Int?,
    markers: List<SketchMarker> = emptyList(),
) {
    val shape = remember { loadRouteShape() } ?: return
    // Map context is read off the main thread and fades in when it's there.
    val outline by produceState(emptyList<OutlineFeature>(), shape) {
        value = withContext(Dispatchers.Default) { loadMapOutline(shape) }
    }
    // Terrain only where it is downloaded; it fades in like the outline.
    val relief by produceState<ReliefGrid?>(null, shape) {
        value = withContext(Dispatchers.Default) { loadRelief(shape) }
    }
    RouteSketch(
        shape,
        outline,
        runs,
        lengthM,
        description,
        focus = focus,
        markers = markers,
        modifier = Modifier.weight(1f, fill = false),
        relief = relief,
    )
    Spacer(Modifier.height(14.dp))
}
