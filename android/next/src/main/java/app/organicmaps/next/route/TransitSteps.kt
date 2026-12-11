package app.organicmaps.next.route

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DirectionsBoat
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsRailway
import androidx.compose.material.icons.outlined.DirectionsSubway
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Tram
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.sdk.routing.TransitRouteInfo
import app.organicmaps.sdk.routing.TransitStepInfo
import app.organicmaps.sdk.routing.TransitStepType

/** The legs people care about: walks and rides, without the via-point markers. */
fun TransitRouteInfo.legs(): List<TransitStepInfo> = transitSteps.filter {
    it.type != TransitStepType.INTERMEDIATE_POINT && it.type != TransitStepType.RULER
}

private val TransitStepInfo.isWalk get() = type == TransitStepType.PEDESTRIAN

private fun TransitStepType.icon(): ImageVector = when (this) {
    TransitStepType.SUBWAY -> Icons.Outlined.DirectionsSubway
    TransitStepType.TRAIN, TransitStepType.LIGHT_RAIL, TransitStepType.MONORAIL, TransitStepType.FUNICULAR ->
        Icons.Outlined.DirectionsRailway
    TransitStepType.TRAM, TransitStepType.CABLE_TRAM -> Icons.Outlined.Tram
    TransitStepType.FERRY, TransitStepType.WATER_SERVICE -> Icons.Outlined.DirectionsBoat
    TransitStepType.AIR_SERVICE -> Icons.Outlined.Flight
    TransitStepType.PEDESTRIAN, TransitStepType.INTERMEDIATE_POINT, TransitStepType.RULER ->
        Icons.AutoMirrored.Outlined.DirectionsWalk
    else -> Icons.Outlined.DirectionsBus
}

@Composable
private fun TransitStepInfo.lineColor(): Color =
    if (color != 0) Color(color).copy(alpha = 1f) else MaterialTheme.colorScheme.primary

private fun Color.onColor(): Color = if (luminance() > 0.5f) Color(0xFF1C1B1F) else Color.White

private val TransitStepInfo.label: String get() = lineNumber?.ifBlank { null } ?: number.orEmpty()

private val TransitStepInfo.distanceText: String? get() =
    distance?.ifBlank { null }?.let { listOfNotNull(it, distanceUnits?.ifBlank { null }).joinToString(" ") }

