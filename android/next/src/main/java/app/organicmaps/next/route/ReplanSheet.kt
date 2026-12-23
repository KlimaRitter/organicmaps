package app.organicmaps.next.route

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.TripOrigin
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.bookmarks.data.MapObject
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ReplanChoice { Stop, Destination, Start }

/**
 * Shown instead of the place card when a place is tapped while a route is planned or followed: the place as a stop,
 * as the new destination or as the new start, each with its rough effect on the arrival time.
 */
@Composable
fun ReplanSheet(
    place: MapObject,
    estimate: ReplanEstimate,
    remainingSeconds: Int?,
    destinationName: String?,
    canAddStop: Boolean,
    onStop: () -> Unit,
    onDestination: () -> Unit,
    onStart: () -> Unit,
    onDetails: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val title = place.title.ifBlank { place.subtitle }.ifBlank { stringResource(R.string.place_dropped_pin) }
    val initial = if (canAddStop) ReplanChoice.Stop else ReplanChoice.Destination
    var choice by rememberSaveable(place.lat, place.lon) { mutableStateOf(initial) }

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colors.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = 4.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (place.subtitle.isNotBlank() && place.subtitle != title) {
                        Text(
                            place.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (onDetails != null) TextButton(onClick = onDetails) { Text(stringResource(R.string.replan_details)) }
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp, end = 8.dp).selectableGroup(),
            ) {
                if (canAddStop) {
                    ChoiceRow(
                        icon = Icons.Outlined.AddLocationAlt,
                        label = stringResource(R.string.replan_as_stop),
                        hint = stringResource(
                            R.string.replan_stop_position,
                            estimate.stopPosition,
                            estimate.pointCount,
                        ),
                        deltaSeconds = estimate.stopSeconds,
                        remainingSeconds = remainingSeconds,
                        selected = choice == ReplanChoice.Stop,
                        onSelect = { choice = ReplanChoice.Stop },
                    )
                }
                estimate.destinationSeconds?.let { delta ->
                    ChoiceRow(
                        icon = Icons.Outlined.Flag,
                        label = stringResource(R.string.replan_as_destination),
                        hint = destinationName?.let { stringResource(R.string.replan_replaces, it) },
                        deltaSeconds = delta,
                        remainingSeconds = remainingSeconds,
                        selected = choice == ReplanChoice.Destination,
                        onSelect = { choice = ReplanChoice.Destination },
                    )
                }
                estimate.startSeconds?.let { delta ->
                    ChoiceRow(
                        icon = Icons.Outlined.TripOrigin,
                        label = stringResource(R.string.replan_as_start),
                        hint = stringResource(R.string.replan_start_hint),
                        deltaSeconds = delta,
                        remainingSeconds = null,
                        selected = choice == ReplanChoice.Start,
                        onSelect = { choice = ReplanChoice.Start },
                    )
                }
            }

            Text(
                stringResource(R.string.replan_estimate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
            Button(
                onClick = when (choice) {
                    ReplanChoice.Stop -> onStop
                    ReplanChoice.Destination -> onDestination
                    ReplanChoice.Start -> onStart
                },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, end = 8.dp).heightIn(min = 52.dp),
            ) {
                Text(
                    stringResource(
                        when (choice) {
                            ReplanChoice.Stop -> R.string.replan_add_stop
                            ReplanChoice.Destination -> R.string.replan_set_destination
                            ReplanChoice.Start -> R.string.replan_set_start
                        },
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    icon: ImageVector,
    label: String,
    hint: String?,
    deltaSeconds: Int,
    remainingSeconds: Int?,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val border by animateColorAsState(if (selected) colors.primary else colors.outlineVariant, Motion.standard())
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceContainerLow,
        Motion.standard(),
    )
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(fill, shape)
            .border(if (selected) 2.dp else 1.dp, border, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .background(if (selected) colors.primary else colors.surfaceVariant, CircleShape),
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (selected) colors.onPrimary else colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            remainingSeconds?.let {
                Text(
                    formatArrival(context, (it + deltaSeconds).coerceAtLeast(0)),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                deltaLabel(deltaSeconds),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (deltaSeconds > 0) colors.tertiary else colors.primary,
            )
        }
    }
}

@Composable
private fun deltaLabel(seconds: Int): String {
    val minutes = (abs(seconds) / 60.0).roundToInt()
    return when {
        minutes == 0 -> stringResource(R.string.replan_same)
        seconds > 0 -> stringResource(R.string.replan_more, minutes)
        else -> stringResource(R.string.replan_less, minutes)
    }
}
