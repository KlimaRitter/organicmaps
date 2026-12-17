package app.organicmaps.next.route

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.pressScale
import app.organicmaps.next.ui.formatArrival
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.speedUnit
import app.organicmaps.next.ui.speedValue
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.routing.CarDirection
import app.organicmaps.sdk.routing.LaneInfo
import app.organicmaps.sdk.routing.LaneWay
import app.organicmaps.sdk.routing.RouteAltitudeData
import app.organicmaps.sdk.routing.RoutingInfo
import app.organicmaps.sdk.routing.TransitRouteInfo
import kotlin.math.roundToInt

/**
 * Turn-by-turn guidance over the moving map: the next manoeuvre on top, speed and arrival at the bottom, and a
 * way back to following once the user has panned away.
 */
@Composable
fun BoxScope.NavigationOverlay(
    model: RouteModel,
    following: Boolean,
    onRecenter: () -> Unit,
    headingFromCompass: Boolean,
    onHeadingChange: (Boolean) -> Unit,
    onCovered: (Int) -> Unit = {},
) {
    val info = model.info
    val pedestrian = model.router != Router.Vehicle
    var details by remember { mutableStateOf<NavDetail?>(null) }
    details?.let { NavDetailsSheet(model, it, onDismiss = { details = null }) }

    AnimatedVisibility(
        visible = info != null,
        enter = slideInVertically(Motion.sheet()) { -it } + fadeIn(Motion.standard()),
        exit = fadeOut(Motion.exit()),
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        info?.let { TurnCard(it, pedestrian) }
    }

    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            val limit = info?.speedLimitMps ?: 0.0
            SpeedCluster(
                speed = model.speed,
                limit = limit,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp),
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = !following,
                enter = scaleIn(Motion.sheet(), initialScale = 0.8f) + fadeIn(Motion.standard()),
                exit = scaleOut(Motion.exit(), targetScale = 0.8f) + fadeOut(Motion.exit()),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RecenterPill(onRecenter)
            }
            HeadingToggle(
                fromCompass = headingFromCompass,
                onChange = onHeadingChange,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
        // Reports how much of the screen bottom the card covers, so the position arrow stays above it.
        Box(
            Modifier.onGloballyPositioned {
                val root = it.findRootCoordinates().size.height
                onCovered((root - it.positionInRoot().y).toInt())
            },
        ) {
            ArrivalCard(
                info,
                model.demo,
                model.altitude,
                model.transit,
                model.weather as? RouteWeather.Ready,
                pedestrian,
                onEnd = model::cancel,
                onOpen = { details = it },
            )
        }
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
    val lanes = if (pedestrian) emptyList() else info.lanes?.toList().orEmpty()
    val then = info.nextCarDirection?.takeIf { !pedestrian && info.hasNextNextTurn() }
    val thenStreet = info.nextNextStreet?.takeIf { it.isNotBlank() && it != info.nextStreet }
    val tint = MaterialTheme.colorScheme.onPrimary

    if (pedestrian) {
        // Still: on foot one quiet pill carries the manoeuvre, not a dashboard banner.
        val distance = info.distToTurn
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            ) {
                Icon(painterResource(turnRes), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                val street = info.nextStreet.orEmpty()
                Text(
                    listOfNotNull(
                        distance?.takeIf { it.isValid }?.let { it.mDistanceStr + " " + it.getUnitsStr(context) },
                        street.ifBlank { null },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primary,
        contentColor = tint,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 14.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
            ) {
                // The manoeuvre sits on a soft tile so it reads as the card's anchor.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(76.dp).background(tint.copy(alpha = 0.12f), RoundedCornerShape(22.dp)),
                ) {
                    AnimatedContent(
                        targetState = turnRes,
                        transitionSpec = {
                            (scaleIn(Motion.sheet(), initialScale = 0.7f) + fadeIn(Motion.standard())) togetherWith
                                fadeOut(Motion.exit())
                        },
                        label = "turn",
                    ) { res ->
                        Icon(painterResource(res), null, Modifier.size(54.dp))
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    val distance = info.distToTurn
                    if (distance != null && distance.isValid) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                distance.mDistanceStr,
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 40.sp,
                                    lineHeight = 44.sp,
                                ),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                distance.getUnitsStr(context),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(bottom = 5.dp).alpha(0.8f),
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = info.nextStreet.orEmpty(),
                        transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
                        label = "street",
                    ) { street ->
                        if (street.isNotBlank()) {
                            Text(
                                street,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = lanes.isNotEmpty() || then != null || thenStreet != null,
                enter = expandVertically(Motion.standard()) + fadeIn(Motion.standard()),
                exit = shrinkVertically(Motion.exit()) + fadeOut(Motion.exit()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.14f))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    if (lanes.isNotEmpty()) {
                        Lanes(lanes, Modifier.weight(1f))
                    } else if (thenStreet == null) {
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        stringResource(R.string.nav_then),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.alpha(0.8f),
                    )
                    then?.let {
                        Spacer(Modifier.width(6.dp))
                        Icon(painterResource(it.turnRes), null, Modifier.size(22.dp))
                    }
                    if (lanes.isEmpty() && thenStreet != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            thenStreet,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** Recommended lanes are drawn solid, the others faded, like road markings seen through a windscreen. */
@Composable
private fun Lanes(lanes: List<LaneInfo>, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = modifier) {
        lanes.forEach { lane ->
            val active = lane.mActiveLaneWay != LaneWay.None
            val way = if (active) lane.mActiveLaneWay else lane.mLaneWays.firstOrNull() ?: LaneWay.Through
            Icon(painterResource(way.mTurnRes), null, Modifier.size(28.dp).alpha(if (active) 1f else 0.35f))
        }
    }
}

/** Current speed with the limit sign tucked onto its corner, as on a dashboard. */
@Composable
private fun SpeedCluster(speed: Float, limit: Double, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val over = limit > 0 && speed > limit + 0.5
    Box(modifier) {
        AnimatedVisibility(speed >= 0, enter = fadeIn(Motion.standard()), exit = fadeOut(Motion.exit())) {
            Surface(
                shape = CircleShape,
                color = if (over) colors.errorContainer else colors.surfaceContainerLowest,
                contentColor = if (over) colors.onErrorContainer else colors.onSurface,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(top = if (limit > 0) 18.dp else 0.dp, end = if (limit > 0) 18.dp else 0.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.size(68.dp),
                ) {
                    Text(
                        speedValue(speed.coerceAtLeast(0f).toDouble()).toString(),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 26.sp),
                    )
                    Text(
                        speedUnit(context),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.alpha(0.7f),
                    )
                }
            }
        }
        if (limit > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp)
                    .size(44.dp)
                    .background(Color.White, CircleShape)
                    .border(5.dp, Color(0xFFC8362B), CircleShape),
            ) {
                Text(
                    speedValue(limit).toString(),
                    color = Color(0xFF1B1B1B),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Two-way switch for how the map turns: along the route, or with the phone like a compass. */
@Composable
private fun HeadingToggle(fromCompass: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.surfaceContainerLowest,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HeadingOption(Icons.Outlined.Navigation, R.string.nav_heading_route, !fromCompass) { onChange(false) }
            HeadingOption(Icons.Outlined.Explore, R.string.nav_heading_compass, fromCompass) { onChange(true) }
        }
    }
}

@Composable
private fun HeadingOption(icon: ImageVector, @StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        if (selected) colors.primaryContainer else Color.Transparent,
        Motion.standard(),
        label = "heading",
    )
    val content by animateColorAsState(
        if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        Motion.standard(),
        label = "headingIcon",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .pressed(interaction)
            .background(container, CircleShape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
                interactionSource = interaction,
                indication = ripple(bounded = false, radius = 22.dp),
            ),
    ) {
        Icon(icon, stringResource(label), Modifier.size(22.dp), tint = content)
    }
}

@Composable
private fun RecenterPill(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        contentColor = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp,
        interactionSource = interaction,
        modifier = Modifier.pressed(interaction),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Icon(Icons.Outlined.Navigation, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.nav_recenter), style = MaterialTheme.typography.titleSmall)
        }
    }
}

/**
 * Arrival time leads, because it's what people glance for; time, distance and the weather now follow. On foot or
 * by bike the elevation profile doubles as progress, with a word on the next climb.
 */
@Composable
private fun ArrivalCard(
    info: RoutingInfo?,
    demo: Boolean,
    altitude: RouteAltitudeData?,
    transit: TransitRouteInfo?,
    weather: RouteWeather.Ready?,
    pedestrian: Boolean,
    onEnd: () -> Unit,
    onOpen: (NavDetail) -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainerLowest,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 14.dp)) {
            // The handle says the card opens up; a tap anywhere but the controls shows the trip in full.
            Box(
                Modifier
                    .padding(end = 8.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 32.dp, height = 4.dp)
                    .background(colors.outlineVariant, CircleShape),
            )
            Spacer(Modifier.height(8.dp))
            if (pedestrian) {
                // Still: one quiet line, everything else stays in the details sheet.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val seconds = info?.totalTimeInSeconds ?: 0
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClickLabel = stringResource(R.string.nav_details_route)) {
                                onOpen(NavDetail.Route)
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (info != null) formatArrival(context, seconds) else "—",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.primary,
                            )
                            if (info != null) {
                                Text(formatDuration(context, seconds), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                info.distToTarget?.takeIf { it.isValid }?.let {
                                    Text(it.toString(context), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                                weather?.at(System.currentTimeMillis())?.let {
                                    Text("${it.temperature.roundToInt()}°", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    val interaction = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = onEnd,
                        interactionSource = interaction,
                        colors =
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ),
                        modifier = Modifier.size(40.dp).pressed(interaction),
                    ) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.nav_end))
                    }
                }
            } else {
            Row(verticalAlignment = Alignment.Top) {
                val seconds = info?.totalTimeInSeconds ?: 0
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClickLabel = stringResource(R.string.nav_details_route)) {
                            onOpen(NavDetail.Route)
                        },
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            if (info != null) formatArrival(context, seconds) else "—",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.nav_arrival),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    if (info != null) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (demo) InfoChip(stringResource(R.string.route_demo), Icons.Outlined.PlayCircle)
                            InfoChip(formatDuration(context, seconds)) { onOpen(NavDetail.Route) }
                            info.distToTarget?.takeIf { it.isValid }?.let {
                                InfoChip(it.toString(context)) { onOpen(NavDetail.Route) }
                            }
                            weather?.at(System.currentTimeMillis())?.let {
                                InfoChip("${it.temperature.roundToInt()}°", weatherIcon(it)) {
                                    onOpen(NavDetail.Weather)
                                }
                            }
                        }
                    }
                }
                val interaction = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = onEnd,
                    interactionSource = interaction,
                    colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                    ),
                    modifier = Modifier.size(52.dp).pressed(interaction),
                ) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.nav_end))
                }
            }
            }
            val completion = ((info?.completionPercent ?: 0.0) / 100.0).toFloat()
            if (transit != null && info != null && !pedestrian) {
                val elapsed = (transit.totalTime - info.totalTimeInSeconds).coerceAtLeast(0)
                currentLeg(transit, elapsed)?.let { (leg, next) ->
                    Spacer(Modifier.height(12.dp))
                    TransitNowRow(leg, next, Modifier.padding(end = 8.dp))
                }
            }
            if (altitude != null && altitude.size > 1) {
                val traveled = altitude.getDistance(altitude.size - 1) * completion
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = stringResource(R.string.nav_details_elevation)) {
                            onOpen(NavDetail.Elevation)
                        },
                ) {
                    ElevationProfile(
                        altitude,
                        height = 64.dp,
                        progressM = traveled,
                        interactive = false,
                        labels = false,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "↑ " + formatAltitude(remainingAscent(altitude, traveled)),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primary,
                        )
                        Text(
                            stringResource(R.string.nav_climb_left),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                nextClimb(altitude, traveled)?.let { climb ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (climb.inM < 30) {
                            stringResource(R.string.nav_climb_now, formatAltitude(climb.riseM), climb.maxGrade)
                        } else {
                            stringResource(
                                R.string.nav_climb_ahead,
                                formatLength(climb.inM, context),
                                formatAltitude(climb.riseM),
                                climb.maxGrade,
                            )
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onTertiaryContainer,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpen(NavDetail.Elevation) }
                            .background(colors.tertiaryContainer)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            } else {
                val progress by animateFloatAsState(completion, Motion.standard(), label = "eta")
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    trackColor = colors.surfaceContainerHighest,
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(4.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoChip(text: String, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .let { if (onClick != null) it.pressed(interaction) else it }
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .let { if (onClick != null) it.clickable(interaction, LocalIndication.current, onClick = onClick) else it }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        icon?.let {
            Icon(it, null, Modifier.size(15.dp), tint = colors.primary)
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun Modifier.pressed(interaction: MutableInteractionSource): Modifier {
    val scale = pressScale(interaction)
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
