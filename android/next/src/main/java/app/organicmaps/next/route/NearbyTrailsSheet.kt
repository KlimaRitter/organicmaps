package app.organicmaps.next.route

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.home.importFiles
import app.organicmaps.next.ui.components.EmptyState
import app.organicmaps.next.ui.components.ListRow
import app.organicmaps.next.ui.components.SubtitleText
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal val Kinds =
    listOf(
        Triple(TrailKind.Hiking, Icons.Outlined.Hiking, R.string.trails_hiking),
        Triple(TrailKind.Cycling, Icons.AutoMirrored.Outlined.DirectionsBike, R.string.trails_cycling),
        Triple(TrailKind.Mtb, Icons.Outlined.Terrain, R.string.trails_mtb),
    )

private val WinterKind = Triple(TrailKind.Slopes, Icons.Outlined.AcUnit, R.string.trails_winter_title)

private fun kindInfo(kind: TrailKind) = if (kind == TrailKind.Slopes) WinterKind else Kinds.first { it.first == kind }

/**
 * Waymarked routes around [lat], [lon] from OpenStreetMap, via Waymarked Trails. Asks the server only while open;
 * a tap shows the route on the map ready to follow, the download icon saves it as a track for later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyTrailsSheet(
    lat: Double,
    lon: Double,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onShowMap: (focusTrackId: Long?) -> Unit,
    winter: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(if (winter) TrailKind.Slopes else TrailKind.Hiking) }
    var winterFilter by rememberSaveable { mutableStateOf<WinterSport?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<NearbyTrails>(NearbyTrails.Loading) }
    var saving by remember { mutableStateOf<Trail?>(null) }
    var mapping by remember { mutableStateOf<Any?>(null) }
    val visibleTrails = (state as? NearbyTrails.Ready)?.trails
        ?.filter { !winter || winterFilter == null || it.winterSport == winterFilter }
        .orEmpty()

    LaunchedEffect(kind, attempt) {
        state = NearbyTrails.Loading
        state = loadNearbyTrails(kind, lat, lon)
    }
    // The courses near the user, for the distance in each row and for the map.
    val courses by produceState<Map<Long, TrailLines>?>(null, state) {
        value = (state as? NearbyTrails.Ready)?.takeIf { it.trails.isNotEmpty() }?.let {
            loadTrailLines(kind, it.area, it.trails)
        }
    }
    val distances = remember(courses) { courses?.mapValues { distanceTo(it.value, lat, lon) }.orEmpty() }
    val colors = MaterialTheme.colorScheme
    val kindLabel = stringResource(kindInfo(kind).third)
    val listName = stringResource(R.string.trails_map_list, kindLabel)

    /** Puts [trails] on the map; a single one comes whole and opens its card, ready to follow. */
    fun showOnMap(trails: List<Trail>) {
        val single = trails.singleOrNull()
        if (mapping != null) return
        mapping = single ?: trails
        scope.launch {
            val lines = single?.let { trail ->
                loadTrailDetails(trail)?.lines?.takeIf { it.isNotEmpty() }?.let { mapOf(trail.id to TrailLines(it)) }
            } ?: courses
            if (lines == null) {
                mapping = null
                Toast.makeText(context, R.string.trails_map_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val file = writeTrailsKml(
                listName,
                trails,
                lines,
                {
                    if (winter) {
                        winterColor(it.winterSport, colors).toArgb()
                    } else {
                        reachColor(it.reach, colors).toArgb()
                    }
                },
                File(context.cacheDir, "trails/nearby.kml"),
            )
            val listId = replaceTrailsList(context, listName, file)
            mapping = null
            if (listId == null) {
                Toast.makeText(context, R.string.trails_map_failed, Toast.LENGTH_SHORT).show()
            } else if (single != null) {
                val category = BookmarkManager.INSTANCE.categories.firstOrNull { it.id == listId }
                onShowMap(category?.takeIf { it.tracksCount > 0 }?.getTrackIdByPosition(0))
            } else {
                BookmarkManager.INSTANCE.showBookmarkCategoryOnMap(listId)
                onShowMap(null)
            }
        }
    }

    fun save(trail: Trail) {
        if (saving != null) return
        saving = trail
        scope.launch {
            val file = downloadTrailGpx(trail, File(context.cacheDir, "trails"))
            if (file == null) {
                Toast.makeText(context, R.string.trails_save_failed, Toast.LENGTH_SHORT).show()
            } else {
                importFiles(context, listOf(Uri.fromFile(file)))
                onSaved()
            }
            saving = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Column(Modifier.padding(horizontal = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (winter) R.string.trails_winter_title else R.string.trails_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    AssistChip(
                        onClick = { showOnMap(visibleTrails) },
                        enabled = visibleTrails.isNotEmpty() && courses != null && mapping == null,
                        label = { Text(stringResource(R.string.trails_map)) },
                        leadingIcon = {
                            if (mapping != null && mapping !is Trail) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Map, null, Modifier.size(18.dp))
                            }
                        },
                    )
                }
                Text(
                    stringResource(if (winter) R.string.trails_winter_body else R.string.trails_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(20.dp))
                if (winter) {
                    WinterFilters(selected = winterFilter, onSelect = { winterFilter = it })
                } else {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Kinds.forEachIndexed { i, (value, icon, label) ->
                            SegmentedButton(
                                selected = kind == value,
                                onClick = { kind = value },
                                shape = SegmentedButtonDefaults.itemShape(i, Kinds.size),
                                icon = { Icon(icon, null, Modifier.size(18.dp)) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                contentKey = { it::class },
                label = "trails",
                modifier = Modifier.heightIn(min = 280.dp, max = 460.dp),
            ) { current ->
                when (current) {
                    NearbyTrails.Loading ->
                        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }

                    NearbyTrails.Failed ->
                        EmptyState(
                            icon = Icons.Outlined.CloudOff,
                            title = stringResource(R.string.trails_failed_title),
                            body = stringResource(R.string.trails_failed_body),
                            action = {
                                FilledTonalButton(onClick = { attempt++ }) {
                                    Text(stringResource(R.string.route_retry))
                                }
                            },
                        )

                    is NearbyTrails.Ready ->
                        if (visibleTrails.isEmpty()) {
                            EmptyState(
                                icon = kindInfo(kind).second,
                                title = stringResource(R.string.trails_empty_title),
                                body = stringResource(
                                    if (winter) R.string.trails_winter_empty else R.string.trails_empty_body,
                                ),
                            )
                        } else {
                            LazyColumn {
                                items(visibleTrails, key = { "${it.type}/${it.id}" }) { trail ->
                                    TrailRow(
                                        trail,
                                        distanceM = distances[trail.id],
                                        busy = saving == trail || mapping == trail,
                                        onClick = { showOnMap(listOf(trail)) },
                                        onSave = { save(trail) },
                                    )
                                }
                            }
                        }
                }
            }

            Text(
                stringResource(R.string.trails_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
            )
            if (winter) {
                Text(
                    stringResource(R.string.trails_winter_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp),
                )
            }
        }
    }
}

private val WinterFilterItems = listOf<Pair<WinterSport?, Int>>(
    null to R.string.trails_winter_all,
    WinterSport.Nordic to R.string.trails_winter_nordic,
    WinterSport.Skitour to R.string.trails_winter_skitour,
    WinterSport.Downhill to R.string.trails_winter_downhill,
    WinterSport.Sled to R.string.trails_winter_sled,
    WinterSport.WinterHike to R.string.trails_winter_hike,
    WinterSport.Sleigh to R.string.trails_winter_sleigh,
)

@Composable
internal fun WinterFilters(selected: WinterSport?, onSelect: (WinterSport?) -> Unit) {
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WinterFilterItems) { (sport, label) ->
            FilterChip(
                selected = selected == sport,
                onClick = { onSelect(sport) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

@Composable
private fun TrailRow(trail: Trail, distanceM: Double?, busy: Boolean, onClick: () -> Unit, onSave: () -> Unit) {
    val context = LocalContext.current
    val details by produceState<TrailDetails?>(null, trail) { value = loadTrailDetails(trail) }
    val reach = if (trail.kind == TrailKind.Slopes) {
        stringResource(trail.winterSport.label)
    } else {
        trail.reach?.let { stringResource(it.label) }
    }
    val length = details?.lengthM?.let { formatLength(it, context) }
    val away = distanceM?.let { stringResource(R.string.trails_distance, formatLength(it, context)) }
    ListRow(
        icon = { RefBadge(trail) },
        title = trail.name.ifBlank { trail.ref },
        subtitle = {
            listOfNotNull(reach, length, away).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { SubtitleText(it) }
        },
        onClick = onClick,
        trailing = {
            if (busy) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            } else {
                IconButton(onClick = onSave) {
                    Icon(
                        Icons.Outlined.Download,
                        stringResource(R.string.trails_save),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
    )
}

/** The route's number on a small sign, coloured by how far it reaches, like the signs along the way. */
@Composable
internal fun RefBadge(trail: Trail) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = if (trail.kind == TrailKind.Slopes) {
        val dark = colors.surface.luminance() < 0.5f
        winterColor(trail.winterSport, colors) to if (dark) Color(0xFF17242B) else Color(0xFFFFFFFF)
    } else {
        when (trail.reach) {
            TrailReach.International, TrailReach.National -> colors.primary to colors.onPrimary
            TrailReach.Regional -> colors.tertiary to colors.onTertiary
            TrailReach.Local, null -> colors.secondary to colors.onSecondary
        }
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
        modifier = Modifier.widthIn(min = 40.dp).height(28.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            val ref = trail.ref.ifBlank { null }
            if (ref != null) {
                Text(
                    ref,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 56.dp),
                )
            } else {
                Icon(kindInfo(trail.kind).second, null, Modifier.size(16.dp), tint = content)
            }
        }
    }
}

/** The colour a route is drawn in, by how far it reaches, matching its badge. */
internal fun reachColor(reach: TrailReach?, colors: ColorScheme): Color = when (reach) {
    TrailReach.International, TrailReach.National -> colors.primary
    TrailReach.Regional -> colors.tertiary
    TrailReach.Local, null -> colors.secondary
}

internal fun winterColor(sport: WinterSport?, colors: ColorScheme): Color {
    val dark = colors.surface.luminance() < 0.5f
    return when (sport) {
        WinterSport.Nordic -> if (dark) Color(0xFF45D0D8) else Color(0xFF007F8B)
        WinterSport.Skitour -> if (dark) Color(0xFFC39BE8) else Color(0xFF76509B)
        WinterSport.Downhill -> if (dark) Color(0xFFF07883) else Color(0xFFC43D4B)
        WinterSport.Sled -> if (dark) Color(0xFFF08A78) else Color(0xFFB55745)
        WinterSport.WinterHike -> if (dark) Color(0xFFC5A27E) else Color(0xFF8A6A4F)
        WinterSport.Sleigh -> if (dark) Color(0xFF82959F) else Color(0xFF7C8B95)
        null -> colors.secondary
    }
}

/**
 * Imports [file] as the saved list [name], in place of the one an earlier look at the map left behind, so the map
 * shows the routes like any saved list. Returns the new list, or null if the import failed.
 */
private suspend fun replaceTrailsList(context: Context, name: String, file: File): Long? {
    val manager = BookmarkManager.INSTANCE
    manager.categories.filter { it.name == name }.forEach { manager.deleteCategory(it.id) }
    val done = CompletableDeferred<Boolean>()
    val listener = object : BookmarkManager.BookmarksLoadingListener {
        override fun onBookmarksFileImportSuccessful() {
            done.complete(true)
        }

        override fun onBookmarksFileImportFailed() {
            done.complete(false)
        }
    }
    manager.addLoadingListener(listener)
    val imported = try {
        importFiles(context, listOf(Uri.fromFile(file)))
        withTimeoutOrNull(20_000) { done.await() }
    } finally {
        manager.removeLoadingListener(listener)
    }
    return if (imported == true) manager.categories.lastOrNull { it.name == name }?.id else null
}

internal val TrailReach.label: Int
    get() = when (this) {
        TrailReach.International -> R.string.trails_reach_international
        TrailReach.National -> R.string.trails_reach_national
        TrailReach.Regional -> R.string.trails_reach_regional
        TrailReach.Local -> R.string.trails_reach_local
    }

internal val WinterSport?.label: Int
    get() = when (this) {
        WinterSport.Nordic -> R.string.trails_winter_nordic
        WinterSport.Skitour -> R.string.trails_winter_skitour
        WinterSport.Downhill -> R.string.trails_winter_downhill
        WinterSport.Sled -> R.string.trails_winter_sled
        WinterSport.WinterHike -> R.string.trails_winter_hike
        WinterSport.Sleigh -> R.string.trails_winter_sleigh
        null -> R.string.trails_winter_unknown
    }
