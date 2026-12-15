package app.organicmaps.next.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A nearby route's course, projected into the local meters of the map. */
private class ProjectedTrail(val trail: Trail, val x: List<DoubleArray>, val y: List<DoubleArray>)

/**
 * The nearby routes drawn over a sketch of the area, so one can see which way each one runs. A tap picks the route
 * under the finger and shows it below the map, ready to save; [saving] marks the route being saved.
 */
@Composable
fun NearbyTrailsMap(
    trails: List<Trail>,
    area: TrailArea,
    lat: Double,
    lon: Double,
    saving: Trail?,
    onSave: (Trail) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val kind = trails.first().kind
    val projection = remember(area) { LocalProjection(area.centerLat) }
    val outline by produceState(emptyList<OutlineFeature>(), area) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                loadMapOutline(projection, area.minLat, area.minLon, area.maxLat, area.maxLon)
            }.getOrDefault(emptyList())
        }
    }
    // null while loading, empty when the courses couldn't be loaded.
    val projected by produceState<List<ProjectedTrail>?>(null, trails, area) {
        val lines = loadTrailLines(kind, area, trails)
        value = trails.mapNotNull { trail ->
            val course = lines?.get(trail.id) ?: return@mapNotNull null
            ProjectedTrail(
                trail,
                course.lines.map { l -> DoubleArray(l.size / 2) { projection.x(l[it * 2 + 1]) } },
                course.lines.map { l -> DoubleArray(l.size / 2) { projection.y(l[it * 2]) } },
            )
        }
    }
    var selected by remember(trails) { mutableStateOf<Trail?>(null) }
    val fade by animateFloatAsState(if (selected != null) 1f else 0f, Motion.standard(), label = "select")

    val minX = projection.x(area.minLon)
    val maxX = projection.x(area.maxLon)
    val minY = projection.y(area.maxLat)
    val maxY = projection.y(area.minLat)

    Column(Modifier.padding(horizontal = 16.dp)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .semantics { contentDescription = context.getString(R.string.trails_map) },
        ) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            // Fill the box: the area is a square, the box a little wider, so the top and bottom are cut a bit.
            val scale = max(w / (maxX - minX), h / (maxY - minY))
            val ox = w / 2 - (minX + maxX) / 2 * scale
            val oy = h / 2 - (minY + maxY) / 2 * scale
            val at = { x: Double, y: Double -> Offset((ox + x * scale).toFloat(), (oy + y * scale).toFloat()) }
            val dark = colors.surface.luminance() < 0.5f
            val ink = remember(dark) { InkColors(dark) }
            val map = remember(outline, scale, ox, oy) { HandDrawnMap(outline, density.density, at, w, h) }
            val outlineAlpha by animateFloatAsState(
                if (outline.isEmpty()) 0f else 1f,
                Motion.standard(),
                label = "outline",
            )
            val paths = remember(projected, scale, ox, oy) {
                projected.orEmpty().associate { p ->
                    p.trail to Path().apply {
                        p.x.indices.forEach { line ->
                            val xs = p.x[line]
                            val ys = p.y[line]
                            for (i in xs.indices) {
                                val o = at(xs[i], ys[i])
                                if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                            }
                        }
                    }
                }
            }
            val ordered = remember(paths) {
                // Local routes underneath, long-distance ones on top, as on a printed map.
                paths.keys.sortedByDescending { it.reach?.ordinal ?: TrailReach.entries.size }
            }

            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(projected, scale, ox, oy) {
                        detectTapGestures { tap ->
                            val hit = nearest(projected.orEmpty(), tap, 24.dp.toPx(), at)
                            selected = if (hit == selected) null else hit
                        }
                    },
            ) {
                with(map) { draw(ink, outlineAlpha) }
                val width = 4.dp.toPx()
                val casing = Stroke(width + 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                ordered.forEach { trail ->
                    val dim = if (trail == selected) 0f else fade * 0.7f
                    val path = paths.getValue(trail)
                    drawPath(path, colors.surface.copy(alpha = 1f - dim), style = casing)
                    drawPath(
                        path,
                        reachColor(trail.reach, colors).copy(alpha = 1f - dim),
                        style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                selected?.let { trail ->
                    val path = paths[trail] ?: return@let
                    drawPath(
                        path,
                        colors.surface,
                        style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path,
                        reachColor(trail.reach, colors),
                        style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                val me = at(projection.x(lon), projection.y(lat))
                drawCircle(Color.Black.copy(alpha = 0.12f), 12.dp.toPx(), me + Offset(0f, 1.5.dp.toPx()))
                drawCircle(colors.surface, 9.dp.toPx(), me)
                drawCircle(colors.primary, 6.dp.toPx(), me)
            }

            if (projected == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            } else if (projected.isNullOrEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surface,
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                ) {
                    Text(
                        stringResource(R.string.trails_map_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            val scaleMeters = niceLength(w / 5 / scale)
            val barDp = with(density) { (scaleMeters * scale).toFloat().toDp() }
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Box(
                    Modifier.width(barDp.coerceIn(16.dp, 120.dp))
                        .height(4.dp)
                        .border(1.5.dp, colors.onSurfaceVariant.copy(alpha = 0.6f)),
                )
                Text(formatLength(scaleMeters, context), fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }

        AnimatedContent(
            targetState = selected,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "selected",
            modifier = Modifier.heightIn(min = 72.dp),
        ) { trail ->
            if (trail != null) {
                TrailRow(trail, saving = saving == trail, onClick = { onSave(trail) }, divider = false)
            } else {
                Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.trails_map_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The route closest to [tap], if one runs within [radius] pixels of it. */
private fun nearest(
    trails: List<ProjectedTrail>,
    tap: Offset,
    radius: Float,
    at: (Double, Double) -> Offset,
): Trail? {
    var best: Trail? = null
    var bestDist = radius
    trails.forEach { p ->
        p.x.indices.forEach { line ->
            val xs = p.x[line]
            val ys = p.y[line]
            for (i in 1 until xs.size) {
                val d = distanceToSegment(tap, at(xs[i - 1], ys[i - 1]), at(xs[i], ys[i]))
                if (d < bestDist) {
                    bestDist = d
                    best = p.trail
                }
            }
        }
    }
    return best
}

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    val t = if (len2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** The colour a route is drawn in, by how far it reaches, matching the badges in the list. */
internal fun reachColor(reach: TrailReach?, colors: androidx.compose.material3.ColorScheme): Color = when (reach) {
    TrailReach.International, TrailReach.National -> colors.primary
    TrailReach.Regional -> colors.tertiary
    TrailReach.Local, null -> colors.secondary
}

