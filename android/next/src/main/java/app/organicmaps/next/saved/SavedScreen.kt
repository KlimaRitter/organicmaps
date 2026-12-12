package app.organicmaps.next.saved

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.home.importFiles
import app.organicmaps.next.route.formatLength
import app.organicmaps.next.ui.components.EmptyState
import app.organicmaps.next.ui.components.IconBadge
import app.organicmaps.next.ui.components.ListRow
import app.organicmaps.next.ui.components.Page
import app.organicmaps.next.ui.components.SectionTitle
import app.organicmaps.next.ui.components.SubtitleText
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.bookmarks.data.FileType
import kotlinx.coroutines.launch

@Composable
fun SavedListsPage(model: SavedModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // GPX, KML and KMZ files; many file managers report them as generic binary data, so offer every file.
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch { importFiles(context, uris) }
    }
    var creating by remember { mutableStateOf(false) }
    Page(
        title = stringResource(R.string.saved_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = { importer.launch(arrayOf("*/*")) }) {
                Icon(Icons.Outlined.FileOpen, stringResource(R.string.saved_import))
            }
            IconButton(onClick = {
                creating = true
            }) { Icon(Icons.Outlined.Add, stringResource(R.string.saved_new_list)) }
        },
    ) {
        val lists = model.lists
        LazyColumn(
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            items(lists, key = { it.id }) { list ->
                ListRow(
                    icon = { IconBadge(Icons.Outlined.BookmarkBorder) },
                    title = list.name,
                    subtitle = { SubtitleText(listCount(list)) },
                    onClick = { onOpen(list.id) },
                    trailing = {
                        IconButton(onClick = { model.toggleVisible(list.id) }) {
                            Icon(
                                if (list.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                stringResource(R.string.saved_toggle_visible),
                                tint = MaterialTheme.colorScheme.run { if (list.visible) primary else outline },
                            )
                        }
                    },
                )
            }
            if (lists.all { it.places == 0 && it.tracks == 0 } && !model.loading) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = stringResource(R.string.saved_empty_title),
                        body = stringResource(R.string.saved_empty_body),
                    )
                }
            }
        }
    }
    if (creating) {
        NameDialog(
            title = stringResource(R.string.saved_new_list),
            initial = "",
            onDismiss = { creating = false },
            onConfirm = {
                model.create(it)
                creating = false
            },
        )
    }
}

@Composable
private fun listCount(list: SavedList): String {
    val places = pluralStringResource(R.plurals.saved_places, list.places, list.places)
    if (list.tracks == 0) return places
    return places + " · " + pluralStringResource(R.plurals.saved_tracks, list.tracks, list.tracks)
}

@Composable
fun SavedListPage(
    model: SavedModel,
    listId: Long,
    onBack: () -> Unit,
    onShowOnMap: () -> Unit,
    onFollowTrack: (Long) -> Unit,
) {
    val list = model.lists.firstOrNull { it.id == listId }
    if (list == null) {
        // Deleted while open.
        onBack()
        return
    }
    val places = remember(listId, model.version) { model.places(listId) }
    val tracks = remember(listId, model.version) { model.tracks(listId) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }
    val context = LocalContext.current

    Page(
        title = list.name,
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                model.showList(listId)
                onShowOnMap()
            }) { Icon(Icons.Outlined.Map, stringResource(R.string.search_show_on_map)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(expanded = menu, onDismissRequest = {
                    menu = false
                }, shape = MaterialTheme.shapes.medium) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_rename)) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                        onClick = {
                            menu = false
                            renaming = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_share_list)) },
                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                        onClick = {
                            menu = false
                            Sharing.shareList(context, listId, FileType.Kmz)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_export_gpx)) },
                        leadingIcon = { Icon(Icons.Outlined.FileDownload, null) },
                        onClick = {
                            menu = false
                            Sharing.shareList(context, listId, FileType.Gpx)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.saved_delete_list)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                        enabled = model.lists.size > 1,
                        onClick = {
                            menu = false
                            deleting = true
                        },
                    )
                }
            }
        },
    ) {
        if (places.isEmpty() && tracks.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.BookmarkBorder,
                title = stringResource(R.string.saved_list_empty_title),
                body = stringResource(R.string.saved_empty_body),
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            if (tracks.isNotEmpty()) {
                item(key = "tracks") { SectionTitle(stringResource(R.string.saved_tracks_title)) }
                items(tracks, key = { "t${it.id}" }) { track ->
                    SwipeToDelete(onDelete = { model.deleteTrack(track.id) }) {
                        TrackRow(
                            track,
                            onClick = { editing = EditTarget.Track(track.id) },
                            onFollow = { onFollowTrack(track.id) },
                        )
                    }
                }
                if (places.isNotEmpty()) {
                    item(key = "places") {
                        SectionTitle(stringResource(R.string.saved_places_title))
                    }
                }
            }
            items(places, key = { it.id }) { place ->
                SwipeToDelete(onDelete = { model.deletePlace(place.id) }) {
                    ListRow(
                        icon = { PlaceIcon(place) },
                        title = place.name,
                        subtitle = {
                            val line = listOf(place.type, place.address).filter { it.isNotBlank() }.joinToString(" · ")
                            if (line.isNotEmpty()) SubtitleText(line)
                        },
                        onClick = {
                            model.showPlace(place.id)
                            onShowOnMap()
                        },
                        trailing = {
                            IconButton(onClick = { editing = EditTarget.Place(place.id) }) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    stringResource(R.string.edit_place),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    editing?.let { target ->
        EditSavedSheet(
            target,
            model.lists,
            onDismiss = { editing = null },
            onSaved = {
                editing = null
                model.refresh()
            },
        )
    }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.saved_rename),
            initial = list.name,
            onDismiss = { renaming = false },
            onConfirm = {
                model.rename(listId, it)
                renaming = false
            },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.saved_delete_list_title, list.name)) },
            text = { Text(stringResource(R.string.saved_delete_list_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    model.deleteList(listId)
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A track in its own colour; tapping edits it, the button plans the way along it. */
@Composable
private fun TrackRow(track: SavedTrack, onClick: () -> Unit, onFollow: () -> Unit) {
    val context = LocalContext.current
    ListRow(
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(40.dp).background(Color(track.color).copy(alpha = 0.16f), CircleShape),
            ) {
                Icon(Icons.Outlined.Route, null, tint = Color(track.color), modifier = Modifier.size(22.dp))
            }
        },
        title = track.name.ifBlank { stringResource(R.string.track_unnamed) },
        subtitle = { if (track.meters > 0) SubtitleText(formatLength(track.meters, context)) },
        onClick = onClick,
        trailing = {
            FilledTonalButton(onClick = onFollow, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text(stringResource(R.string.track_follow))
            }
        },
    )
}

@Composable
private fun PlaceIcon(place: SavedPlace) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(40.dp).background(Color(place.color), CircleShape),
    ) {
        if (place.iconRes != 0) {
            Icon(painterResource(place.iconRes), null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            val color by animateColorAsState(
                if (state.targetValue == SwipeToDismissBoxValue.EndToStart) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                Motion.standard(),
                label = "swipe",
            )
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp),
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.saved_list_name)) },
                shape = MaterialTheme.shapes.medium,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(text)
            }, enabled = text.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
