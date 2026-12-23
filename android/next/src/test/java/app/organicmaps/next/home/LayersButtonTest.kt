package app.organicmaps.next.home

import android.app.Application
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.organicmaps.next.R
import app.organicmaps.next.settings.MapStylePreference
import app.organicmaps.next.ui.theme.NextTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "de-w320dp-h640dp-xhdpi")
class LayersButtonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun threeStylesFitNarrowDayScreen() = verifyStyles(dark = false)

    @Test
    @Config(qualifiers = "de-w320dp-h640dp-night-xhdpi")
    fun threeStylesFitNarrowNightScreen() = verifyStyles(dark = true)

    private fun verifyStyles(dark: Boolean) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        compose.setContent {
            NextTheme(dark = dark) {
                LayersButton(selected = MapStylePreference.Winter, onSelect = {})
            }
        }

        compose.onNodeWithContentDescription(context.getString(R.string.layers)).performClick()
        compose.waitForIdle()

        listOf(R.string.layer_standard, R.string.layer_outdoors, R.string.layer_winter).forEach { label ->
            compose.onNodeWithText(context.getString(label)).assertIsDisplayed()
        }
        val texts = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        for (node in texts) {
            val rootWidth = node.layoutInfo.coordinates.findRootCoordinates().size.width
            val bounds = node.boundsInRoot
            assertTrue(
                "Text is cut off horizontally: $bounds > $rootWidth",
                bounds.left >= -1 && bounds.right <= rootWidth + 1,
            )
        }
        captureScreenRoboImage("build/outputs/roborazzi/winter_styles_${if (dark) "night" else "day"}_320.png")
    }
}
