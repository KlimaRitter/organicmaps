package app.organicmaps.next.route

import android.app.Application
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.NextTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "de-w360dp-h800dp-xhdpi")
class WinterFiltersTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun selectsNordicFilter() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var selected: WinterSport? = null
        compose.setContent {
            NextTheme(dark = false) {
                WinterFilters(selected = selected, onSelect = { selected = it })
            }
        }

        compose.onNodeWithText(context.getString(R.string.trails_winter_all)).assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.trails_winter_nordic)).performClick()

        assertEquals(WinterSport.Nordic, selected)
        captureScreenRoboImage("build/outputs/roborazzi/winter_filters_day.png")
    }
}
