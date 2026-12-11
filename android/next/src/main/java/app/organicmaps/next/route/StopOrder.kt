package app.organicmaps.next.route

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.routing.RouteMarkData

private val RowHeight = 56.dp

/**
 * The route's points as a list to put in order by dragging the handles. The first point starts the route, the last
 * one ends it, so dragging any point to an end makes it the start or the destination. Nothing is rebuilt until done.
 */
@Composable
fun StopOrderEditor(model: RouteModel) {
    val colors = MaterialTheme.colorScheme
    val order = remember { mutableStateListOf<RouteMarkData>().apply { addAll(model.points) } }
    var dragged by remember { mutableStateOf<RouteMarkData?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    val haptics = LocalHapticFeedback.current
    val myPosition = stringResource(R.string.route_my_position)
    val stopLabel = stringResource(R.string.route_stop)
    val upLabel = stringResource(R.string.route_move_up)
    val downLabel = stringResource(R.string.route_move_down)

    fun move(from: Int, to: Int) {
        if (to !in order.indices || from == to) return
        order.add(to, order.removeAt(from))
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(
            stringResource(R.string.route_reorder_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(userScrollEnabled = false, modifier = Modifier.fillMaxWidth().height(RowHeight * order.size)) {
            itemsIndexed(order, key = { _, point -> System.identityHashCode(point) }) { index, point ->
                val isDragged = point === dragged
                val lift by animateDpAsState(if (isDragged) 10.dp else 0.dp, Motion.standard(), label = "lift")
                val scale by animateFloatAsState(if (isDragged) 1.02f else 1f, Motion.standard(), label = "scale")
                val label = when {
                    point.mIsMyPosition -> myPosition
                    else -> point.mTitle?.ifBlank { null } ?: point.mSubtitle?.ifBlank { null } ?: stopLabel
                }
                Box(
                    Modifier
                        .then(if (isDragged) Modifier else Modifier.animateItem(placementSpec = Motion.standard()))
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragged) offset else 0f
                            scaleX = scale
                            scaleY = scale
                        }
                        .height(RowHeight)
                        .padding(vertical = 3.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDragged) colors.surfaceContainerLowest else colors.surfaceContainer,
                        shadowElevation = lift,
                        modifier = Modifier.fillMaxWidth().height(RowHeight - 6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(start = 14.dp)
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction(upLabel) {
                                            move(index, index - 1)
                                            true
                                        },
                                        CustomAccessibilityAction(downLabel) {
                                            move(index, index + 1)
                                            true
                                        },
                                    )
                                },
                        ) {
                            PointBadge(index, order.lastIndex)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                label,
                                style = if (index == 0 || index == order.lastIndex) {
                                    MaterialTheme.typography.titleSmall
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            // The handle takes the drag, so the sheet itself still scrolls everywhere else.
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(point) {
                                        detectDragGestures(
                                            onDragStart = {
                                                dragged = point
                                                offset = 0f
                                                haptics.performHapticFeedback(
                                                    HapticFeedbackType.GestureThresholdActivate,
                                                )
                                            },
                                            onDragEnd = {
                                                dragged = null
                                                offset = 0f
                                            },
                                            onDragCancel = {
                                                dragged = null
                                                offset = 0f
                                            },
                                        ) { change, drag ->
                                            change.consume()
                                            offset += drag.y
                                            val at = order.indexOf(point)
                                            // Swap once the row is halfway over a neighbour, keeping it under the finger.
                                            if (offset > rowPx / 2 && at < order.lastIndex) {
                                                move(at, at + 1)
                                                offset -= rowPx
                                            } else if (offset < -rowPx / 2 && at > 0) {
                                                move(at, at - 1)
                                                offset += rowPx
                                            }
                                        }
                                    },
                            ) {
                                Icon(
                                    Icons.Outlined.DragIndicator,
                                    stringResource(R.string.route_drag),
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
            if (order.size > 3) {
                TextButton(onClick = {
                    val result = model.optimizeOrder(order.toList())
                    order.clear()
                    order.addAll(result)
                }) {
                    Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.route_optimize))
                }
            }
            TextButton(onClick = { order.reverse() }) {
                Icon(Icons.Outlined.SwapVert, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.route_reverse))
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            FilledTonalButton(onClick = model::cancelReorder, modifier = Modifier.weight(1f).height(48.dp)) {
                Text(stringResource(R.string.cancel))
            }
            Button(
                onClick = { model.applyOrder(order.toList()) },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(stringResource(R.string.route_reorder_done))
            }
        }
    }
}

/** Start ring, numbered stop, destination dot: the same marks as on the map. */
@Composable
private fun PointBadge(index: Int, last: Int) {
    val colors = MaterialTheme.colorScheme
    when (index) {
        0 -> Box(Modifier.padding(horizontal = 4.dp).size(14.dp).border(3.dp, colors.primary, CircleShape))
        last -> Box(Modifier.padding(horizontal = 4.dp).size(14.dp).background(colors.tertiary, CircleShape))
        else -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(22.dp).background(colors.secondaryContainer, CircleShape),
        ) {
            Text(
                index.toString(),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSecondaryContainer,
            )
        }
    }
}
