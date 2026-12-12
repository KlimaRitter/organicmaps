package app.organicmaps.next.record

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.route.ElevationProfile
import app.organicmaps.next.route.formatAltitude
import app.organicmaps.next.route.formatLength
import app.organicmaps.next.ui.components.pressScale
import kotlinx.coroutines.delay

/** A ticking clock while recording; only recomposes its readers once a second. */
@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000 - now % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    return now
}

internal fun clock(seconds: Long): String {
    val h = seconds / 3600
    val m = seconds / 60 % 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** A round record button that grows into a live pill with the time and distance while recording. */
@Composable
fun RecordButton(onStart: () -> Unit, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = { if (Recording.active) onOpen() else onStart() },
        shape = CircleShape,
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colors.outlineVariant),
        shadowElevation = 2.dp,
        interactionSource = interaction,
        modifier = Modifier.height(48.dp).scale(pressScale(interaction)),
    ) {
        AnimatedContent(
            targetState = Recording.active,
            transitionSpec = {
                (fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(120)))
                    .using(SizeTransform(clip = true))
            },
            contentAlignment = Alignment.CenterEnd,
            label = "record",
        ) { active ->
            if (active) {
                LivePill()
            } else {
                val label = stringResource(R.string.record_start)
                Box(
                    Modifier.size(48.dp).semantics {
                        contentDescription = label
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    RecordDot(pulse = false)
                }
            }
        }
    }
}

@Composable
private fun RecordDot(pulse: Boolean) {
    val alpha = if (pulse) {
        val transition = rememberInfiniteTransition(label = "pulse")
        transition.animateFloat(1f, 0.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot").value
    } else {
        1f
    }
    Box(
        Modifier
            .size(if (pulse) 10.dp else 16.dp)
            .alpha(alpha)
            .background(MaterialTheme.colorScheme.error, CircleShape),
    )
}

@Composable
private fun LivePill() {
    val context = LocalContext.current
    val now = rememberNow()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(48.dp).padding(start = 16.dp, end = 18.dp),
    ) {
        RecordDot(pulse = true)
        Spacer(Modifier.width(10.dp))
        Text(
            clock(Recording.elapsedSeconds(now)),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        )
        Text(
            "  ·  ${formatLength(Recording.stats.meters, context)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Ends a recording: what was recorded, a name, and save or discard. Dismissing keeps recording. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinishRecordingSheet(onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val now = rememberNow()
    val stats = Recording.stats
    val altitudes = remember(stats) { Recording.altitudes() }
    var name by remember { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RecordDot(pulse = true)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.record_active), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Stat(Icons.Outlined.Route, formatLength(stats.meters, context), R.string.record_distance)
                Stat(Icons.Outlined.Timer, clock(Recording.elapsedSeconds(now)), R.string.record_time)
                Stat(Icons.AutoMirrored.Outlined.TrendingUp, formatAltitude(stats.ascent), R.string.record_ascent)
                Stat(Icons.AutoMirrored.Outlined.TrendingDown, formatAltitude(stats.descent), R.string.record_descent)
            }
            if (altitudes != null) {
                Spacer(Modifier.height(20.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceContainerLowest,
                    shadowElevation = 1.dp,
                ) {
                    ElevationProfile(altitudes, Modifier.padding(14.dp), height = 96.dp, interactive = false)
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.record_name)) },
                placeholder = { Text(stringResource(R.string.record_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = {
                        if (confirmDiscard) {
                            Recording.discard(context)
                            onDismiss()
                        } else {
                            confirmDiscard = true
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (confirmDiscard) R.string.record_discard_confirm else R.string.record_discard,
                        ),
                        color = colors.error,
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        if (Recording.save(context, name)) {
                            Toast.makeText(context, R.string.record_saved, Toast.LENGTH_SHORT).show()
                            onSaved()
                        } else {
                            Toast.makeText(context, R.string.record_nothing, Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    },
                ) {
                    Text(stringResource(R.string.record_save))
                }
            }
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, value: String, label: Int) {
    Column(horizontalAlignment = Alignment.Start) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
