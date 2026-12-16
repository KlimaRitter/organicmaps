package app.organicmaps.next.route

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.organicmaps.sdk.Framework
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Terrain heights in meters on a regular grid in local meters, row 0 along the top; NaN where there's no terrain. */
class ReliefGrid(
    val x0: Double,
    val y0: Double,
    val stepX: Double,
    val stepY: Double,
    val cols: Int,
    val rows: Int,
    val heights: FloatArray,
) {
    operator fun get(c: Int, r: Int) = heights[r * cols + c]
}

private const val GRID_CELLS = 220

/**
 * The downloaded terrain around the route, or null when there is none. A square well beyond the route, so the shading
 * reaches the edges of a sketch box whose proportions differ from the route's.
 */
fun loadRelief(shape: RouteShape): ReliefGrid? {
    val p = shape.projection
    val half = max(shape.x.max() - shape.x.min(), shape.y.max() - shape.y.min()) * 1.6
    val x0 = (shape.x.min() + shape.x.max()) / 2 - half
    val y0 = (shape.y.min() + shape.y.max()) / 2 - half
    val spanX = 2 * half
    val spanY = 2 * half
    val cols = if (spanX >= spanY) GRID_CELLS else max(2, (GRID_CELLS * spanX / spanY).roundToInt())
    val rows = if (spanY >= spanX) GRID_CELLS else max(2, (GRID_CELLS * spanY / spanX).roundToInt())
    val heights = Framework.nativeGetElevationGrid(
        p.lat(y0 + spanY),
        p.lon(x0),
        p.lat(y0),
        p.lon(x0 + spanX),
        cols,
        rows,
    ) ?: return null
    if (heights.all { it.isNaN() }) return null
    return ReliefGrid(x0, y0, spanX / (cols - 1), spanY / (rows - 1), cols, rows, heights)
}

/** A contour spacing that gives a handful of lines over [range] meters. */
internal fun contourStep(range: Float): Int =
    listOf(5, 10, 20, 25, 50, 100, 200, 250, 500).firstOrNull { range / it <= 14 } ?: 1000

/** Contour segments at every [step] meters as (x1, y1, x2, y2, level) in grid cells, by marching squares. */
internal fun traceContours(grid: ReliefGrid, step: Int): List<FloatArray> {
    val out = mutableListOf<FloatArray>()
    for (r in 0 until grid.rows - 1) {
        for (c in 0 until grid.cols - 1) {
            val a = grid[c, r]
            val b = grid[c + 1, r]
            val d = grid[c + 1, r + 1]
            val e = grid[c, r + 1]
            if (a.isNaN() || b.isNaN() || d.isNaN() || e.isNaN()) continue
            val lo = ceil(min(min(a, b), min(d, e)) / step).toInt()
            val hi = floor(max(max(a, b), max(d, e)) / step).toInt()
            for (k in lo..hi) {
                val level = (k * step).toFloat()
                // Crossings on the top, right, bottom and left edges, in that order.
                val crossings = ArrayList<Float>(8)
                fun edge(h1: Float, h2: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
                    if ((h1 < level) == (h2 < level)) return
                    val t = (level - h1) / (h2 - h1)
                    crossings += x1 + (x2 - x1) * t
                    crossings += y1 + (y2 - y1) * t
                }
                val x = c.toFloat()
                val y = r.toFloat()
                edge(a, b, x, y, x + 1, y)
                edge(b, d, x + 1, y, x + 1, y + 1)
                edge(d, e, x + 1, y + 1, x, y + 1)
                edge(e, a, x, y + 1, x, y)
                var i = 0
                while (i + 3 < crossings.size) {
                    out += floatArrayOf(crossings[i], crossings[i + 1], crossings[i + 2], crossings[i + 3], level)
                    i += 4
                }
            }
        }
    }
    return out
}

/**
 * Hill shading and contour lines under a route sketch, lit from the north-west like a paper map. Every fifth
 * contour is drawn stronger and a few of them carry their height, where they don't run into the route.
 */
