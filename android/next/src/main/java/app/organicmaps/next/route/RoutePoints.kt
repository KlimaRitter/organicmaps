package app.organicmaps.next.route

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.routing.RouteMarkData
import app.organicmaps.sdk.routing.RouteMarkType

/**
 * Start, stops and destination: a choice between a one-way route and a loop back to the start, a list that folds
 * away to one line, and a switch that keeps the stops in the order with the shortest way.
 */
@Composable
fun RoutePoints(model: RouteModel) {
    val colors = MaterialTheme.colorScheme
    val loop = model.isLoop
    val generated = model.roundTrip != null
    // A loop's last point is the way back to the start; it is listed as such, not as a place of its own.
    val visits = if (loop) model.points.dropLast(1) else model.points
    val stops = model.points.count { it.mPointType == RouteMarkType.Intermediate }
    var expanded by rememberSaveable { mutableStateOf(true) }
    val stopLabel = stringResource(R.string.route_stop)
    val myPosition = stringResource(R.string.route_my_position)
    fun label(point: RouteMarkData) = when {
        point.mIsMyPosition -> myPosition
        else -> point.mTitle?.ifBlank { null } ?: point.mSubtitle?.ifBlank { null } ?: stopLabel
    }

    Column(Modifier.padding(horizontal = 20.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !loop,
                onClick = model::openLoop,
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text(stringResource(R.string.route_one_way)) },
            )
            SegmentedButton(
                selected = loop,
                onClick = model::closeLoop,
                enabled = loop || model.points.size >= 2,
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text(stringResource(R.string.round_trip)) },
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Column(
                Modifier.animateContentSize(Motion.standard()).padding(start = 16.dp, end = 4.dp, bottom = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val summary = buildString {
                        append(pluralStringResource(R.plurals.route_points, visits.size, visits.size))
                        when {
                            loop -> append(" · ").append(stringResource(R.string.route_loop_summary))
                            visits.size > 2 ->
                                append(" · ").append(stringResource(R.string.route_via, label(visits[1])))
                        }
                    }
                    val toggleLabel =
                        stringResource(if (expanded) R.string.route_collapse else R.string.route_expand)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(onClickLabel = toggleLabel) { expanded = !expanded },
                    ) {
                        Text(
                            summary,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                    if (!generated && (!loop || stops >= 2)) {
                        IconButton(onClick = model::reverse) {
                            Icon(Icons.Outlined.SwapVert, stringResource(R.string.route_swap))
                        }
                    }
                }
                if (expanded) {
                    HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(end = 12.dp))
                    visits.forEachIndexed { i, point ->
                        val isStart = i == 0
                        val isEnd = !loop && i == visits.lastIndex
                        PointRow(
                            number = (i + 1).toString(),
                            label = label(point),
                            badge = when {
                                isStart -> colors.primaryContainer
                                isEnd -> colors.tertiary
                                else -> colors.surfaceVariant
                            },
                            onBadge = when {
                                isStart -> colors.onPrimaryContainer
                                isEnd -> colors.onTertiary
                                else -> colors.onSurfaceVariant
                            },
                            note = when {
                                isStart -> stringResource(R.string.route_origin)
                                isEnd -> stringResource(R.string.route_destination)
                                else -> null
                            },
                            // A loop needs a stop to turn at, and a generated loop's stops only make sense together.
                            onRemove = if (!isStart && !isEnd && !generated && !(loop && stops == 1)) {
                                { model.removeStop(point) }
                            } else {
                                null
                            },
                        )
                    }
                    if (loop && visits.isNotEmpty()) ReturnRow(stringResource(R.string.route_back_to, label(visits[0])))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (model.canAddStop && model.end != null) {
                            TextButton(onClick = model::startStopPick) {
                                Icon(Icons.Outlined.AddLocationAlt, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.route_add_stop))
                            }
                        }
                        if (stops > 0 && !generated && !model.autoStopOrder) {
                            TextButton(onClick = model::startReorder) {
                                Icon(Icons.Outlined.Reorder, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.route_reorder))
                            }
                        }
                    }
                }
            }
        }
        if (!generated) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .toggleable(model.autoStopOrder, role = Role.Switch, onValueChange = model::updateAutoStopOrder)
                    .padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.route_auto_order), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.route_auto_order_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = model.autoStopOrder, onCheckedChange = null)
            }
        }
        if (model.stopLimitReached) {
            Text(
                stringResource(R.string.route_stop_limit),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
}

@Composable
private fun PointRow(
    number: String,
    label: String,
    badge: Color,
    onBadge: Color,
    note: String?,
    onRemove: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp).background(badge, CircleShape)) {
            Text(number, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = onBadge)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        when {
            onRemove != null -> IconButton(onClick = onRemove) {
                Icon(
                    Icons.Outlined.Close,
                    stringResource(R.string.route_remove_stop),
                    Modifier.size(18.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
            note != null -> Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun ReturnRow(label: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(24.dp).border(1.5.dp, colors.outline, CircleShape),
        ) {
            Icon(Icons.AutoMirrored.Outlined.Undo, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
    }
}