/** A rounded line badge in the line's own color: icon plus number. */
@Composable
fun LineBadge(step: TransitStepInfo, modifier: Modifier = Modifier) {
    val bg = step.lineColor()
    val fg = bg.onColor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .background(bg, RoundedCornerShape(8.dp))
            .padding(start = 6.dp, end = if (step.label.isEmpty()) 6.dp else 8.dp, top = 3.dp, bottom = 3.dp),
    ) {
        Icon(step.type.icon(), null, Modifier.size(16.dp), tint = fg)
        if (step.label.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(
                step.label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The whole trip in one glance: walk › 31 › walk, with walking minutes. Fits the smallest sheet detent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransitStrip(info: TransitRouteInfo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val legs = info.legs()
    FlowRow(
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        legs.forEachIndexed { i, leg ->
            if (i > 0) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    null,
                    Modifier.size(18.dp),
                    tint = colors.outline,
                )
            }
            if (leg.isWalk) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.DirectionsWalk,
                        null,
                        Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                    Text(
                        ((leg.timeInSec + 59) / 60).coerceAtLeast(1).toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                LineBadge(leg, Modifier.padding(vertical = 3.dp))
            }
        }
    }
    if (info.totalPedestrianTimeInSec > 0) {
        Text(
            stringResource(
                R.string.transit_walk_total,
                formatDuration(context, info.totalPedestrianTimeInSec),
                listOfNotNull(info.totalPedestrianDistance, info.totalPedestrianDistanceUnits).joinToString(" "),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * The trip as a timeline: a clock time at each change, a dotted rail for walks and a solid rail in the line's
 * color for rides, with the stops in between a tap away.
 */
@Composable
fun TransitTimeline(info: TransitRouteInfo, startName: String, endName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val legs = info.legs()
    if (legs.isEmpty()) return
    Column(modifier) {
        var startSec = 0
        legs.forEachIndexed { i, leg ->
            val previous = legs.getOrNull(i - 1)
            val stopName = when {
                !leg.isWalk -> leg.startStopName
                previous != null && !previous.isWalk -> previous.endStopName
                else -> null
            }
            TimelineLeg(
                leg = leg,
                at = formatArrival(context, startSec),
                place = stopName ?: if (i == 0) startName else null,
                next = legs.getOrNull(i + 1),
            )
            startSec += leg.timeInSec
        }
        TimelineNode(
            at = formatArrival(context, startSec),
            place = legs.last().takeUnless { it.isWalk }?.endStopName ?: endName,
            color = MaterialTheme.colorScheme.tertiary,
            filled = true,
        )
    }
}

@Composable
private fun TimelineNode(at: String, place: String?, color: Color, filled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val surface = colors.surfaceContainerLow
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 28.dp)) {
        Text(
            at,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface,
            modifier = Modifier.width(RailTimeWidth),
        )
        Canvas(Modifier.width(RailWidth).height(12.dp)) {
            val r = 6.dp.toPx()
            if (filled) {
                drawCircle(color, r)
            } else {
                drawCircle(surface, r)
                drawCircle(color, r - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            place.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val RailTimeWidth = 52.dp
private val RailWidth = 20.dp

@Composable
private fun TimelineLeg(leg: TransitStepInfo, at: String, place: String?, next: TransitStepInfo?) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val lineColor = if (leg.isWalk) colors.outline else leg.lineColor()
    var expanded by remember(leg) { mutableStateOf(false) }

    // The walk after a ride begins at the stop it ended at, which the ride already names.
    if (place != null) TimelineNode(at, place, lineColor, filled = !leg.isWalk)
    Row(Modifier.height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(RailTimeWidth))
        Canvas(Modifier.width(RailWidth).fillMaxHeight()) {
            val x = size.width / 2
            if (leg.isWalk) {
                drawLine(
                    lineColor,
                    Offset(x, 0f),
                    Offset(x, size.height),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx())),
                )
            } else {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 5.dp.toPx())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp).animateContentSize()) {
            if (leg.isWalk) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Outlined.DirectionsWalk,
                        null,
                        Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOfNotNull(
                            stringResource(R.string.transit_walk),
                            formatDuration(context, leg.timeInSec),
                            leg.distanceText,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(leg)
                    Spacer(Modifier.width(8.dp))
                    leg.endStopName?.let {
                        Text(
                            stringResource(R.string.transit_towards, it),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val stops = leg.intermediateStopNames.orEmpty()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .let { if (stops.isNotEmpty()) it.clickable { expanded = !expanded } else it },
                ) {
                    Text(
                        listOf(
                            formatDuration(context, leg.timeInSec),
                            pluralStringResource(R.plurals.transit_stops, leg.stopCount, leg.stopCount),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (stops.isNotEmpty()) {
                        Icon(
                            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            stringResource(if (expanded) R.string.transit_hide_stops else R.string.transit_show_stops),
                            Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
                if (expanded) {
                    stops.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                // A ride straight into another ride is a change at the same stop.
                if (next != null && !next.isWalk) Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Where the traveller is in the trip, from the time already spent: the current leg and the one after it. */
fun currentLeg(info: TransitRouteInfo, elapsedSec: Int): Pair<TransitStepInfo, TransitStepInfo?>? {
    val legs = info.legs()
    if (legs.isEmpty()) return null
    var end = 0
    legs.forEachIndexed { i, leg ->
        end += leg.timeInSec
        if (elapsedSec < end) return leg to legs.getOrNull(i + 1)
    }
    return legs.last() to null
}

/** The leg under way, said plainly: "Bus 31 to Don Bosco · 5 stops", then a hint of what follows. */
@Composable
fun TransitNowRow(leg: TransitStepInfo, next: TransitStepInfo?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leg.isWalk) {
                Icon(Icons.AutoMirrored.Outlined.DirectionsWalk, null, Modifier.size(22.dp), tint = colors.primary)
                Spacer(Modifier.width(8.dp))
                val target = next?.startStopName
                Text(
                    if (target != null) {
                        stringResource(R.string.transit_walk_to, target)
                    } else {
                        stringResource(R.string.transit_walk_to_end)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                LineBadge(leg)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        leg.endStopName?.let { stringResource(R.string.transit_ride_to, it) }.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        pluralStringResource(R.plurals.transit_stops, leg.stopCount, leg.stopCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        if (next != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    stringResource(R.string.nav_then),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                if (next.isWalk) {
                    Icon(
                        Icons.AutoMirrored.Outlined.DirectionsWalk,
                        null,
                        Modifier.size(16.dp),
                        tint = colors.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.transit_walk),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    LineBadge(next)
                    next.startStopName?.let {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.transit_from, it),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
