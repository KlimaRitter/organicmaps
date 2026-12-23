package app.organicmaps.next.route

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.saved.SavedPlace
import app.organicmaps.next.ui.components.EmptyState
import app.organicmaps.next.ui.components.IconBadge
import app.organicmaps.next.ui.components.ListRow
import app.organicmaps.next.ui.components.SectionTitle
import app.organicmaps.next.ui.components.SubtitleText

/** "Where to?": a search entry plus saved places and recent searches as one-tap destinations. */
@Composable
fun RouteTabPage(
    saved: List<SavedPlace>,
    recents: List<String>,
    onSearch: () -> Unit,
    onRecent: (String) -> Unit,
    onPlace: (SavedPlace) -> Unit,
    onRoundTrip: () -> Unit,
    onNearbyTrails: () -> Unit,
    onWinterTrails: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 112.dp), modifier = Modifier.statusBarsPadding()) {
            item {
                Text(
                    stringResource(R.string.route_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp),
                )
            }
            item {
                Surface(
                    onClick = onSearch,
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(56.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            stringResource(R.string.route_search_destination),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                ShortcutCard(
                    icon = Icons.Outlined.Loop,
                    title = stringResource(R.string.round_trip),
                    teaser = stringResource(R.string.round_trip_teaser),
                    onClick = onRoundTrip,
                )
            }
            item {
                ShortcutCard(
                    icon = Icons.Outlined.Hiking,
                    title = stringResource(R.string.trails_title),
                    teaser = stringResource(R.string.trails_teaser),
                    onClick = onNearbyTrails,
                )
            }
            item {
                ShortcutCard(
                    icon = Icons.Outlined.AcUnit,
                    title = stringResource(R.string.trails_winter_title),
                    teaser = stringResource(R.string.trails_winter_teaser),
                    onClick = onWinterTrails,
                )
            }
            if (saved.isEmpty() && recents.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Directions,
                        title = stringResource(R.string.route_empty_title),
                        body = stringResource(R.string.route_empty_body),
                    )
                }
            }
            if (saved.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.saved_title), Modifier.padding(top = 8.dp)) }
                items(saved, key = { it.id }) { place ->
                    ListRow(
                        icon = { IconBadge(Icons.Outlined.Place) },
                        title = place.name,
                        subtitle = { if (place.address.isNotBlank()) SubtitleText(place.address) },
                        onClick = { onPlace(place) },
                        trailing = {
                            Icon(
                                Icons.Outlined.Directions,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        },
                    )
                }
            }
            if (recents.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.search_recent)) }
                items(recents) { recent ->
                    ListRow(
                        icon = {
                            Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        title = recent,
                        onClick = { onRecent(recent) },
                    )
                }
            }
        }
    }
}

/** A raised card that starts something from where the user stands. */
@Composable
private fun ShortcutCard(icon: ImageVector, title: String, teaser: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 2.dp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconBadge(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    teaser,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
