package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.routing.RouteAltitudeData
import app.organicmaps.sdk.routing.RouteSurfaceStats
import app.organicmaps.sdk.util.StringUtils
import kotlin.math.abs
import kotlin.math.roundToInt

/** Steepness bands, from easy to hard, as hikers read them. */
private val GradeColors =
    listOf(
        3.0 to Color(0xFF8DBF8B),
        8.0 to Color(0xFFE3C565),
        15.0 to Color(0xFFE0975A),
        Double.MAX_VALUE to Color(0xFFC6553F),
    )

private fun gradeColor(percent: Double): Color = GradeColors.first { abs(percent) < it.first }.second

fun formatLength(meters: Double, context: android.content.Context): String =
    StringUtils.nativeFormatDistance(meters).toString(context)

fun formatAltitude(meters: Number): String = Framework.nativeFormatAltitude(meters.toDouble())

/** Ascent still ahead once [traveledM] of the route are behind. */
fun remainingAscent(data: RouteAltitudeData, traveledM: Double): Int {
    var ascent = 0.0
    for (i in 1 until data.size) {
        val from = data.getDistance(i - 1)
        val to = data.getDistance(i)
        if (to <= traveledM) continue
        val rise = data.getAltitude(i) - data.getAltitude(i - 1)
        if (rise <= 0) continue
        // Only the part of a partly travelled step still counts.
        val share = if (from < traveledM && to > from) (to - traveledM) / (to - from) else 1.0
        ascent += rise * share
    }
    return ascent.roundToInt()
}

@Composable
fun ClimbStats(data: RouteAltitudeData, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier) {
        ClimbStat(Icons.Outlined.NorthEast, formatAltitude(data.totalAscent), R.string.route_ascent)
        ClimbStat(Icons.Outlined.SouthEast, formatAltitude(data.totalDescent), R.string.route_descent)
    }
}

