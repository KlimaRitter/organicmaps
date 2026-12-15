package app.organicmaps.next.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplanTest {
    // Points along one meridian near Graz, about 111 m per 0.001 degree.
    private fun north(m: Double) = GeoPoint(47.0 + m / 111_195.0, 15.44)

    private val start = north(0.0)
    private val middle = north(1000.0)
    private val end = north(2000.0)

    @Test
    fun distanceAlongMeridian() {
        assertEquals(1000.0, distanceM(start, middle), 1.0)
    }

    @Test
    fun placeOnTheWayCostsNothing() {
        val (index, extra) = bestInsertion(listOf(start, end), middle)
        assertEquals(1, index)
        assertEquals(0.0, extra, 1.0)
    }

    @Test
    fun stopGoesBetweenTheNearestNeighbours() {
        val (index, _) = bestInsertion(listOf(start, middle, end), north(1500.0))
        assertEquals(2, index)
    }

    @Test
    fun estimateCountsPositionsFromTheStart() {
        val estimate = estimateReplan(listOf(start, middle, end), north(1500.0), secondsPerMeter = 1.0)
        assertEquals(3, estimate.stopPosition)
        assertEquals(4, estimate.pointCount)
        assertEquals(0, estimate.stopSeconds)
    }

    @Test
    fun detourIsTimedAtThePace() {
        // 500 m east of the middle: there and back adds about 2 × 500 m minus nothing, times the detour factor.
        val aside = GeoPoint(middle.lat, middle.lon + 500.0 / (111_195.0 * Math.cos(Math.toRadians(47.0))))
        val estimate = estimateReplan(listOf(start, end), aside, secondsPerMeter = 1.0)
        assertTrue(estimate.stopSeconds in 300..400)
    }

    @Test
    fun closerDestinationSavesTime() {
        val estimate = estimateReplan(listOf(start, end), middle, secondsPerMeter = 1.0)
        assertEquals(-1300, estimate.destinationSeconds)
        assertEquals(-1300, estimate.startSeconds)
    }

    @Test
    fun loopKeepsStartAndDestination() {
        val estimate = estimateReplan(listOf(start, middle, start), end, secondsPerMeter = 1.0, loop = true)
        assertNull(estimate.destinationSeconds)
        assertNull(estimate.startSeconds)
    }

    @Test
    fun navigationKeepsTheStart() {
        val estimate = estimateReplan(listOf(start, end), middle, secondsPerMeter = 1.0, navigating = true)
        assertNull(estimate.startSeconds)
    }
}
