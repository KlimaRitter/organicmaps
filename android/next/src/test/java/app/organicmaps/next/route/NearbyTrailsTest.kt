package app.organicmaps.next.route

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NearbyTrailsTest {
    @Test
    fun parsesEverySlopeGroupAndRoundtripsItsLink() {
        val sports = mapOf(
            1 to WinterSport.Downhill,
            2 to WinterSport.Nordic,
            3 to WinterSport.Skitour,
            4 to WinterSport.Sled,
            5 to WinterSport.WinterHike,
            6 to WinterSport.Sleigh,
        )

        sports.forEach { (code, sport) ->
            val trail = parseTrail(TrailKind.Slopes, slopeJson(code))

            assertEquals(sport, trail.winterSport)
            assertNull(trail.reach)
            assertEquals(sport, trailFromLink(trail.name, trail.link())?.winterSport)
        }
    }

    @Test
    fun unknownSlopeGroupStaysUnknown() {
        val trail = parseTrail(TrailKind.Slopes, slopeJson(99))

        assertNull(trail.winterSport)
        assertNull(trailFromLink(trail.name, trail.link())?.winterSport)
    }

    @Test
    fun hikingGroupsKeepTheirExistingMeaning() {
        val trail = parseTrail(
            TrailKind.Hiking,
            JSONObject()
                .put("type", "relation")
                .put("id", 42L)
                .put("name", "Regional route")
                .put("group", "REG"),
        )

        assertEquals(TrailReach.Regional, trail.reach)
        assertNull(trail.winterSport)
        assertEquals(TrailReach.Regional, trailFromLink(trail.name, trail.link())?.reach)
    }

    private fun slopeJson(group: Int) = JSONObject()
        .put("type", "relation")
        .put("id", 20293656L)
        .put("name", "Winter route")
        .put("ref", "W1")
        .put("group", group)
}
