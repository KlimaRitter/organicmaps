package app.organicmaps.next.map

import app.organicmaps.next.settings.MapStylePreference
import app.organicmaps.sdk.MapStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class MapHostTest {
    @Test
    fun selectsWinterDayAndNightStyles() {
        assertEquals(MapStyle.WinterClear, mapStyleFor(false, MapStylePreference.Winter, false))
        assertEquals(MapStyle.WinterDark, mapStyleFor(true, MapStylePreference.Winter, false))
    }

    @Test
    fun vehicleStyleStillTakesPrecedence() {
        assertEquals(MapStyle.VehicleClear, mapStyleFor(false, MapStylePreference.Winter, true))
        assertEquals(MapStyle.VehicleDark, mapStyleFor(true, MapStylePreference.Winter, true))
    }

    @Test
    fun existingStylesAreUnchanged() {
        assertEquals(MapStyle.Clear, mapStyleFor(false, MapStylePreference.Standard, false))
        assertEquals(MapStyle.Dark, mapStyleFor(true, MapStylePreference.Standard, false))
        assertEquals(MapStyle.OutdoorsClear, mapStyleFor(false, MapStylePreference.Outdoors, false))
        assertEquals(MapStyle.OutdoorsDark, mapStyleFor(true, MapStylePreference.Outdoors, false))
    }
}
