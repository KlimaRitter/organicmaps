package app.organicmaps.next.route

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Framework
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Local meters around a latitude, x east and y south, so a sketch keeps the map's proportions. */
class LocalProjection(lat: Double) {
    private val kx = 111_320.0 * cos(Math.toRadians(lat))

    fun x(lon: Double) = lon * kx

    fun y(lat: Double) = -lat * 110_540.0

    fun lon(x: Double) = x / kx

    fun lat(y: Double) = -y / 110_540.0
}

/** The route's outline in local meters, with the distance from the start at each point. */
class RouteShape(val projection: LocalProjection, val x: DoubleArray, val y: DoubleArray, val dist: DoubleArray) {
    val length get() = dist.last()
}

/** A piece of map context in the same local meters: an area as triangles, or a line. */
class OutlineFeature(val kind: Int, val x: DoubleArray, val y: DoubleArray)

object OutlineKind {
    const val WATER = 0
    const val RIVER = 1
    const val GREEN = 2
    const val ROAD = 3
    const val RAILWAY = 4
    const val BUILT_UP = 5

    fun isArea(kind: Int) = kind == WATER || kind == GREEN || kind == BUILT_UP
}

/** Water, woods, big roads, railways and towns around [shape], to find one's bearings in the sketch. */
fun loadMapOutline(shape: RouteShape): List<OutlineFeature> {
    val p = shape.projection
    // The same square as the relief, well beyond the route: the box is rarely the route's own proportions.
    val half = max(shape.x.max() - shape.x.min(), shape.y.max() - shape.y.min()) * 1.6
    val cx = (shape.x.min() + shape.x.max()) / 2
    val cy = (shape.y.min() + shape.y.max()) / 2
    val result = Framework.nativeGetMapOutline(
        p.lat(cy + half),
        p.lon(cx - half),
        p.lat(cy - half),
        p.lon(cx + half),
    )
    val kinds = result[0] as IntArray
    val counts = result[1] as IntArray
    val coords = result[2] as DoubleArray
    var offset = 0
    return kinds.indices.map { i ->
        val n = counts[i]
        val start = offset
        offset += n * 2
        OutlineFeature(
            kinds[i],
            DoubleArray(n) { p.x(coords[start + it * 2 + 1]) },
            DoubleArray(n) { p.y(coords[start + it * 2]) },
        )
    }
}

/** The built route, simplified to its shape: small bends a sketch can't show are dropped. */
fun loadRouteShape(): RouteShape? {
    val points = Framework.nativeGetRouteJunctionPoints(Double.MAX_VALUE)?.takeIf { it.size > 1 } ?: return null
    val projection = LocalProjection(points.sumOf { it.mLat } / points.size)
    val x = DoubleArray(points.size) { projection.x(points[it].mLon) }
    val y = DoubleArray(points.size) { projection.y(points[it].mLat) }
    val dist = DoubleArray(points.size)
    for (i in 1 until points.size) dist[i] = dist[i - 1] + hypot(x[i] - x[i - 1], y[i] - y[i - 1])
    val extent = max(x.max() - x.min(), y.max() - y.min())
    val keep = BooleanArray(points.size).also { simplify(x, y, 0, points.size - 1, extent * 0.004, it) }
    val kept = keep.indices.filter { keep[it] }
    return RouteShape(
        projection,
        DoubleArray(kept.size) { x[kept[it]] },
        DoubleArray(kept.size) { y[kept[it]] },
        DoubleArray(kept.size) { dist[kept[it]] },
    )
}

