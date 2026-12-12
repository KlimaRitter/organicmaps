package app.organicmaps.next.saved

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.IconBadge
import app.organicmaps.next.ui.components.ListRow
import app.organicmaps.next.ui.components.SubtitleText

/** Saving a place: one tap on a list saves it there, or a new list is made for it on the spot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveToListSheet(lists: List<SavedList>, onDismiss: () -> Unit, onPick: (Long) -> Unit, onCreate: (String) -> Unit) {
    var newName by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.save_to_list),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            )
            lists.forEach { list ->
                ListRow(
                    icon = { IconBadge(Icons.Outlined.BookmarkBorder) },
                    title = list.name,
                    subtitle = { SubtitleText(pluralStringResource(R.plurals.saved_places, list.places, list.places)) },
                    onClick = { onPick(list.id) },
                    divider = false,
                )
            }
            val name = newName
            if (name == null) {
                ListRow(
                    icon = { IconBadge(Icons.Outlined.Add) },
                    title = stringResource(R.string.saved_new_list),
                    onClick = { newName = "" },
                    divider = false,
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.saved_list_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    FilledTonalButton(onClick = { onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}
