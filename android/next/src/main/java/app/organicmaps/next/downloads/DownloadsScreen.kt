package app.organicmaps.next.downloads

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.EmptyState
import app.organicmaps.next.ui.components.IconBadge
import app.organicmaps.next.ui.components.ListRow
import app.organicmaps.next.ui.components.Page
import app.organicmaps.next.ui.components.SectionTitle
import app.organicmaps.next.ui.components.SubtitleText
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.downloader.CountryItem
import kotlin.math.roundToInt

@Composable
fun DownloadsPage(model: DownloadsModel, onBack: () -> Unit, onBrowse: () -> Unit) {
    val items = remember(model.version) { model.list(null) }
    val updatable = remember(model.version) { model.updatableCount() }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    Page(
        title = stringResource(R.string.downloads_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = onBrowse) { Icon(Icons.Outlined.Add, stringResource(R.string.downloads_add)) }
        },
    ) {
        if (items.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.CloudDownload,
                title = stringResource(R.string.downloads_empty_title),
                body = stringResource(R.string.downloads_empty_body),
                action = { Button(onClick = onBrowse) { Text(stringResource(R.string.downloads_add)) } },
            )
            return@Page
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            if (updatable > 0) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        ) {
                            Icon(Icons.Outlined.Update, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(16.dp))
                            Text(
                                stringResource(R.string.downloads_updates, updatable),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = model::updateAll) { Text(stringResource(R.string.downloads_update_all)) }
                        }
                    }
                }
            }
            // Leases belong to single regions, so a country is split by what each of its regions is.
            val groups = items.map { it to model.downloadedLeaves(it) }
            val borrowed = groups.mapNotNull { (top, leaves) ->
                leaves.filter { model.leases.isLeased(it.id) }.takeIf { it.isNotEmpty() }?.let { top to it }
            }
            val kept = groups.mapNotNull { (top, leaves) ->
                leaves.filterNot { model.leases.isLeased(it.id) }.takeIf { it.isNotEmpty() }?.let { top to it }
            }
            if (borrowed.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.downloads_borrowed)) }
                regionGroups(model, borrowed, expanded, "b")
            }
            if (kept.isNotEmpty()) {
                item {
                    SectionTitle(
                        stringResource(if (borrowed.isEmpty()) R.string.downloads_on_device else R.string.downloads_kept),
                    )
                }
                regionGroups(model, kept, expanded, "k")
            }
            item {
                FilledTonalButton(onClick = onBrowse, modifier = Modifier.padding(20.dp).fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.downloads_add))
                }
            }
        }
    }
}

/** Countries with their regions on the device; a country with several regions folds them away under itself. */
private fun LazyListScope.regionGroups(
    model: DownloadsModel,
    groups: List<Pair<CountryItem, List<CountryItem>>>,
    expanded: MutableMap<String, Boolean>,
    section: String,
) {
    groups.forEach { (top, leaves) ->
        val single = leaves.singleOrNull()?.takeIf { it.id == top.id }
        if (single != null) {
            item(key = "$section/${single.id}") { DownloadedRow(model, single) }
            return@forEach
        }
        val key = "$section/${top.id}"
        val open = expanded[key] == true
        item(key = key) { CountryRow(top, leaves, open) { expanded[key] = !open } }
        if (open) {
            items(leaves, key = { "$key/${it.id}" }) { leaf ->
                Box(Modifier.padding(start = 24.dp)) { DownloadedRow(model, leaf) }
            }
        }
    }
}

/** A country heading its regions on the device, with how many there are and their size. */
@Composable
private fun CountryRow(top: CountryItem, leaves: List<CountryItem>, open: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.standard(), label = "fold")
    ListRow(
        icon = { IconBadge(Icons.Outlined.Map) },
        title = top.name,
        subtitle = {
            val size = Formatter.formatShortFileSize(context, leaves.sumOf { it.getDisplaySize(true) })
            SubtitleText("${context.getString(R.string.downloads_regions, leaves.size)} · $size")
        },
        onClick = onToggle,
        trailing = {
            Icon(
                Icons.Outlined.ExpandMore,
                null,
                Modifier.padding(12.dp).graphicsLayer { rotationZ = turn },
            )
        },
    )
}

