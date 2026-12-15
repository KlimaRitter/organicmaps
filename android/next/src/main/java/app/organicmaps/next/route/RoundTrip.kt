package app.organicmaps.next.route

import app.organicmaps.sdk.Router
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A loop of about [meters] that leaves home towards [bearing] degrees and comes back.
 * [scale] stretches the stops when the ways on the ground turned out longer or shorter than guessed.
 */
data class RoundTrip(val meters: Double, val bearing: Double, val router: Router, val scale: Double = 1.0)

/** Lengths that suit a way of travel: from, to and a sensible first choice, in kilometres. */
data class LengthRange(val min: Float, val max: Float, val start: Float, val step: Float)

fun lengthRange(router: Router): LengthRange = when (router) {
    Router.Bicycle -> LengthRange(10f, 150f, 40f, 5f)
    Router.Vehicle -> LengthRange(20f, 300f, 80f, 10f)
    else -> LengthRange(2f, 30f, 8f, 1f)
}

// Ways wind: a loop on the ground runs about this much longer than the square its stops span.
private const val DETOUR_FACTOR = 1.3
private const val METERS_PER_DEGREE = 111_320.0

/**
 * Three stops on a circle through the start, which lies opposite [RoundTrip.bearing] on it.
 * With the start they form a square, so the loop goes out, across and back on different ways.
 */
fun roundTripStops(lat: Double, lon: Double, trip: RoundTrip): List<Pair<Double, Double>> {
    val radius = trip.scale * trip.meters / (DETOUR_FACTOR * 4 * sqrt(2.0))
    val bearing = trip.bearing * PI / 180
    val centerLat = lat + radius * cos(bearing) / METERS_PER_DEGREE
    val centerLon = lon + radius * sin(bearing) / (METERS_PER_DEGREE * cos(lat * PI / 180))
    // The start sits at bearing + 180°; the stops follow clockwise a quarter turn apart.
    return (1..3).map { i ->
        val angle = bearing + PI + i * PI / 2
        val stopLat = centerLat + radius * cos(angle) / METERS_PER_DEGREE
        val stopLon = centerLon + radius * sin(angle) / (METERS_PER_DEGREE * cos(centerLat * PI / 180))
        stopLat to stopLon
    }
}
