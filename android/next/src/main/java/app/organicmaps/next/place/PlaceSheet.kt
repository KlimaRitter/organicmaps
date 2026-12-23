package app.organicmaps.next.place

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.pressScale
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.bookmarks.data.Metadata.MetadataType
import app.organicmaps.sdk.location.LocationHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The place card. It rises over the map, follows the finger and dismisses with a downward fling.
 */
@Composable
fun PlaceSheet(
    place: MapObject,
    location: LocationHelper,
    onClose: () -> Unit,
    onRoute: () -> Unit,
    onToggleSaved: () -> Unit,
    onEdit: () -> Unit,
    weatherEnabled: Boolean,
    onEnableWeather: () -> Unit,
    onAddStop: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val dismissPx = with(density) { 120.dp.toPx() }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
        modifier =
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, drag.value.roundToInt()) }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                },
                onDragStopped = { velocity ->
                    if (drag.value > dismissPx || velocity > 2500f) {
                        onClose()
                    } else {
                        drag.animateTo(0f, Motion.sheet())
                    }
                },
            ),
    ) {
        Column(Modifier.navigationBarsPadding().heightIn(max = maxHeight)) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 32.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
            AnimatedContent(
                targetState = place,
                transitionSpec = { fadeIn(Motion.standard()) togetherWith fadeOut(Motion.exit()) },
                contentKey = { "${it.lat},${it.lon},${it.title}" },
                label = "place",
            ) { shown ->
                PlaceContent(
                    shown,
                    location,
                    onClose,
                    onRoute,
                    onToggleSaved,
                    onEdit,
                    weatherEnabled,
                    onEnableWeather,
                    onAddStop,
                )
            }
        }
    }
}

