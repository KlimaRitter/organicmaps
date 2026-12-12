package app.organicmaps.next.route

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.downloader.CountryItem

/**
 * The maps the route crosses: a quiet line when all are on the phone, otherwise a card that downloads or updates
 * the rest, so the way stays usable offline.
 */
@Composable
fun RouteMapsCard(maps: RouteMaps, modifier: Modifier = Modifier) {
    val all = maps.maps
    if (all.isEmpty()) return
    val pending = maps.pending
    val colors = MaterialTheme.colorScheme
    if (pending.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
            Icon(Icons.Outlined.CheckCircle, null, tint = colors.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                pluralStringResource(R.plurals.route_maps_ready, all.size, all.size),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        return
    }
    val context = LocalContext.current
    val updatesOnly = pending.all { it.status == CountryItem.STATUS_UPDATABLE }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp).animateContentSize(Motion.standard())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Map, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (updatesOnly) R.string.route_maps_outdated else R.string.route_maps_missing),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                pending.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(12.dp))
            if (maps.downloading) {
                val progress by animateFloatAsState(maps.progress / 100f, Motion.standard(), label = "mapsProgress")
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
                Text(
                    stringResource(R.string.route_maps_loading, maps.progress),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            } else {
                val size = Formatter.formatShortFileSize(context, maps.remainingBytes)
                FilledTonalButton(onClick = maps::download) {
                    Text(
                        stringResource(
                            if (updatesOnly) R.string.route_maps_update else R.string.route_maps_download,
                            size,
                        ),
                    )
                }
            }
        }
    }
}
