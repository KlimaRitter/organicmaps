package app.organicmaps.next.route

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A route point or a tapped place, in degrees. */
data class GeoPoint(val lat: Double, val lon: Double)

/**
 * What tapping [GeoPoint] on the map would do to the current route. Times are rough: straight lines with a
 * detour factor at the route's own pace, so the sheet can answer before any route is built.
 *
 * @param stopPosition 1-based place in the point list the new stop would take, counting the start as 1.
 * @param pointCount number of points once the stop is added.
 * @param destinationSeconds null when the destination cannot be replaced, as on a loop.
 * @param startSeconds null when the start cannot be moved, as while navigating or on a loop.
 */
data class ReplanEstimate(
    val stopPosition: Int,
    val pointCount: Int,
    val stopSeconds: Int,
    val destinationSeconds: Int?,
    val startSeconds: Int?,
)

/** Roads are rarely straight; this turns a straight-line detour into a rough way length. */
private const val DETOUR_FACTOR = 1.3

private const val EARTH_RADIUS_M = 6_371_000.0

/** Equirectangular distance; exact enough for the few kilometres a detour spans. */
fun distanceM(a: GeoPoint, b: GeoPoint): Double {
    val meanLat = Math.toRadians((a.lat + b.lat) / 2)
    val dx = Math.toRadians(b.lon - a.lon) * cos(meanLat)
    val dy = Math.toRadians(b.lat - a.lat)
    return hypot(dx, dy) * EARTH_RADIUS_M
}

/**
 * Where [place] fits best between the [points] still ahead (start first, destination last), and how many metres
 * of straight line it adds there. The returned index is the list index the place would take.
 */
fun bestInsertion(points: List<GeoPoint>, place: GeoPoint): Pair<Int, Double> {
    require(points.size >= 2) { "A route has a start and a destination" }
    var best = 1
    var bestExtra = Double.MAX_VALUE
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val extra = distanceM(a, place) + distanceM(place, b) - distanceM(a, b)
        if (extra < bestExtra) {
            best = i
            bestExtra = extra
        }
    }
    return best to bestExtra
}

/** Estimates the three ways to put [place] into the route through [points] at [secondsPerMeter]. */
fun estimateReplan(
    points: List<GeoPoint>,
    place: GeoPoint,
    secondsPerMeter: Double,
    loop: Boolean = false,
    navigating: Boolean = false,
): ReplanEstimate {
    fun seconds(meters: Double) = (meters * DETOUR_FACTOR * secondsPerMeter).roundToInt()
    val (index, extra) = bestInsertion(points, place)
    val beforeEnd = points[points.lastIndex - 1]
    val destination = distanceM(beforeEnd, place) - distanceM(beforeEnd, points.last())
    val afterStart = points[1]
    val start = distanceM(place, afterStart) - distanceM(points.first(), afterStart)
    return ReplanEstimate(
        stopPosition = index + 1,
        pointCount = points.size + 1,
        stopSeconds = seconds(extra),
        destinationSeconds = if (loop) null else seconds(destination),
        startSeconds = if (loop || navigating) null else seconds(start),
    )
}
