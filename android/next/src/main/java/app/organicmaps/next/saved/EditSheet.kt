package app.organicmaps.next.saved

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.Icon as BookmarkIcon
import app.organicmaps.sdk.bookmarks.data.PredefinedColors

/** A saved place or track to edit. */
sealed interface EditTarget {
    data class Place(val id: Long) : EditTarget

    data class Track(val id: Long) : EditTarget
}

/** Values the sheet edits, read once from the engine when it opens. */
private class Draft(val name: String, val notes: String, val color: Int, val listId: Long)

private fun EditTarget.load(): Draft? {
    val manager = BookmarkManager.INSTANCE
    return when (this) {
        is EditTarget.Place -> manager.getBookmarkInfo(id)?.let {
            Draft(it.name, it.description, it.icon.argb(), it.categoryId)
        }
        is EditTarget.Track ->
            if (manager.hasTrack(id)) {
                manager.getTrack(id).let { Draft(it.name, it.description, it.color, it.categoryId) }
            } else {
                null
            }
    }
}

private fun EditTarget.save(name: String, notes: String, color: Int, listId: Long) {
    val manager = BookmarkManager.INSTANCE
    when (this) {
        is EditTarget.Place -> {
            val info = manager.getBookmarkInfo(id) ?: return
            info.update(name, BookmarkIcon(color, info.icon.type), notes)
            if (listId != info.categoryId) info.changeCategory(listId)
        }
        is EditTarget.Track -> {
            val track = manager.getTrack(id)
            track.update(name, color, notes)
            track.setCategoryId(listId)
        }
    }
}

private fun EditTarget.delete() {
    val manager = BookmarkManager.INSTANCE
    when (this) {
        is EditTarget.Place -> manager.deleteBookmark(id)
        is EditTarget.Track -> manager.deleteTrack(id)
    }
}

/** Name, notes, colour and list of a saved place or track, with a way to delete it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditSavedSheet(target: EditTarget, lists: List<SavedList>, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val draft = remember(target) { target.load() }
    if (draft == null) {
        onDismiss()
        return
    }
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(draft.name) }
    var notes by remember { mutableStateOf(draft.notes) }
    var color by remember { mutableIntStateOf(draft.color) }
    var listId by remember { mutableLongStateOf(draft.listId) }
    var confirmDelete by remember { mutableStateOf(false) }
    val palette = remember { PredefinedColors.getAllPredefinedColors() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
        ) {
            Text(
                stringResource(if (target is EditTarget.Track) R.string.edit_track else R.string.edit_place),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.edit_name)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.edit_notes)) },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Label(R.string.edit_color)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                palette.forEach { swatch ->
                    Swatch(Color(swatch), selected = swatch == color) { color = swatch }
                }
            }

            if (lists.size > 1) {
                Label(R.string.edit_list)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lists.forEach { list ->
                        FilterChip(
                            selected = list.id == listId,
                            onClick = { listId = list.id },
                            label = { Text(list.name) },
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = {
                        if (confirmDelete) {
                            target.delete()
                            onSaved()
                        } else {
                            confirmDelete = true
                        }
                    },
                ) {
                    Text(
                        stringResource(if (confirmDelete) R.string.edit_delete_confirm else R.string.delete),
                        color = colors.error,
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        target.save(name.trim(), notes.trim(), color, listId)
                        onSaved()
                    },
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun Label(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
    )
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        Motion.standard(),
        label = "ring",
    )
    val check by animateFloatAsState(if (selected) 1f else 0f, Motion.standard(), label = "check")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .border(BorderStroke(2.dp, ring), CircleShape)
            .padding(4.dp)
            .shadow(1.dp, CircleShape)
            .background(color, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(18.dp).scale(check))
    }
}
