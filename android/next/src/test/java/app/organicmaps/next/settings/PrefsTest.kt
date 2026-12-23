package app.organicmaps.next.settings

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PrefsTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("next", Context.MODE_PRIVATE).edit { clear() }
    }

    @Test
    fun defaultsToStandard() {
        assertEquals(MapStylePreference.Standard, Prefs(context).mapStyle)
    }

    @Test
    fun migratesLegacyOutdoorsPreference() {
        context.getSharedPreferences("next", Context.MODE_PRIVATE).edit { putBoolean("outdoors", true) }

        assertEquals(MapStylePreference.Outdoors, Prefs(context).mapStyle)
    }

    @Test
    fun persistsWinterAndRemovesLegacyPreference() {
        val store = context.getSharedPreferences("next", Context.MODE_PRIVATE)
        store.edit { putBoolean("outdoors", true) }
        val prefs = Prefs(context)

        prefs.updateMapStyle(MapStylePreference.Winter)

        assertEquals(MapStylePreference.Winter, prefs.mapStyle)
        assertEquals(MapStylePreference.Winter, Prefs(context).mapStyle)
        assertFalse(store.contains("outdoors"))
    }
}