/** A map on the device; borrowed maps wear the terracotta hourglass and their days left. */
@Composable
private fun DownloadedRow(model: DownloadsModel, item: CountryItem) {
    val context = LocalContext.current
    val expiry = model.leases.expiry(item.id)
    var menu by remember { mutableStateOf(false) }
    ListRow(
        icon = {
            if (expiry != null) {
                IconBadge(
                    Icons.Outlined.HourglassTop,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            } else {
                IconBadge(Icons.Outlined.Map)
            }
        },
        title = item.name,
        subtitle = {
            val base = subtitle(context, item, downloaded = true)
            SubtitleText(
                if (expiry == null) {
                    base
                } else {
                    val days = MapLeases.daysLeft(expiry)
                    "${context.resources.getQuantityString(R.plurals.downloads_days_left, days, days)} · $base"
                },
            )
        },
        onClick = { menu = true },
        trailing = {
            Box {
                StatusAction(model, item)
                DropdownMenu(expanded = menu, onDismissRequest = {
                    menu = false
                }, shape = MaterialTheme.shapes.medium) {
                    if (expiry != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.downloads_keep)) },
                            leadingIcon = { Icon(Icons.Outlined.Home, null) },
                            onClick = {
                                menu = false
                                model.keep(item.id)
                            },
                        )
                    }
                    if (item.status == CountryItem.STATUS_UPDATABLE) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.downloads_update)) },
                            leadingIcon = { Icon(Icons.Outlined.Update, null) },
                            onClick = {
                                menu = false
                                model.update(item.id)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                        onClick = {
                            menu = false
                            model.delete(item.id)
                        },
                    )
                }
            }
        },
    )
}