class ReliefLayer(
    private val grid: ReliefGrid,
    private val px: Float,
    at: (Double, Double) -> Offset,
    w: Float,
    h: Float,
    route: List<Offset>,
    dark: Boolean,
) {
    private val shade: ImageBitmap
    private val topLeft = at(grid.x0, grid.y0)
    private val bottomRight = at(grid.x0 + grid.stepX * (grid.cols - 1), grid.y0 + grid.stepY * (grid.rows - 1))
    private val minor = Path()
    private val major = Path()
    private val labels = mutableListOf<Pair<String, Offset>>()

    init {
        val shadow = if (dark) Color.Black else Color(0xFF4A3B28)
        val light = if (dark) Color(0xFFE8DCC4) else Color.White
        val pixels = IntArray(grid.cols * grid.rows)
        // Light from the north-west, 45 degrees high; slopes slightly exaggerated so gentle hills still read.
        val lx = -0.5f
        val ly = -0.5f
        val lz = 0.7071f
        val zFactor = 1.6f
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                if (grid[c, r].isNaN()) continue
                fun hAt(cc: Int, rr: Int) =
                    grid[cc.coerceIn(0, grid.cols - 1), rr.coerceIn(0, grid.rows - 1)].takeUnless { it.isNaN() }
                        ?: grid[c, r]
                val dzdx = (hAt(c + 1, r) - hAt(c - 1, r)) / (2 * grid.stepX).toFloat() * zFactor
                val dzdy = (hAt(c, r + 1) - hAt(c, r - 1)) / (2 * grid.stepY).toFloat() * zFactor
                val n = sqrt(dzdx * dzdx + dzdy * dzdy + 1)
                val delta = (-dzdx * lx - dzdy * ly + lz) / n - lz
                pixels[r * grid.cols + c] = if (delta < 0) {
                    shadow.copy(alpha = min(0.5f, -delta * 1.1f)).toArgb()
                } else {
                    light.copy(alpha = min(if (dark) 0.12f else 0.35f, delta * 0.9f)).toArgb()
                }
            }
        }
        shade = Bitmap.createBitmap(pixels, grid.cols, grid.rows, Bitmap.Config.ARGB_8888).asImageBitmap()

        val valid = grid.heights.filterNot { it.isNaN() }
        val step = contourStep((valid.maxOrNull() ?: 0f) - (valid.minOrNull() ?: 0f))
        val cell = { x: Float, y: Float -> at(grid.x0 + x * grid.stepX, grid.y0 + y * grid.stepY) }
        val labelCandidates = mutableMapOf<Int, Pair<Offset, Float>>()
        val margin = 22 * px
        traceContours(grid, step).forEach { s ->
            val level = s[4].roundToInt()
            val isMajor = (level / step) % 5 == 0
            val p1 = cell(s[0], s[1])
            val p2 = cell(s[2], s[3])
            with(if (isMajor) major else minor) {
                moveTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
            }
            if (!isMajor) return@forEach
            val mid = (p1 + p2) / 2f
            if (mid.x < margin || mid.y < margin || mid.x > w - margin || mid.y > h - margin) return@forEach
            val clearance = distanceTo(route, mid)
            if (clearance > (labelCandidates[level]?.second ?: 18 * px)) labelCandidates[level] = mid to clearance
        }
        labelCandidates.entries.sortedByDescending { it.value.second }.forEach { (level, candidate) ->
            if (labels.size < 3 && labels.none { (it.second - candidate.first).getDistance() < 70 * px }) {
                labels += "$level" to candidate.first
            }
        }
    }

    fun DrawScope.drawShade(alpha: Float) {
        if (alpha == 0f) return
        drawImage(
            shade,
            dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
            dstSize = IntSize(
                (bottomRight.x - topLeft.x).roundToInt(),
                (bottomRight.y - topLeft.y).roundToInt(),
            ),
            alpha = alpha,
            filterQuality = FilterQuality.High,
        )
    }

    fun DrawScope.drawContours(colors: InkColors, surface: Color, alpha: Float) {
        if (alpha == 0f) return
        drawPath(
            minor,
            colors.contour.copy(alpha = 0.32f * alpha),
            style = Stroke(0.7f * px, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            major,
            colors.contour.copy(alpha = 0.6f * alpha),
            style = Stroke(1.1f * px, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.5f * px
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val halo = Paint(text).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3 * px
            color = surface.copy(alpha = 0.85f * alpha).toArgb()
        }
        text.color = colors.contour.copy(alpha = 0.9f * alpha).toArgb()
        labels.forEach { (label, at) ->
            val y = at.y + text.textSize * 0.35f
            drawContext.canvas.nativeCanvas.drawText(label, at.x, y, halo)
            drawContext.canvas.nativeCanvas.drawText(label, at.x, y, text)
        }
    }

    private fun distanceTo(line: List<Offset>, p: Offset): Float {
        var best = Float.MAX_VALUE
        for (i in 0 until line.size - 1) {
            val a = line[i]
            val d = line[i + 1] - a
            val len2 = d.x * d.x + d.y * d.y
            val t = if (len2 == 0f) 0f else (((p.x - a.x) * d.x + (p.y - a.y) * d.y) / len2).coerceIn(0f, 1f)
            best = min(best, hypot(p.x - a.x - t * d.x, p.y - a.y - t * d.y))
        }
        return best
    }
}
