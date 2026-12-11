package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
internal val GradeColors =
    listOf(
        3.0 to Color(0xFF8DBF8B),
        8.0 to Color(0xFFE3C565),
        15.0 to Color(0xFFE0975A),
        Double.MAX_VALUE to Color(0xFFC6553F),
    )

private fun gradeColor(percent: Double): Color = GradeColors.first { abs(percent) < it.first }.second

/** Index into [GradeColors] for a slope in percent, up or down alike. */
internal fun gradeBand(percent: Double): Int = GradeColors.indexOfFirst { abs(percent) < it.first }

/** The route in stretches of one steepness band, by distance from the start. */
internal fun RouteAltitudeData.gradeRuns(): List<SketchRun> {
    val runs = mutableListOf<SketchRun>()
    for (i in 1 until size) {
        val run = getDistance(i) - getDistance(i - 1)
        if (run <= 0) continue
        val band = gradeBand((getAltitude(i) - getAltitude(i - 1)) / run * 100)
        val last = runs.lastOrNull()
        if (last != null && last.key == band) {
            runs[runs.size - 1] = last.copy(endM = getDistance(i))
        } else {
            runs += SketchRun(getDistance(i - 1), getDistance(i), band, GradeColors[band].second)
        }
    }
    return runs
}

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

/** The next real climb ahead: where it starts (0 when already on it), how high it goes and its steepest part. */
data class Climb(val inM: Double, val riseM: Int, val maxGrade: Int)

private const val CLIMB_MIN_RISE = 15
private const val CLIMB_DROP_END = 10
private const val GRADE_MIN_RUN = 20.0

fun nextClimb(data: RouteAltitudeData, traveledM: Double): Climb? {
    var i = 1
    while (i < data.size) {
        if (data.getDistance(i) <= traveledM || data.getAltitude(i) <= data.getAltitude(i - 1)) {
            i++
            continue
        }
        // A climb runs until the way has dropped clearly below its highest point.
        val start = i - 1
        var peak = start
        var maxGrade = 0.0
        var j = i
        while (j < data.size && data.getAltitude(j) > data.getAltitude(peak) - CLIMB_DROP_END) {
            if (data.getAltitude(j) > data.getAltitude(peak)) peak = j
            val run = data.getDistance(j) - data.getDistance(j - 1)
            if (run >= GRADE_MIN_RUN) {
                maxGrade = maxOf(maxGrade, (data.getAltitude(j) - data.getAltitude(j - 1)) / run * 100)
            }
            j++
        }
        val fromM = maxOf(data.getDistance(start), traveledM)
        val baseAlt = if (data.getDistance(start) >= traveledM) data.getAltitude(start) else altitudeAt(data, traveledM)
        val rise = data.getAltitude(peak) - baseAlt
        if (rise >= CLIMB_MIN_RISE && data.getDistance(peak) > traveledM) {
            return Climb(fromM - traveledM, rise, maxGrade.roundToInt())
        }
        i = maxOf(j, i + 1)
    }
    return null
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

/**
 * Surfaces and way types, Komoot style: a bar and a short summary each, a legend to open, and a way to see the
 * stretches on the map. Tapping a legend row shows that class on the map right away.
 */
@Composable
fun SurfaceBreakdown(
    stats: RouteSurfaceStats,
    onShowOnMap: (SectionKind, Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = stats.surfaceMeters.sum()
    if (total <= 0) return
    val paved = stats.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_GOOD] +
        stats.surfaceMeters[RouteSurfaceStats.SURFACE_PAVED_BAD]
    val unpaved = stats.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_GOOD] +
        stats.surfaceMeters[RouteSurfaceStats.SURFACE_UNPAVED_BAD]

    Column(modifier) {
        BreakdownSection(
            stats,
            SectionKind.Surface,
            summary =
            stringResource(
                R.string.route_paved_summary,
                (paved / total * 100).roundToInt(),
                (unpaved / total * 100).roundToInt(),
            ),
            onShowOnMap = onShowOnMap,
        )
        Spacer(Modifier.height(12.dp))
        BreakdownSection(stats, SectionKind.Way, summary = null, onShowOnMap = onShowOnMap)
    }
}

@Composable
internal fun BreakdownSection(
    stats: RouteSurfaceStats,
    kind: SectionKind,
    summary: String?,
    onShowOnMap: (SectionKind, Int?) -> Unit,
    startOpen: Boolean = summary == null,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val meters = stats.metersOf(kind)
    val total = meters.sum()
    val classes = kind.classes().filter { meters[it.index] >= 1 }
    // Surfaces open on request, like Komoot; way types are short enough to show right away.
    var open by remember { mutableStateOf(startOpen) }
    val chevron by animateFloatAsState(if (open) 180f else 0f, Motion.standard(), label = "chevron")

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(kind.title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onShowOnMap(kind, selected) }) {
                Icon(Icons.Outlined.Map, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.route_show_on_map))
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
        ) {
            classes.forEach {
                Box(
                    Modifier
                        .weight((meters[it.index] / total).toFloat().coerceAtLeast(0.005f))
                        .height(10.dp)
                        .background(it.color),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = !open }
                .padding(vertical = 8.dp),
        ) {
            Text(
                summary ?: stringResource(R.string.route_section_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(chevron))
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(Motion.standard()) + fadeIn(Motion.standard()),
            exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
        ) {
            Legend(
                classes.sortedByDescending {
                    meters[it.index]
                }.map { LegendItem(it.index, it.color, stringResource(it.label), meters[it.index]) },
                selected,
                onSelect ?: { onShowOnMap(kind, it) },
            )
        }
    }
}

/** One line of a legend: a colour, what it stands for and how much of the route it covers. */
data class LegendItem(val key: Int, val color: Color, val label: String, val meters: Double)

/** Rows to pick one kind of stretch; the picked row stands out and the others step back. */
@Composable
internal fun Legend(items: List<LegendItem>, selected: Int?, onClick: (Int) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val total = items.sumOf { it.meters }.coerceAtLeast(1.0)
    Column {
        items.forEach {
            val on = selected == it.key
            val background by animateColorAsState(
                if (on) colors.secondaryContainer else Color.Transparent,
                Motion.standard(),
                label = "legendRow",
            )
            val alpha by animateFloatAsState(
                if (selected == null ||
                    on
                ) {
                    1f
                } else {
                    0.5f
                },
                Motion.standard(),
                label = "legendAlpha",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(background)
                    .selectable(on, role = Role.RadioButton) { onClick(it.key) }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .graphicsLayer { this.alpha = alpha },
            ) {
                Box(Modifier.size(12.dp).background(it.color, RoundedCornerShape(4.dp)))
                Spacer(Modifier.width(12.dp))
                Text(it.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    formatLength(it.meters, context),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    "${(it.meters / total * 100).roundToInt()} %",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(52.dp),
                )
            }
        }
    }
}
