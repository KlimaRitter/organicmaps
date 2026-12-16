package app.organicmaps.next.route

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.home.importFiles
import app.organicmaps.sdk.location.LocationHelper
import java.io.File
import kotlinx.coroutines.launch

/**
 * The card for a nearby route picked on the map: what it is, how long it runs and how far away it is, with a way to
 * follow it right away or save the whole route as a track. [onSaved] leads on to the saved lists.
 */
@Composable
fun NearbyTrailCard(
    trail: Trail,
    location: LocationHelper,
    onClose: () -> Unit,
    onNavigate: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val details by produceState<TrailDetails?>(null, trail) { value = loadTrailDetails(trail) }
    val here = remember(trail) { location.myPosition }
    val distance = details?.let { d -> here?.let { distanceTo(TrailLines(d.lines), it.lat, it.lon) } }
    var saving by remember(trail) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colors.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RefBadge(trail)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        trail.name.ifBlank { trail.ref },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val kind = stringResource(Kinds.first { it.first == trail.kind }.third)
                    val reach = trail.reach?.let { stringResource(it.label) }
                    Text(
                        listOfNotNull(kind, reach).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.close))
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 20.dp, end = 12.dp),
            ) {
                Stat(
                    label = stringResource(R.string.trails_length),
                    value = details?.lengthM?.let { formatLength(it, context) },
                    modifier = Modifier.weight(1f),
                )
                Stat(
                    label = stringResource(R.string.trails_away),
                    value = distance?.let { formatLength(it, context) },
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 20.dp, end = 12.dp),
            ) {
                Button(onClick = onNavigate, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Navigation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.track_navigate))
                }
                OutlinedButton(
                    onClick = {
                        if (saving) return@OutlinedButton
                        saving = true
                        scope.launch {
                            val file = downloadTrailGpx(trail, File(context.cacheDir, "trails"))
                            if (file == null) {
                                Toast.makeText(context, R.string.trails_save_failed, Toast.LENGTH_SHORT).show()
                            } else {
                                importFiles(context, listOf(Uri.fromFile(file)))
                                onSaved()
                            }
                            saving = false
                        }
                    },
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Download, stringResource(R.string.trails_save), Modifier.size(18.dp))
                    }
                }
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trail.link()))) }
                }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        stringResource(R.string.trails_open_web),
                        Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** One figure in a soft tile; a dash until it is known. */
@Composable
private fun Stat(label: String, value: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(value ?: "–", style = MaterialTheme.typography.titleMedium)
        }
    }
}