@Composable
private fun PlaceContent(
    place: MapObject,
    location: LocationHelper,
    onClose: () -> Unit,
    onRoute: () -> Unit,
    onToggleSaved: () -> Unit,
    onEdit: () -> Unit,
    weatherEnabled: Boolean,
    onEnableWeather: () -> Unit,
    onAddStop: (() -> Unit)?,
) {
    val context = LocalContext.current
    val title = place.title.ifBlank { place.subtitle }.ifBlank { stringResource(R.string.place_dropped_pin) }
    val distance =
        location.savedLocation?.let {
            Framework
                .nativeGetDistanceAndAzimuthFromLatLon(place.lat, place.lon, it.latitude, it.longitude, 0.0)
                .distance
                .takeIf { d -> d.isValid }
                ?.toString(context)
        }
    val subtitle = listOfNotNull(place.subtitle.takeIf { it.isNotBlank() && it != title }, distance).joinToString(" · ")

    Column(Modifier.verticalScroll(rememberScrollState()).animateContentSize(Motion.standard())) {
        Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 4.dp)) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = onClose,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            ) {
                Icon(Icons.Outlined.Close, stringResource(R.string.close))
            }
        }

        PlaceWeatherRow(
            place.lat,
            place.lon,
            weatherEnabled,
            onEnableWeather,
            Modifier.padding(top = 12.dp, start = if (weatherEnabled) 0.dp else 12.dp),
        )

        val phone = place.getMetadata(MetadataType.FMD_PHONE_NUMBER).split(';').first().trim()
        val website = place.getWebsiteUrl(false, MetadataType.FMD_WEBSITE)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            // While a route is planned, a place joins it as a stop or becomes its new destination.
            if (onAddStop != null && !place.isMyPosition) {
                val interaction = remember { MutableInteractionSource() }
                Button(
                    onClick = onAddStop,
                    interactionSource = interaction,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(44.dp).scale(pressScale(interaction)),
                ) {
                    Icon(Icons.Outlined.AddLocationAlt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.route_add_as_stop))
                }
                ActionButton(Icons.Outlined.Flag, stringResource(R.string.route_set_destination), onClick = onRoute)
            } else if (!place.isMyPosition) {
                val interaction = remember { MutableInteractionSource() }
                Button(
                    onClick = onRoute,
                    interactionSource = interaction,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(44.dp).scale(pressScale(interaction)),
                ) {
                    Icon(Icons.Outlined.Directions, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.place_route))
                }
            }
            ActionButton(
                icon = if (place.isBookmark) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                label = stringResource(if (place.isBookmark) R.string.place_saved else R.string.place_save),
                onClick = onToggleSaved,
            )
            if (place.isBookmark) {
                ActionButton(
                    Icons.Outlined.Edit,
                    stringResource(R.string.edit_place),
                    onClick = onEdit,
                )
            }
            ActionButton(Icons.Outlined.Share, stringResource(R.string.place_share)) {
                val data = Framework.nativeGetShareData()
                val send =
                    Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, data.mSubjectBasis)
                        .putExtra(Intent.EXTRA_TEXT, data.mText)
                context.startActivity(Intent.createChooser(send, null))
            }
            if (phone.isNotEmpty()) {
                ActionButton(Icons.Outlined.Call, stringResource(R.string.place_call)) {
                    context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri()))
                }
            }
            if (website.isNotEmpty()) {
                ActionButton(Icons.Outlined.Language, stringResource(R.string.place_website)) {
                    openUrl(context, website)
                }
            }
        }

        InfoCard(place, phone, website)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors =
        ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.height(44.dp).scale(pressScale(interaction)),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun InfoCard(place: MapObject, phone: String, website: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val hoursRaw = place.getMetadata(MetadataType.FMD_OPEN_HOURS)
    val hours =
        remember(hoursRaw) {
            parseOpeningHours(
                hoursRaw,
                allDay = context.getString(R.string.place_hours_all_day),
                closed = context.getString(R.string.search_closed),
                everyDay = context.getString(R.string.place_hours_every_day),
            )
        }
    val cuisine = place.getMetadata(MetadataType.FMD_CUISINE)
    val wifi = place.getMetadata(MetadataType.FMD_INTERNET)
    val coordinates = Framework.nativeFormatLatLon(place.lat, place.lon, Framework.COORDINATES_FORMAT_DECIMAL)

    val rows = mutableListOf<@Composable () -> Unit>()
    if (hours != null) {
        rows += { HoursRows(hours) }
    } else if (hoursRaw.isNotBlank()) {
        rows += { InfoRow(Icons.Outlined.Schedule, hoursRaw) }
    }
    if (place.address.isNotBlank()) rows += { InfoRow(Icons.Outlined.Place, place.address) }
    if (phone.isNotEmpty()) {
        rows += {
            InfoRow(Icons.Outlined.Call, phone) {
                context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$phone".toUri()))
            }
        }
    }
    if (website.isNotEmpty()) {
        rows +=
            {
                InfoRow(Icons.Outlined.Language, place.getWebsiteUrl(true, MetadataType.FMD_WEBSITE)) {
                    openUrl(context, website)
                }
            }
    }
    if (cuisine.isNotBlank()) {
        rows +=
            { InfoRow(Icons.Outlined.Restaurant, cuisine.replace(";", " · ").replace('_', ' ')) }
    }
    if (wifi.isNotBlank() && wifi != "no") rows += { InfoRow(Icons.Outlined.Wifi, stringResource(R.string.place_wifi)) }
    if (coordinates != null) {
        rows += {
            InfoRow(Icons.Outlined.MyLocation, coordinates) {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, coordinates))) }
            }
        }
    }
    if (rows.isEmpty()) return

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
    ) {
        Column {
            rows.forEachIndexed { i, row ->
                if (i >
                    0
                ) {
                    HorizontalDivider(
                        Modifier.padding(start = 56.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
                row()
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun HoursRows(rows: List<HoursRow>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val today = rows.firstOrNull { it.isToday }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = rows.size > 1) { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .animateContentSize(Motion.standard()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Schedule,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(18.dp))
            Text(
                if (today != null) {
                    stringResource(R.string.place_hours_today, today.hours)
                } else {
                    stringResource(R.string.place_hours_closed_today)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (rows.size > 1) {
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (expanded || rows.size == 1 && today == null) {
            rows.forEach { row ->
                Row(Modifier.padding(start = 40.dp, top = 8.dp)) {
                    Text(
                        row.days,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(120.dp),
                    )
                    Text(row.hours, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    val uri = if (url.startsWith("http")) url.toUri() else "https://$url".toUri()
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