/** One level of the map catalogue: continents, countries, regions. */
@Composable
fun BrowsePage(
    model: DownloadsModel,
    root: String,
    title: String,
    onBack: () -> Unit,
    onOpen: (id: String, name: String) -> Unit,
) {
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("") }
    val all = remember(root, model.version) { model.list(root) }
    val items = all.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
    Page(title = title.ifEmpty { stringResource(R.string.downloads_all_maps) }, onBack = onBack) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .height(48.dp)
                    .let { it },
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxSize(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                    Icon(
                        Icons.Outlined.Search,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (filter.isEmpty()) {
                            Text(
                                stringResource(R.string.downloads_filter),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = filter,
                            onValueChange = { filter = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            var lastCategory = -1
            items.forEach { item ->
                if (CountryItem.isRoot(root) && item.category != lastCategory && filter.isBlank()) {
                    lastCategory = item.category
                    val header =
                        when (item.category) {
                            CountryItem.CATEGORY_NEAR_ME -> R.string.downloads_near_you
                            CountryItem.CATEGORY_DOWNLOADED -> R.string.downloads_on_device
                            else -> R.string.downloads_all_maps
                        }
                    item(key = "h$lastCategory") { SectionTitle(stringResource(header)) }
                }
                item(key = "${item.category}/${item.id}") {
                    ListRow(
                        icon = { IconBadge(if (item.isExpandable) Icons.Outlined.Public else Icons.Outlined.Map) },
                        title = item.name,
                        subtitle = { SubtitleText(subtitle(context, item, downloaded = false)) },
                        onClick = {
                            if (item.isExpandable) {
                                onOpen(item.id, item.name)
                            } else if (item.status == CountryItem.STATUS_DOWNLOADABLE) {
                                model.download(item.id)
                            }
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusAction(model, item)
                                if (item.isExpandable) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun subtitle(context: android.content.Context, item: CountryItem, downloaded: Boolean): String {
    val size = Formatter.formatShortFileSize(context, item.getDisplaySize(downloaded))
    val parts = mutableListOf<String>()
    if (item.isExpandable) parts += context.getString(R.string.downloads_regions, item.totalChildCount)
    parts += size
    if (item.status == CountryItem.STATUS_UPDATABLE) parts += context.getString(R.string.downloads_update_available)
    if (item.status == CountryItem.STATUS_FAILED) parts += context.getString(errorText(item.errorCode))
    return parts.joinToString(" · ")
}

/** The trailing control reflects the region's state and does the obvious next thing. */
@Composable
fun StatusAction(model: DownloadsModel, item: CountryItem) {
    AnimatedContent(
        targetState = item.status,
        transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
        label = "status",
    ) { status ->
        when (status) {
            CountryItem.STATUS_PROGRESS, CountryItem.STATUS_ENQUEUED, CountryItem.STATUS_APPLYING -> {
                val value by animateFloatAsState(model.progress[item.id] ?: 0f, Motion.standard(), label = "dl")
                IconButton(onClick = { model.cancel(item.id) }) {
                    Box(contentAlignment = Alignment.Center) {
                        if (status == CountryItem.STATUS_PROGRESS && value > 0f) {
                            CircularProgressIndicator(progress = {
                                value
                            }, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        } else {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        }
                        Icon(Icons.Outlined.Stop, stringResource(R.string.cancel), Modifier.size(14.dp))
                    }
                }
            }

            CountryItem.STATUS_DOWNLOADABLE, CountryItem.STATUS_PARTLY ->
                IconButton(onClick = { model.download(item.id) }) {
                    Icon(
                        Icons.Outlined.Download,
                        stringResource(R.string.downloads_download),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

            CountryItem.STATUS_FAILED ->
                IconButton(onClick = { model.retry(item.id) }) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        stringResource(R.string.route_retry),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }

            CountryItem.STATUS_UPDATABLE ->
                IconButton(onClick = { model.update(item.id) }) {
                    Icon(
                        Icons.Outlined.Refresh,
                        stringResource(R.string.downloads_update),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

            CountryItem.STATUS_DONE ->
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                }

            else -> Spacer(Modifier.size(48.dp))
        }
    }
}

/** A quiet card on the map offering the region that's in view. */
@Composable
fun DownloadPrompt(model: DownloadsModel, modifier: Modifier = Modifier) {
    val region = model.currentRegion ?: return
    val context = LocalContext.current
    val active =
        region.status == CountryItem.STATUS_PROGRESS ||
            region.status == CountryItem.STATUS_ENQUEUED ||
            region.status == CountryItem.STATUS_APPLYING
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Outlined.CloudDownload, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(region.name, style = MaterialTheme.typography.titleSmall)
                    SubtitleText(
                        if (region.status == CountryItem.STATUS_PROGRESS && model.progress[region.id] != null) {
                            stringResource(
                                R.string.downloads_downloading_percent,
                                ((model.progress[region.id] ?: 0f) * 100).roundToInt(),
                            )
                        } else if (active) {
                            stringResource(R.string.downloads_downloading)
                        } else if (region.status == CountryItem.STATUS_FAILED) {
                            stringResource(errorText(region.errorCode))
                        } else {
                            stringResource(
                                R.string.downloads_prompt,
                                Formatter.formatShortFileSize(context, region.size),
                            )
                        },
                    )
                }
                if (region.status == CountryItem.STATUS_FAILED) {
                    FilledTonalButton(onClick = {
                        model.retry(region.id)
                    }) { Text(stringResource(R.string.route_retry)) }
                } else if (!active) {
                    Button(onClick = {
                        model.choose(region.id)
                    }) { Text(stringResource(R.string.downloads_download)) }
                } else {
                    StatusAction(model, region)
                }
            }
            // A thin bar under the prompt, so a running download reads at a glance while panning the map.
            androidx.compose.animation.AnimatedVisibility(visible = active) {
                val value by animateFloatAsState(model.progress[region.id] ?: 0f, Motion.standard(), label = "prompt")
                if (region.status == CountryItem.STATUS_PROGRESS && value > 0f) {
                    LinearProgressIndicator(
                        progress = { value },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, end = 8.dp),
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp, end = 8.dp))
                }
            }
        }
    }
}

private fun errorText(code: Int): Int = when (code) {
    CountryItem.ERROR_NO_INTERNET -> R.string.downloads_error_offline
    CountryItem.ERROR_OOM -> R.string.downloads_error_space
    else -> R.string.downloads_failed
}

/** Mobile data confirmation and the out-of-space notice, shown wherever a download starts. */
@Composable
fun DownloadDialogs(model: DownloadsModel) {
    if (model.pendingCellular != null) {
        AlertDialog(
            onDismissRequest = model::dismissDialogs,
            icon = { Icon(Icons.Outlined.SignalCellularAlt, null) },
            title = { Text(stringResource(R.string.downloads_cellular_title)) },
            text = { Text(stringResource(R.string.downloads_cellular_body)) },
            confirmButton = {
                TextButton(onClick = model::allowCellular) { Text(stringResource(R.string.downloads_download)) }
            },
            dismissButton = { TextButton(onClick = model::dismissDialogs) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (model.noSpace) {
        AlertDialog(
            onDismissRequest = model::dismissDialogs,
            icon = { Icon(Icons.Outlined.SdStorage, null) },
            title = { Text(stringResource(R.string.downloads_error_space)) },
            text = { Text(stringResource(R.string.downloads_no_space_body)) },
            confirmButton = { TextButton(onClick = model::dismissDialogs) { Text(stringResource(R.string.ok)) } },
        )
    }
}
