package app.organicmaps.next.route

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.pressScale
import app.organicmaps.next.ui.formatDuration
import app.organicmaps.next.ui.theme.Motion

/** The slate the map draws routes in that are offered but not chosen, so card and line read as one. */
private val AlternativeLight = Color(0xFF73828F)
private val AlternativeDark = Color(0xFF94A3B0)

/**
 * The routes on offer side by side, each with the colour its line has on the map. Tapping one makes it the route;
 * the map follows, and the plan below shows that route's details.
 */
@Composable
fun RouteVariants(model: RouteModel, modifier: Modifier = Modifier) {
    val variants = model.variants
    if (variants.size < 2) return
    val fastest = variants.minBy { it.seconds }
    val shortest = variants.minBy { it.meters }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        variants.forEach { variant ->
            val tag = when {
                variant == fastest -> stringResource(R.string.route_variant_fastest)
                variant == shortest -> stringResource(R.string.route_variant_shortest)
                else -> {
                    val slower = formatDuration(LocalContext.current, variant.seconds - fastest.seconds)
                    stringResource(R.string.route_variant_slower, slower)
                }
            }
            VariantCard(variant, tag, { model.selectVariant(variant) })
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.VariantCard(
    variant: RouteVariant,
    tag: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val line = if (variant.active) {
        colors.primary
    } else if (dark) {
        AlternativeDark
    } else {
        AlternativeLight
    }
    val background by animateColorAsState(
        if (variant.active) colors.primaryContainer else colors.surfaceContainer,
        Motion.standard(),
        label = "variantBg",
    )
    val border by animateColorAsState(
        if (variant.active) colors.primary else Color.Transparent,
        Motion.standard(),
        label = "variantBorder",
    )
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .weight(1f)
            .scale(pressScale(interaction))
            .clip(shape)
            .background(background)
            .border(2.dp, border, shape)
            .selectable(
                variant.active,
                interaction,
                LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 22.dp, height = 5.dp).background(line, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                tag,
                style = MaterialTheme.typography.labelMedium,
                color = if (variant.active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            formatDuration(context, variant.seconds),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (variant.active) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 1,
        )
        Text(
            formatLength(variant.meters, context),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
