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

/**
 * Explores a breakdown along the route: the bar shows its stretches in order, and sliding over it lights up every
 * stretch of the class under the finger on the map.
 */
@Composable
fun RouteSectionsCard(model: RouteModel) {
    val stats = model.surfaces ?: return
    val kind = model.sections ?: return
    val context = LocalContext.current
    val runs = remember(stats, kind) { stats.runs(kind) }
    val total = runs.lastOrNull()?.endM ?: return
    val meters = stats.metersOf(kind)
    val classes = kind.classes().filter { meters[it.index] >= 1 }.sortedByDescending { meters[it.index] }
    val counted = meters.sum().coerceAtLeast(1.0)

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(top = 12.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                IconButton(onClick = model::closeSections) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f).padding(end = 12.dp)) {
                    SectionKind.entries.forEachIndexed { i, entry ->
                        SegmentedButton(
                            selected = entry == kind,
                            onClick = { model.showSections(entry) },
                            shape = SegmentedButtonDefaults.itemShape(i, SectionKind.entries.size),
                            icon = {},
                            label = { Text(stringResource(entry.title), maxLines = 1) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val selected = classes.firstOrNull { it.index == model.sectionClass }
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
                label = "sectionInfo",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 24.dp),
            ) { shown ->
                if (shown == null) {
                    Text(
                        stringResource(R.string.route_sections_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(shown.color, RoundedCornerShape(4.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(shown.label), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(
                                R.string.route_section_share,
                                formatLength(meters[shown.index], context),
                                (meters[shown.index] / counted * 100).roundToInt(),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            RunsBar(
                runs = runs,
                total = total,
                colors = kind.classes().associate { it.index to it.color },
                selected = model.sectionClass,
                onScrub = model::selectSectionClass,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            ) {
                classes.forEach { cls ->
                    FilterChip(
                        selected = cls.index == model.sectionClass,
                        onClick = {
                            model.selectSectionClass(if (cls.index == model.sectionClass) null else cls.index)
                        },
                        label = { Text(stringResource(cls.label)) },
                        leadingIcon = { Box(Modifier.size(10.dp).background(cls.color, RoundedCornerShape(3.dp))) },
                    )
                }
            }
        }
    }
}

/** The stretches in route order; sliding over it selects the class under the finger. */
@Composable
private fun RunsBar(
    runs: List<SectionRun>,
    total: Double,
    colors: Map<Int, Color>,
    selected: Int?,
    onScrub: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    // Where the thumb rests, as a share of the route; it stays after the finger lifts, like the selection.
    var thumb by remember(runs) { mutableStateOf<Float?>(null) }
    val dim by animateFloatAsState(if (selected == null) 1f else 0.3f, Motion.standard(), label = "dim")

    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(runs) {
                awaitEachGesture {
                    fun update(x: Float) {
                        val fraction = (x / size.width).coerceIn(0f, 1f)
                        val distance = fraction * total
                        thumb = fraction
                        runs.firstOrNull { distance <= it.endM }?.let { onScrub(it.classIndex) }
                        Framework.nativeRouteSetElevationActivePoint(distance, false)
                    }
                    val down = awaitFirstDown()
                    update(down.position.x)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            update(change.position.x)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                    Framework.nativeRouteRemoveElevationActivePoint()
                }
            },
    ) {
        val barHeight = 12.dp.toPx()
        val top = (size.height - barHeight) / 2
        val bar =
            Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        0f,
                        top,
                        size.width,
                        top + barHeight,
                        CornerRadius(barHeight / 2),
                    ),
                )
            }
        clipPath(bar) {
            runs.forEach { run ->
                val x0 = (run.startM / total * size.width).toFloat()
                val x1 = (run.endM / total * size.width).toFloat()
                val color = colors[run.classIndex] ?: scheme.outlineVariant
                drawRect(
                    color.copy(alpha = if (run.classIndex == selected) 1f else dim),
                    Offset(x0, top),
                    Size(x1 - x0, barHeight),
                )
            }
        }
        // The highlight follows the selection; a chip tap without sliding leaves no thumb.
        val x = thumb?.takeIf { selected != null }?.let { it * size.width } ?: return@Canvas
        drawLine(scheme.onSurface, Offset(x, 2.dp.toPx()), Offset(x, size.height - 2.dp.toPx()), 2.dp.toPx())
        drawCircle(scheme.surface, 7.dp.toPx(), Offset(x, size.height / 2))
        drawCircle(scheme.onSurface, 4.dp.toPx(), Offset(x, size.height / 2))
    }
}
