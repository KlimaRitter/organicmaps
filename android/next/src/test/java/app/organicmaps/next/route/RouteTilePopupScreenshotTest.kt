package app.organicmaps.next.route

import android.app.Application
import androidx.compose.runtime.MutableState
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.organicmaps.next.settings.Prefs
import app.organicmaps.next.ui.theme.NextTheme
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.routing.RouteAltitudeData
import app.organicmaps.sdk.routing.RouteSurfaceStats
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each route detail card fits a short and a tall phone without scrolling: no text ends up below the card. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = Application::class,
    instrumentedPackages = [
        "app.organicmaps.sdk.Framework",
        "app.organicmaps.sdk.OrganicMaps",
        "app.organicmaps.sdk.util.StringUtils",
    ],
    shadows = [ShadowFramework::class, ShadowStringUtils::class],
)
abstract class RouteTilePopupScreenshotTest(private val tile: RouteTile) {
    @get:Rule
    val compose = createComposeRule()

    abstract val screen: String

    @Test
    fun fitsWithoutScrolling() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val model = RouteModel(context, mock(OrganicMaps::class.java), Prefs(context))
        model.set("altitude", altitude())
        model.set("surfaces", surfaces())
        model.set("weather", RouteWeather.Ready(weather(), emptyList(), imperial = false))
        compose.setContent { NextTheme(dark = false) { RouteTilePopup(model, tile, onDismiss = {}) } }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/${screen}_${tile.name}.png")

        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        for (node in texts) {
            val rootHeight = node.layoutInfo.coordinates.findRootCoordinates().size.height
            val bottom = node.boundsInRoot.bottom
            val text = node.config[SemanticsProperties.Text]
            assertTrue("$text is cut off: $bottom > $rootHeight", bottom <= rootHeight + 1)
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun tiles() = RouteTile.entries.map { arrayOf<Any>(it) }

        // The route details have private setters: they come from the native core.
        @Suppress("UNCHECKED_CAST")
        private fun RouteModel.set(name: String, value: Any) {
            val field = RouteModel::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }
            (field.get(this) as MutableState<Any?>).value = value
        }

        private const val LENGTH_M = 24_000.0

        private fun altitude(): RouteAltitudeData {
            val n = 200
            val distances = DoubleArray(n) { LENGTH_M * it / (n - 1) }
            val altitudes = IntArray(n) {
                (620 + 140 * sin(it * PI / (n - 1)) + 35 * sin(it * 6 * PI / (n - 1))).roundToInt()
            }
            return RouteAltitudeData(distances, altitudes, 410, 410, 0.0, -1)
        }

        private fun surfaces(): RouteSurfaceStats {
            val ends = doubleArrayOf(2500.0, 6000.0, 9000.0, 13500.0, 16000.0, 19500.0, 22000.0, LENGTH_M)
            val runSurfaces = intArrayOf(0, 2, 3, 0, 1, 2, 4, 0)
            val runWays = intArrayOf(4, 3, 0, 2, 5, 3, 1, 4)
            val surfaceMeters = DoubleArray(5)
            val wayMeters = DoubleArray(9)
            ends.forEachIndexed { i, end ->
                val len = end - (if (i == 0) 0.0 else ends[i - 1])
                surfaceMeters[runSurfaces[i]] += len
                wayMeters[runWays[i]] += len
            }
            return RouteSurfaceStats(surfaceMeters, wayMeters, ends, runSurfaces, runWays)
        }

        private fun weather(): List<WeatherSample> {
            val start = 1_765_800_000_000L
            return List(7) {
                WeatherSample(
                    distanceM = LENGTH_M * it / 6,
                    etaMillis = start + it * 20 * 60_000L,
                    temperature = 9.0 + it,
                    rainChance = listOf(10, 20, 40, 60, 30, 10, 5)[it],
                    precipitationMm = listOf(0.0, 0.0, 0.3, 1.2, 0.4, 0.0, 0.0)[it],
                    wind = 12.0,
                    gusts = 25.0,
                    code = listOf(1, 2, 61, 63, 61, 2, 1)[it],
                )
            }
        }
    }
}

/** A small phone: 360 × 640 dp. */
@Config(qualifiers = "de-w360dp-h640dp-xhdpi")
class ShortScreenTilePopupTest(tile: RouteTile) : RouteTilePopupScreenshotTest(tile) {
    override val screen = "short"
}

/** A tall phone: 411 × 891 dp. */
@Config(qualifiers = "de-w411dp-h891dp-xxhdpi")
class TallScreenTilePopupTest(tile: RouteTile) : RouteTilePopupScreenshotTest(tile) {
    override val screen = "tall"
}
