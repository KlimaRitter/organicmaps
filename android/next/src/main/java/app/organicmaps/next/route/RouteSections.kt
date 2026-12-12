package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.routing.RouteSurfaceStats
import kotlin.math.roundToInt

enum class SectionKind(@StringRes val title: Int) {
    Surface(R.string.route_surfaces),
    Way(R.string.route_way_types),
}

/** A surface or way type class, with the colour it has in bars and legends. */
data class SectionClass(val index: Int, @StringRes val label: Int, val color: Color)

private val SurfaceClasses =
    listOf(
        SectionClass(RouteSurfaceStats.SURFACE_PAVED_GOOD, R.string.surface_paved_good, Color(0xFF5F6B72)),
        SectionClass(RouteSurfaceStats.SURFACE_PAVED_BAD, R.string.surface_paved_bad, Color(0xFF97A2A8)),
        SectionClass(RouteSurfaceStats.SURFACE_UNPAVED_GOOD, R.string.surface_unpaved_good, Color(0xFFC9A777)),
        SectionClass(RouteSurfaceStats.SURFACE_UNPAVED_BAD, R.string.surface_unpaved_bad, Color(0xFF946642)),
        SectionClass(RouteSurfaceStats.SURFACE_UNKNOWN, R.string.surface_unknown, Color(0xFFD9D3C7)),
    )

private val WayClasses =
    listOf(
        SectionClass(RouteSurfaceStats.WAY_PATH, R.string.way_path, Color(0xFF5E8A49)),
        SectionClass(RouteSurfaceStats.WAY_TRACK, R.string.way_track, Color(0xFFB28B5B)),
        SectionClass(RouteSurfaceStats.WAY_FOOTWAY, R.string.way_footway, Color(0xFFA9CB97)),
        SectionClass(RouteSurfaceStats.WAY_CYCLEWAY, R.string.way_cycleway, Color(0xFF4F90A8)),
        SectionClass(RouteSurfaceStats.WAY_MINOR_ROAD, R.string.way_minor_road, Color(0xFFC7C0B2)),
        SectionClass(RouteSurfaceStats.WAY_MAJOR_ROAD, R.string.way_major_road, Color(0xFF7E8285)),
        SectionClass(RouteSurfaceStats.WAY_STEPS, R.string.way_steps, Color(0xFFD27B52)),
        SectionClass(RouteSurfaceStats.WAY_FERRY, R.string.way_ferry, Color(0xFF5B7FB7)),
        SectionClass(RouteSurfaceStats.WAY_OTHER, R.string.way_other, Color(0xFFE2DCD0)),
    )

fun SectionKind.classes(): List<SectionClass> = if (this == SectionKind.Surface) SurfaceClasses else WayClasses

fun RouteSurfaceStats.metersOf(kind: SectionKind): DoubleArray =
    if (kind == SectionKind.Surface) surfaceMeters else wayMeters

/** A stretch of the route with one class. */
data class SectionRun(val startM: Double, val endM: Double, val classIndex: Int)

/** The route in order, merged into stretches of equal [kind] classes. */
fun RouteSurfaceStats.runs(kind: SectionKind): List<SectionRun> {
    val classes = if (kind == SectionKind.Surface) runSurfaces else runWays
    val runs = mutableListOf<SectionRun>()
    var startM = 0.0
    for (i in runEndMeters.indices) {
        val last = runs.lastOrNull()
        if (last != null && last.classIndex == classes[i]) {
            runs[runs.size - 1] = last.copy(endM = runEndMeters[i])
        } else {
            runs += SectionRun(startM, runEndMeters[i], classes[i])
        }
        startM = runEndMeters[i]
    }
    return runs
}
