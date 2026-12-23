package app.organicmaps.next.route

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/** Ink and washes for the hand-drawn map behind a route sketch, for a light or a dark page. */
class InkColors(dark: Boolean) {
    val ink = if (dark) Color(0xFFCFC4B0) else Color(0xFF5A4E3C)
    val greenInk = if (dark) Color(0xFFA9C79A) else Color(0xFF46603C)
    val blueInk = if (dark) Color(0xFF9CC0DA) else Color(0xFF3C5F7D)
    val water = Color(0xFF7FA9C4)
    val green = Color(0xFF86A872)
    val town = Color(0xFFBEA078)
    val contour = if (dark) Color(0xFFC9A884) else Color(0xFF8E6A45)
}

/**
 * The map around a route as if sketched with a pen: wobbly contours, little trees in woods, waves on water, loose
 * hatching for towns, double lines for roads and ticks along railways. Built once for a box size, then only drawn.
 */
class HandDrawnMap(
    features: List<OutlineFeature>,
    private val px: Float,
    at: (Double, Double) -> Offset,
    w: Float,
    h: Float,
) {
    private val washes = mutableMapOf<Int, Path>()
    private val contours = mutableMapOf<Int, Path>()
    private val trees = Path()
    private val treeFill = Path()
    private val waves = Path()
    private val hatch = Path()
    private val roads = Path()
    private val riverWash = Path()
    private val riverBanks = Path()
    private val rails = Path()

    init {
        val areas = features.filter { OutlineKind.isArea(it.kind) }
        areas.groupBy { it.kind }.forEach { (kind, group) ->
            val wash = Path()
            val contour = Path()
            val triangles = mutableListOf<FloatArray>()
            group.forEach { f ->
                val pts = Array(f.x.size) { at(f.x[it], f.y[it]) }
                var i = 0
                while (i + 2 < pts.size) {
                    wash.moveTo(pts[i].x, pts[i].y)
                    wash.lineTo(pts[i + 1].x, pts[i + 1].y)
                    wash.lineTo(pts[i + 2].x, pts[i + 2].y)
                    wash.close()
                    triangles +=
                        floatArrayOf(pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y, pts[i + 2].x, pts[i + 2].y)
                    i += 3
                }
                // Edges used by one triangle only are the shape's border.
                val edges = HashMap<Pair<Long, Long>, Int>()
                val key = { j: Int -> (f.x[j] * 10).roundToLong() * 1_000_003L + (f.y[j] * 10).roundToLong() }
                fun edge(a: Int, b: Int) = key(a).let { ka -> key(b).let { kb -> if (ka < kb) ka to kb else kb to ka } }
                i = 0
                while (i + 2 < f.x.size) {
                    for ((a, b) in listOf(i to i + 1, i + 1 to i + 2, i + 2 to i)) edges.merge(edge(a, b), 1, Int::plus)
                    i += 3
                }
                i = 0
                while (i + 2 < f.x.size) {
                    for ((a, b) in listOf(i to i + 1, i + 1 to i + 2, i + 2 to i)) {
                        if (edges[edge(a, b)] == 1) wobbly(contour, listOf(pts[a], pts[b]))
                    }
                    i += 3
                }
            }
            washes[kind] = wash
            contours[kind] = contour
            when (kind) {
                OutlineKind.GREEN -> scatter(triangles, w, h, 24 * px) { tree(it) }
                OutlineKind.WATER -> scatter(triangles, w, h, 34 * px) { wave(it) }
                OutlineKind.BUILT_UP -> scatter(triangles, w, h, 11 * px) { hatchStroke(it) }
            }
        }
        features.filterNot { OutlineKind.isArea(it.kind) }.forEach { f ->
            val line = densify(List(f.x.size) { at(f.x[it], f.y[it]) })
            when (f.kind) {
                OutlineKind.RIVER -> {
                    polyline(riverWash, line)
                    wobbly(riverBanks, parallel(line, 4 * px), dense = false)
                    wobbly(riverBanks, parallel(line, -4 * px), dense = false)
                }
                OutlineKind.ROAD -> {
                    wobbly(roads, parallel(line, 1.6f * px), dense = false)
                    wobbly(roads, parallel(line, -1.6f * px), dense = false)
                }
                OutlineKind.RAILWAY -> {
                    wobbly(rails, line, dense = false)
                    ticks(line)
                }
            }
        }
    }

    fun DrawScope.draw(colors: InkColors, alpha: Float) {
        if (alpha == 0f) return
        val thin = Stroke(1.1f * px, cap = StrokeCap.Round, join = StrokeJoin.Round)
        washes[OutlineKind.BUILT_UP]?.let { drawPath(it, colors.town.copy(alpha = 0.10f * alpha)) }
        washes[OutlineKind.GREEN]?.let { drawPath(it, colors.green.copy(alpha = 0.14f * alpha)) }
        washes[OutlineKind.WATER]?.let { drawPath(it, colors.water.copy(alpha = 0.22f * alpha)) }
        drawPath(
            riverWash,
            colors.water.copy(alpha = 0.22f * alpha),
            style = Stroke(9 * px, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(hatch, colors.ink.copy(alpha = 0.18f * alpha), style = Stroke(0.9f * px, cap = StrokeCap.Round))
        contours[OutlineKind.BUILT_UP]?.let { drawPath(it, colors.ink.copy(alpha = 0.22f * alpha), style = thin) }
        contours[OutlineKind.GREEN]?.let { drawPath(it, colors.greenInk.copy(alpha = 0.45f * alpha), style = thin) }
        contours[OutlineKind.WATER]?.let { drawPath(it, colors.blueInk.copy(alpha = 0.55f * alpha), style = thin) }
        drawPath(riverBanks, colors.blueInk.copy(alpha = 0.5f * alpha), style = thin)
        drawPath(waves, colors.blueInk.copy(alpha = 0.45f * alpha), style = Stroke(0.9f * px, cap = StrokeCap.Round))
        drawPath(treeFill, colors.green.copy(alpha = 0.25f * alpha))
        drawPath(trees, colors.greenInk.copy(alpha = 0.6f * alpha), style = Stroke(0.9f * px, cap = StrokeCap.Round))
        drawPath(roads, colors.ink.copy(alpha = 0.42f * alpha), style = thin)
        drawPath(rails, colors.ink.copy(alpha = 0.5f * alpha), style = Stroke(1f * px, cap = StrokeCap.Round))
    }

    // A pen never runs straight: every point is nudged by a smooth field, the same wherever it is drawn.
    private fun nudge(p: Offset): Offset {
        val a = 1.1f * px
        val dx = sin(p.y * 0.045f / px + p.x * 0.018f / px) + 0.35f * sin(p.x * 0.17f / px)
        val dy = cos(p.x * 0.041f / px - p.y * 0.016f / px) + 0.35f * cos(p.y * 0.15f / px)
        return Offset(p.x + dx * a, p.y + dy * a)
    }

    private fun densify(line: List<Offset>): List<Offset> {
        if (line.size < 2) return line
        val step = 6 * px
        val out = mutableListOf(line.first())
        for (i in 1 until line.size) {
            val a = line[i - 1]
            val b = line[i]
            val n = max(1, (hypot(b.x - a.x, b.y - a.y) / step).toInt())
            for (s in 1..n) out += Offset(a.x + (b.x - a.x) * s / n, a.y + (b.y - a.y) * s / n)
        }
        return out
    }

    private fun wobbly(path: Path, line: List<Offset>, dense: Boolean = true) {
        val points = if (dense) densify(line) else line
        if (points.size < 2) return
        points.forEachIndexed { i, p ->
            val q = nudge(p)
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
    }

    private fun polyline(path: Path, line: List<Offset>) {
        line.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
    }

    private fun normal(line: List<Offset>, i: Int): Offset {
        val a = line[max(0, i - 1)]
        val b = line[min(line.size - 1, i + 1)]
        val len = max(hypot(b.x - a.x, b.y - a.y), 1e-3f)
        return Offset(-(b.y - a.y) / len, (b.x - a.x) / len)
    }

    private fun parallel(line: List<Offset>, d: Float) = line.indices.map { i -> line[i] + normal(line, i) * d }

    private fun ticks(line: List<Offset>) {
        var i = 0
        while (i < line.size) {
            val p = nudge(line[i])
            val n = normal(line, i) * (2.6f * px)
            rails.moveTo(p.x - n.x, p.y - n.y)
            rails.lineTo(p.x + n.x, p.y + n.y)
            i += 2
        }
    }

    /** Places marks on a loose grid, shaken a little, wherever it falls inside the area. */
    private fun scatter(triangles: List<FloatArray>, w: Float, h: Float, step: Float, mark: (Offset) -> Unit) {
        val boxes = triangles.map { t ->
            floatArrayOf(
                minOf(t[0], t[2], t[4]),
                minOf(t[1], t[3], t[5]),
                maxOf(t[0], t[2], t[4]),
                maxOf(t[1], t[3], t[5]),
            )
        }
        var row = 0
        var y = step / 2
        while (y < h) {
            var x = step / 2 + if (row % 2 == 1) step / 2 else 0f
            while (x < w) {
                val p = Offset(
                    x + sin(x * 12.9898f + y * 78.233f) * step * 0.25f,
                    y + cos(x * 39.346f + y * 11.135f) * step * 0.25f,
                )
                if (triangles.indices.any { boxes[it].contains(p) && inside(triangles[it], p) }) mark(p)
                x += step
            }
            y += step * 0.87f
            row++
        }
    }

    private fun FloatArray.contains(p: Offset) = p.x >= this[0] && p.x <= this[2] && p.y >= this[1] && p.y <= this[3]

    private fun inside(t: FloatArray, p: Offset): Boolean {
        fun side(ax: Float, ay: Float, bx: Float, by: Float) = (bx - ax) * (p.y - ay) - (by - ay) * (p.x - ax)
        val d1 = side(t[0], t[1], t[2], t[3])
        val d2 = side(t[2], t[3], t[4], t[5])
        val d3 = side(t[4], t[5], t[0], t[1])
        return !((d1 < 0 || d2 < 0 || d3 < 0) && (d1 > 0 || d2 > 0 || d3 > 0))
    }

    private fun tree(p: Offset) {
        val r = 3.4f * px
        val c = Offset(p.x, p.y - r)
        treeFill.addOval(androidx.compose.ui.geometry.Rect(c, r))
        trees.addOval(androidx.compose.ui.geometry.Rect(c, r))
        trees.moveTo(p.x, p.y)
        trees.lineTo(p.x, p.y + 3 * px)
    }

    private fun wave(p: Offset) {
        val s = 4 * px
        for (row in 0..1) {
            val y = p.y + row * 5 * px
            val x = p.x - s + row * 3 * px
            waves.moveTo(x, y)
            waves.quadraticTo(x + s / 2, y - 2.5f * px, x + s, y)
            waves.quadraticTo(x + s * 1.5f, y + 2.5f * px, x + 2 * s, y)
        }
    }

    private fun hatchStroke(p: Offset) {
        val l = 4 * px
        hatch.moveTo(p.x - l, p.y + l * 0.6f)
        hatch.lineTo(p.x + l, p.y - l * 0.6f)
    }
}
