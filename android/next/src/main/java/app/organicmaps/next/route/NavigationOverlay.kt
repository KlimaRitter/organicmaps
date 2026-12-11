package app.organicmaps.next.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.organicmaps.next.R
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.speedUnit
import app.organicmaps.next.ui.speedValue
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.routing.CarDirection
import app.organicmaps.sdk.routing.RoutingInfo

/** Turn-by-turn guidance drawn over the moving map. */
@Composable
fun BoxScope.NavigationOverlay(model: RouteModel) {
    val info = model.info
    Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (info != null) {
            TurnCard(info, pedestrian = model.router != app.organicmaps.sdk.Router.Vehicle)
            AnimatedVisibility(
                visible = info.hasNextNextTurn(),
                enter = expandVertically(Motion.standard()) + fadeIn(Motion.standard()),
                exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
            ) {
                ThenPill(info)
            }
        }
    }

    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.padding(start = 16.dp, bottom = 12.dp),
        ) {
            val limit = info?.speedLimitMps ?: 0.0
            if (limit > 0) SpeedLimit(speedValue(limit))
            if (model.speed >=
                0
            ) {
                CurrentSpeed(speedValue(model.speed.toDouble()), over = limit > 0 && model.speed > limit + 0.5)
            }
        }
        EtaBar(info, onEnd = model::cancel)
    }
}

@Composable
private fun TurnCard(info: RoutingInfo, pedestrian: Boolean) {
    val context = LocalContext.current
    val turnRes =
        if (pedestrian) {
            info.pedestrianDirection?.turnRes ?: CarDirection.GoStraight.turnRes
        } else {
            (info.carDirection ?: CarDirection.GoStraight).getTurnRes(info.exitNum)
        }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            AnimatedContent(
                targetState = turnRes,
                transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
                label = "turn",
            ) { res ->
                Icon(painterResource(res), null, Modifier.size(56.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(
                    info.distToTurn?.toString(context).orEmpty(),
                    style = MaterialTheme.typography.headlineLarge,
                )
                if (!info.nextStreet.isNullOrBlank()) {
                    Text(
                        info.nextStreet,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThenPill(info: RoutingInfo) {
    val next = info.nextCarDirection ?: return
    Surface(
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(start = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.nav_then), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(next.turnRes), null, Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SpeedLimit(value: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
        Modifier
            .size(60.dp)
            .background(Color.White, CircleShape)
            .border(6.dp, Color(0xFFC8362B), CircleShape),
    ) {
        Text(value.toString(), color = Color(0xFF1B1B1B), fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CurrentSpeed(value: Int, over: Boolean) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (over) colors.errorContainer else colors.surfaceContainerLowest,
        contentColor = if (over) colors.onErrorContainer else colors.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge)
            Text(speedUnit(context), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun EtaBar(info: RoutingInfo?, onEnd: () -> Unit) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            val progress by animateFloatAsState(
                ((info?.completionPercent ?: 0.0) / 100.0).toFloat(),
                Motion.standard(),
                label = "eta",
            )
            LinearProgressIndicator(
                progress = { progress },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
                gapSize = 0.dp,
                modifier = Modifier.fillMaxWidth().height(3.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    val seconds = info?.totalTimeInSeconds ?: 0
                    Text(
                        if (info != null) formatDuration(context, seconds) else "—",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (info != null) {
                        Text(
                            listOfNotNull(
                                info.distToTarget?.takeIf { it.isValid }?.toString(context),
                                stringResource(R.string.route_arrive, formatArrival(context, seconds)),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = onEnd,
                    colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.height(48.dp),
                ) { Text(stringResource(R.string.nav_end), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}
