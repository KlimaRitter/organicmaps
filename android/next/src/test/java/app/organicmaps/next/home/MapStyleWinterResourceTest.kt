package app.organicmaps.next.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.organicmaps.next.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class MapStyleWinterResourceTest {
    @Test
    @Config(qualifiers = "notnight")
    fun loadsDayPreviewInDayMode() {
        assertPreviewBackground(Color.rgb(237, 243, 246))
    }

    @Test
    @Config(qualifiers = "night")
    fun loadsNightPreviewInNightMode() {
        assertPreviewBackground(Color.rgb(23, 36, 43))
    }

    private fun assertPreviewBackground(expectedColor: Int) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val drawable = requireNotNull(context.getDrawable(R.drawable.map_style_winter))
        val bitmap = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))

        assertEquals("Unexpected winter preview background", expectedColor, bitmap.getPixel(1, 1))
    }
}