// Douglas-Peucker, iterative over a stack so long routes can't overflow it.
private fun simplify(x: DoubleArray, y: DoubleArray, first: Int, last: Int, tolerance: Double, keep: BooleanArray) {
    keep[first] = true
    keep[last] = true
    val stack = ArrayDeque<Pair<Int, Int>>().apply { add(first to last) }
    while (stack.isNotEmpty()) {
        val (a, b) = stack.removeLast()
        val dx = x[b] - x[a]
        val dy = y[b] - y[a]
        val len = hypot(dx, dy)
        var farthest = -1
        var farthestDist = tolerance
        for (i in a + 1 until b) {
            val d = if (len ==
                0.0
            ) {
                hypot(x[i] - x[a], y[i] - y[a])
            } else {
                abs(dy * x[i] - dx * y[i] + x[b] * y[a] - y[b] * x[a]) / len
            }
            if (d > farthestDist) {
                farthest = i
                farthestDist = d
            }
        }
        if (farthest >= 0) {
            keep[farthest] = true
            stack.add(a to farthest)
            stack.add(farthest to b)
        }
    }
}

/** A stretch of the sketched route, in the meters of whatever measured it, with the colour it is drawn in. */
data class SketchRun(val startM: Double, val endM: Double, val key: Int, val color: Color)

/** Something pinned to the route at [atM] meters, such as the weather expected there. */
class SketchMarker(val atM: Double, val content: @Composable () -> Unit)

/**
 * The whole route as a plain line, coloured stretch by stretch, as an overview above a breakdown. [focus] keeps one
 * kind of stretch in colour and fades the rest. Behind it the surroundings are sketched by hand, just enough to find
 * one's bearings, with a scale and north.
 */
