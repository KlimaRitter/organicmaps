package app.organicmaps.next.downloads

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.map.MapSurface
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.downloader.CountryItem
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

private val kGap = 216.dp
private val kGapColor = Color(0xFF0D0C0A)

/**
 * The map tears open along its middle to ask how a region is loaded: "Download" on the upper half, "Borrow" on the
 * lower one. The halves are a still picture of the map, so the real map stays untouched underneath.
 */
@Composable
fun MapTear(model: DownloadsModel) {
    val region = model.choosing
    var shown by remember { mutableStateOf<CountryItem?>(null) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val open = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(region) {
        if (region == null) return@LaunchedEffect
        picture = suspendCancellableCoroutine { result -> MapSurface.snapshot { result.resume(it?.asImageBitmap()) } }
        shown = region
        open.snapTo(0f)
        open.animateTo(1f, tween(durationMillis = 450, easing = Motion.Emphasized))
    }

    fun close(then: (() -> Unit)? = null) = scope.launch {
        open.animateTo(0f, tween(durationMillis = 300, easing = Motion.Emphasized))
        shown = null
        picture = null
        model.closeChoice()
        then?.invoke()
    }

    val item = shown ?: return
    BackHandler { close() }
    val density = LocalDensity.current
    var boxHeight by remember { mutableStateOf(0) }
    val gap = kGap * open.value
    val gapPx = with(density) { gap.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxHeight = it.height }
            .pointerInput(Unit) { detectTapGestures { close() } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val mid = size.height / 2
            drawRect(kGapColor, topLeft = Offset(0f, mid - gapPx / 2), size = Size(size.width, gapPx))
            picture?.let { image ->
                val srcHalf = image.height / 2
                val dstHalf = mid.roundToInt()
                drawImage(
                    image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, srcHalf),
                    dstOffset = IntOffset(0, (-gapPx / 2).roundToInt()),
                    dstSize = IntSize(size.width.roundToInt(), dstHalf),
                )
                drawImage(
                    image,
                    srcOffset = IntOffset(0, srcHalf),
                    srcSize = IntSize(image.width, image.height - srcHalf),
                    dstOffset = IntOffset(0, (mid + gapPx / 2).roundToInt()),
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt() - dstHalf),
                )
            }
            // Soft shade inside the tear, so the halves read as lifted paper.
            val shade = 28.dp.toPx() * open.value
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent),
                    mid - gapPx / 2,
                    mid - gapPx / 2 + shade,
                ),
                topLeft = Offset(0f, mid - gapPx / 2),
                size = Size(size.width, shade),
            )
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                    mid + gapPx / 2 - shade,
                    mid + gapPx / 2,
                ),
                topLeft = Offset(0f, mid + gapPx / 2 - shade),
                size = Size(size.width, shade),
            )
        }
        val top = with(density) { (boxHeight / 2f - gapPx / 2).toDp() }
        Box(
            Modifier.fillMaxWidth().offset(y = top).height(gap).clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            TearChoices(
                item,
                onKeep = { close { model.download(item.id) } },
                onBorrow = { close { model.borrow(item.id) } },
                modifier = Modifier.wrapContentHeight(unbounded = true).alpha(open.value),
            )
        }
    }
}

@Composable
private fun TearChoices(item: CountryItem, onKeep: () -> Unit, onBorrow: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val size = Formatter.formatShortFileSize(context, item.size)
    Column(
        modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            item.name,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
        )
        TearButton(
            icon = Icons.Outlined.Download,
            title = stringResource(R.string.downloads_download),
            body = stringResource(R.string.downloads_keep_body, size),
            container = MaterialTheme.colorScheme.primaryContainer,
            content = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onKeep,
        )
        TearButton(
            icon = Icons.Outlined.HourglassTop,
            title = stringResource(R.string.downloads_borrow),
            body = stringResource(R.string.downloads_borrow_body, MapLeases.LEASE_DAYS.toInt()),
            container = MaterialTheme.colorScheme.tertiaryContainer,
            content = MaterialTheme.colorScheme.onTertiaryContainer,
            onClick = onBorrow,
        )
    }
}

@Composable
private fun TearButton(
    icon: ImageVector,
    title: String,
    body: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth().height(72.dp),
    ) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
            }
        }
    }
}

/**
 * After the choice the map closes again and its seam carries the download: a thin line across the middle that fills
 * from left to right, green for kept maps and terracotta for borrowed ones.
 */
@Composable
fun DownloadSeam(model: DownloadsModel) {
    val id = model.seam ?: return
    val item = remember(id, model.version) { CountryItem.fill(id) }
    val borrowed = model.leases.isLeased(id)
    val color = if (borrowed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val onColor = if (borrowed) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary
    val done = item.status == CountryItem.STATUS_DONE || item.status == CountryItem.STATUS_UPDATABLE
    val target = if (done) 1f else model.progress[id] ?: 0f
    val progress by animateFloatAsState(target, Motion.standard(), label = "seam")
    val fade = remember(id) { Animatable(0f) }

    LaunchedEffect(id) { fade.animateTo(1f, Motion.standard()) }
    LaunchedEffect(id, item.status) {
        when {
            done -> {
                delay(2600)
                fade.animateTo(0f, tween(durationMillis = 400))
                model.clearSeam()
            }

            // Cancelled or failed: the prompt on top takes over.
            item.status == CountryItem.STATUS_DOWNLOADABLE || item.status == CountryItem.STATUS_FAILED -> {
                model.clearSeam()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().alpha(fade.value)) {
        val width = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2
            drawLine(color.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 4.dp.toPx())
            val end = size.width * progress
            drawLine(color.copy(alpha = 0.3f), Offset(0f, y), Offset(end, y), 12.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(0f, y), Offset(end, y), 4.dp.toPx(), StrokeCap.Round)
        }
        val label =
            if (done) {
                if (borrowed) {
                    stringResource(R.string.downloads_seam_borrowed, item.name, MapLeases.LEASE_DAYS.toInt())
                } else {
                    stringResource(R.string.downloads_seam_done, item.name)
                }
            } else {
                "${(progress * 100).roundToInt()} %"
            }
        SeamChip(
            label = label,
            done = done,
            container = color,
            content = onColor,
            modifier =
                if (done) {
                    Modifier.align(Alignment.Center)
                } else {
                    // The percentage rides on the head of the line.
                    Modifier.align(Alignment.CenterStart).offset(
                        x = (width * progress - 28.dp).coerceIn(
                            12.dp,
                            width - 68.dp,
                        ),
                        y = (-22).dp,
                    )
                },
        )
    }
}

@Composable
private fun SeamChip(label: String, done: Boolean, container: Color, content: Color, modifier: Modifier) {
    val height: Dp = if (done) 36.dp else 26.dp
    Row(
        modifier
            .height(height)
            .background(container, MaterialTheme.shapes.extraLarge)
            .padding(horizontal = if (done) 16.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = content)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            label,
            style = if (done) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            color = content,
        )
    }
}