@Composable
private fun ClimbStat(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, @StringRes label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Elevation along the route, filled in the colour of its steepness. Touching it shows the height at that point
 * and marks the place on the map; [progressM] draws where the user is while navigating.
 */
@Composable
fun ElevationProfile(
    data: RouteAltitudeData,
    modifier: Modifier = Modifier,
    height: Dp = 88.dp,
    progressM: Double? = null,
    interactive: Boolean = true,
    labels: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val size = data.size
    if (size < 2) return
    val total = data.getDistance(size - 1).coerceAtLeast(1.0)
    val minAlt = (0 until size).minOf { data.getAltitude(it) }
    val maxAlt = (0 until size).maxOf { data.getAltitude(it) }
    // Keep flat routes from looking dramatic: never stretch less than 40 m over the full height.
    val span = (maxAlt - minAlt).coerceAtLeast(40)
    var touch by remember(data) { mutableStateOf<Float?>(null) }

    Column(modifier) {
        Box {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .let {
                        if (!interactive) {
                            it
                        } else {
                            it.pointerInput(data) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    fun update(x: Float) {
                                        val fraction = (x / this.size.width).coerceIn(0f, 1f)
                                        touch = fraction
                                        Framework.nativeRouteSetElevationActivePoint(fraction * total, false)
                                    }
                                    update(down.position.x)
                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (change.pressed) {
                                            update(change.position.x)
                                            change.consume()
                                        }
                                    } while (event.changes.any { it.pressed })
                                    touch = null
                                    Framework.nativeRouteRemoveElevationActivePoint()
                                }
                            }
                        }
                    },
            ) {
                val w = this.size.width
                val h = this.size.height
                val top = 6.dp.toPx()
                fun x(i: Int) = (data.getDistance(i) / total * w).toFloat()
                fun y(alt: Int) = top + (h - top) * (1f - (alt - minAlt).toFloat() / span)

                for (i in 1 until size) {
                    val run = data.getDistance(i) - data.getDistance(i - 1)
                    val grade = if (run > 0) (data.getAltitude(i) - data.getAltitude(i - 1)) / run * 100 else 0.0
                    val band =
                        Path().apply {
                            moveTo(x(i - 1), h)
                            lineTo(x(i - 1), y(data.getAltitude(i - 1)))
                            lineTo(x(i), y(data.getAltitude(i)))
                            lineTo(x(i), h)
                            close()
                        }
                    drawPath(
                        band,
                        Brush.verticalGradient(
                            listOf(gradeColor(grade), gradeColor(grade).copy(alpha = 0.35f)),
                            startY = top,
                            endY = h,
                        ),
                    )
                }
                val line =
                    Path().apply {
                        moveTo(x(0), y(data.getAltitude(0)))
                        for (i in 1 until size) lineTo(x(i), y(data.getAltitude(i)))
                    }
                drawPath(line, colors.onSurface.copy(alpha = 0.55f), style = Stroke(1.5.dp.toPx()))

                val marker = touch?.let { it * w } ?: progressM?.let { (it / total * w).toFloat() }
                if (marker != null) {
                    drawLine(colors.onSurface, Offset(marker, 0f), Offset(marker, h), 1.5.dp.toPx())
                    val alt = altitudeAt(data, marker / w * total)
                    drawCircle(colors.surface, 6.dp.toPx(), Offset(marker, y(alt)))
                    drawCircle(colors.primary, 4.dp.toPx(), Offset(marker, y(alt)))
                }
            }
            if (labels) {
                val shown = touch
                if (shown != null) {
                    Text(
                        formatAltitude(altitudeAt(data, shown * total)) + " · " + formatLength(shown * total, context),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimary,
                        modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .background(colors.primary, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                } else {
                    Text(
                        formatAltitude(maxAlt),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp),
                    )
                }
            }
        }
        if (labels) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    formatAltitude(minAlt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatLength(total, context),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private fun altitudeAt(data: RouteAltitudeData, distance: Double): Int {
    for (i in 1 until data.size) {
        val to = data.getDistance(i)
        if (distance <= to) {
            val from = data.getDistance(i - 1)
            val t = if (to > from) (distance - from) / (to - from) else 0.0
            return (data.getAltitude(i - 1) + (data.getAltitude(i) - data.getAltitude(i - 1)) * t).roundToInt()
        }
    }
    return data.getAltitude(data.size - 1)
}

private data class Share(@StringRes val label: Int, val color: Color, val meters: Double)

private val SurfaceKinds =
    listOf(
        RouteSurfaceStats.SURFACE_PAVED_GOOD to (R.string.surface_paved_good to Color(0xFF5F6B72)),
        RouteSurfaceStats.SURFACE_PAVED_BAD to (R.string.surface_paved_bad to Color(0xFF97A2A8)),
        RouteSurfaceStats.SURFACE_UNPAVED_GOOD to (R.string.surface_unpaved_good to Color(0xFFC9A777)),
        RouteSurfaceStats.SURFACE_UNPAVED_BAD to (R.string.surface_unpaved_bad to Color(0xFF946642)),
        RouteSurfaceStats.SURFACE_UNKNOWN to (R.string.surface_unknown to Color(0xFFD9D3C7)),
    )

private val WayKinds =
    listOf(
        RouteSurfaceStats.WAY_PATH to (R.string.way_path to Color(0xFF5E8A49)),
        RouteSurfaceStats.WAY_TRACK to (R.string.way_track to Color(0xFFB28B5B)),
        RouteSurfaceStats.WAY_FOOTWAY to (R.string.way_footway to Color(0xFFA9CB97)),
        RouteSurfaceStats.WAY_CYCLEWAY to (R.string.way_cycleway to Color(0xFF4F90A8)),
        RouteSurfaceStats.WAY_MINOR_ROAD to (R.string.way_minor_road to Color(0xFFC7C0B2)),
        RouteSurfaceStats.WAY_MAJOR_ROAD to (R.string.way_major_road to Color(0xFF7E8285)),
        RouteSurfaceStats.WAY_STEPS to (R.string.way_steps to Color(0xFFD27B52)),
        RouteSurfaceStats.WAY_FERRY to (R.string.way_ferry to Color(0xFF5B7FB7)),
        RouteSurfaceStats.WAY_OTHER to (R.string.way_other to Color(0xFFE2DCD0)),
    )

/** Surfaces and way types: a summary line that opens into Komoot-style bars with their lengths. */
@Composable
fun SurfaceBreakdown(stats: RouteSurfaceStats, modifier: Modifier = Modifier) {
    val surfaces = SurfaceKinds.map { (i, kind) -> Share(kind.first, kind.second, stats.surfaceMeters[i]) }
    val ways = WayKinds.map { (i, kind) -> Share(kind.first, kind.second, stats.wayMeters[i]) }
    val total = surfaces.sumOf { it.meters }
    if (total <= 0) return
    val paved = stats.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_GOOD] +
        stats.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_BAD]
    val unpaved = stats.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_GOOD] +
        stats.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_BAD]
    var open by remember { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (open) 180f else 0f, Motion.standard(), label = "chevron")

    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = !open }
                .padding(vertical = 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.route_surfaces), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                ShareBar(surfaces, total)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(
                        R.string.route_paved_summary,
                        (paved / total * 100).roundToInt(),
                        (unpaved / total * 100).roundToInt(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(chevron))
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(Motion.standard()) + fadeIn(Motion.standard()),
            exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
        ) {
            Column {
                Legend(surfaces)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.route_way_types), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                ShareBar(ways, ways.sumOf { it.meters })
                Spacer(Modifier.height(4.dp))
                Legend(ways)
            }
        }
    }
}

@Composable
private fun ShareBar(shares: List<Share>, total: Double) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
    ) {
        shares.filter { it.meters > 0 }.forEach {
            Box(Modifier.weight((it.meters / total).toFloat().coerceAtLeast(0.005f)).height(10.dp).background(it.color))
        }
    }
}

@Composable
private fun Legend(shares: List<Share>) {
    val context = LocalContext.current
    Column(Modifier.padding(top = 4.dp)) {
        shares.filter { it.meters >= 1 }.sortedByDescending { it.meters }.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Box(Modifier.size(10.dp).background(it.color, RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(it.label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatLength(it.meters, context),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