@Composable
fun RouteSketch(
    shape: RouteShape,
    outline: List<OutlineFeature>,
    runs: List<SketchRun>,
    runsLengthM: Double,
    description: String,
    modifier: Modifier = Modifier,
    focus: Int? = null,
    markers: List<SketchMarker> = emptyList(),
    height: Dp = 200.dp,
    relief: ReliefGrid? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    // Runs and the outline are measured apart; stretch the runs onto the outline.
    val toShape = shape.length / runsLengthM.takeIf { it > 0 }.let { it ?: shape.length }
    val shapeWidth = shape.x.max() - shape.x.min()
    val shapeHeight = shape.y.max() - shape.y.min()
    var shownFocus by remember { mutableStateOf(focus) }
    if (focus != null) shownFocus = focus
    val fade by animateFloatAsState(if (focus != null) 1f else 0f, Motion.standard(), label = "focus")

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .semantics { contentDescription = description },
    ) {
        val pad = with(density) { 28.dp.toPx() }
        val boxWidthPx = constraints.maxWidth.toFloat()
        val scale = min(
            (boxWidthPx - 2 * pad) / max(shapeWidth, 1.0),
            (constraints.maxHeight - 2 * pad) / max(shapeHeight, 1.0),
        )
        val ox = (boxWidthPx - shapeWidth * scale) / 2 - shape.x.min() * scale
        val oy = (constraints.maxHeight - shapeHeight * scale) / 2 - shape.y.min() * scale
        val dark = colors.surface.luminance() < 0.5f
        val ink = remember(dark) { InkColors(dark) }
        // Orientation only, sketched lightly so the route's colours stay the story.
        val map = remember(outline, scale, ox, oy) {
            HandDrawnMap(
                outline,
                density.density,
                { x, y -> Offset((ox + x * scale).toFloat(), (oy + y * scale).toFloat()) },
                boxWidthPx,
                constraints.maxHeight.toFloat(),
            )
        }
        val reliefLayer = remember(relief, scale, ox, oy, dark) {
            relief?.let {
                ReliefLayer(
                    it,
                    density.density,
                    { x, y -> Offset((ox + x * scale).toFloat(), (oy + y * scale).toFloat()) },
                    boxWidthPx,
                    constraints.maxHeight.toFloat(),
                    List(shape.x.size) { i ->
                        Offset((ox + shape.x[i] * scale).toFloat(), (oy + shape.y[i] * scale).toFloat())
                    },
                    dark,
                )
            }
        }
        val reliefAlpha by animateFloatAsState(if (reliefLayer == null) 0f else 1f, Motion.standard(), label = "relief")
        val outlineAlpha by animateFloatAsState(if (outline.isEmpty()) 0f else 1f, Motion.standard(), label = "outline")
        Canvas(Modifier.fillMaxSize()) {
            val at = { i: Int -> Offset((ox + shape.x[i] * scale).toFloat(), (oy + shape.y[i] * scale).toFloat()) }
            val width = 8.dp.toPx()
            reliefLayer?.run { drawShade(reliefAlpha) }
            with(map) { draw(ink, outlineAlpha) }
            reliefLayer?.run { drawContours(ink, colors.surface, reliefAlpha) }

            val whole = pathBetween(shape, 0.0, shape.length, at)
            translate(top = 2.dp.toPx()) {
                drawPath(
                    whole,
                    Color.Black.copy(alpha = 0.10f),
                    style = Stroke(width + 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            drawPath(
                whole,
                colors.surface,
                style = Stroke(width + 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            runs.forEach { run ->
                val dim = if (run.key == shownFocus) 0f else fade * 0.78f
                drawPath(
                    pathBetween(shape, run.startM * toShape, run.endM * toShape, at),
                    run.color.copy(alpha = run.color.alpha * (1f - dim)),
                    style = Stroke(width, cap = StrokeCap.Butt, join = StrokeJoin.Round),
                )
            }
            val start = at(0)
            drawCircle(colors.surface, 8.dp.toPx(), start)
            drawCircle(colors.primary, 6.dp.toPx(), start, style = Stroke(3.5.dp.toPx()))
            val end = at(shape.x.size - 1)
            drawCircle(colors.surface, 9.dp.toPx(), end)
            drawCircle(colors.tertiary, 6.5.dp.toPx(), end)
        }
        markers.forEach { marker ->
            val p = pointAt(shape, marker.atM * toShape) { i ->
                Offset((ox + shape.x[i] * scale).toFloat(), (oy + shape.y[i] * scale).toFloat())
            }
            val gap = with(density) { 6.dp.roundToPx() }
            Box(
                Modifier.layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints())
                    layout(placeable.width, placeable.height) {
                        // Above its point, but always inside the box.
                        val x = (p.x.toInt() - placeable.width / 2).coerceIn(
                            0,
                            max(
                                0,
                                constraints.maxWidth - placeable.width,
                            ),
                        )
                        val y = (p.y.toInt() - placeable.height - gap).coerceIn(
                            0,
                            max(
                                0,
                                constraints.maxHeight - placeable.height,
                            ),
                        )
                        placeable.place(x, y)
                    }
                },
            ) { marker.content() }
        }
        // A round length about a fifth of the box wide.
        val scaleMeters = niceLength(boxWidthPx / 5 / scale)
        val barDp = with(density) { (scaleMeters * scale).toFloat().toDp() }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Box(
                Modifier.width(
                    barDp.coerceIn(16.dp, 120.dp),
                ).height(4.dp).border(1.5.dp, colors.onSurfaceVariant.copy(alpha = 0.6f)),
            )
            Text(formatLength(scaleMeters, context), fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
        Surface(
            shape = CircleShape,
            color = colors.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(26.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("N", fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** The point [m] meters along the outline. */
private fun pointAt(shape: RouteShape, m: Double, at: (Int) -> Offset): Offset {
    val d = shape.dist
    val i = d.indexOfFirst { it >= m }.let { if (it <= 0) 1 else it }.coerceAtMost(d.size - 1)
    val f = ((m - d[i - 1]) / max(d[i] - d[i - 1], 1e-9)).coerceIn(0.0, 1.0).toFloat()
    val a = at(i - 1)
    val b = at(i)
    return Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
}

/** The outline from [from] to [to] meters, cut at both ends between points. */
private fun pathBetween(shape: RouteShape, from: Double, to: Double, at: (Int) -> Offset): Path {
    val path = Path()
    val d = shape.dist
    val p0 = pointAt(shape, from, at)
    path.moveTo(p0.x, p0.y)
    for (i in d.indices) if (d[i] > from && d[i] < to) at(i).let { path.lineTo(it.x, it.y) }
    val p1 = pointAt(shape, to, at)
    path.lineTo(p1.x, p1.y)
    return path
}

private fun niceLength(meters: Double): Double =
    listOf(20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0, 100_000.0)
        .lastOrNull { it <= meters } ?: 20.0
