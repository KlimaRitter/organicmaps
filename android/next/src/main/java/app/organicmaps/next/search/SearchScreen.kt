package app.organicmaps.next.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.search.SearchResult

/** Full-screen search: categories and recents when empty, live results while typing. */
@Composable
fun SearchScreen(model: SearchModel, autoFocus: Boolean, onClose: () -> Unit, onShowOnMap: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(autoFocus) { if (autoFocus) focus.requestFocus() }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().imePadding()) {
            SearchField(
                query = model.query,
                onQuery = { model.search(it) },
                onBack = onClose,
                onSubmit = { keyboard?.hide() },
                modifier = Modifier.focusRequester(focus),
            )
            Box(Modifier.height(3.dp).fillMaxWidth()) {
                androidx.compose.animation.AnimatedVisibility(
                    model.searching,
                    enter = fadeIn(Motion.standard()),
                    exit = fadeOut(Motion.exit()),
                ) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                }
            }
            if (model.query.isBlank()) {
                EmptyQueryContent(model, onCategory = { query -> model.search(query, isCategory = true) })
            } else {
                ResultsContent(model, onShowOnMap = onShowOnMap, onHit = {
                    model.show(it)
                    onClose()
                })
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
        Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.search_back))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    stringResource(R.string.search_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = modifier.fillMaxWidth(),
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            query.isNotEmpty(),
            enter = fadeIn(Motion.press()),
            exit = fadeOut(Motion.press()),
        ) {
            IconButton(onClick = { onQuery("") }) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.search_clear))
            }
        }
    }
}

@Composable
private fun EmptyQueryContent(model: SearchModel, onCategory: (String) -> Unit) {
    val context = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item { SectionTitle(stringResource(R.string.search_categories)) }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Categories.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { category ->
                            CategoryTile(category, Modifier.weight(1f)) {
                                onCategory(context.getString(category.query))
                            }
                        }
                    }
                }
            }
        }
        if (model.recents.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.search_recent)) }
            items(model.recents) { recent ->
                ListRow(
                    icon = { Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    title = recent,
                    onClick = { model.search(recent) },
                )
            }
        }
    }
}

@Composable
private fun CategoryTile(category: Category, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.press(), label = "tile")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
        modifier
            .scale(scale)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(vertical = 14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                category.icon,
                null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(category.label),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ResultsContent(model: SearchModel, onShowOnMap: () -> Unit, onHit: (Hit) -> Unit) {
    val hits = model.visibleHits
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) {
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                item {
                    FilterChip(
                        selected = model.openNowOnly,
                        onClick = { model.openNowOnly = !model.openNowOnly },
                        label = { Text(stringResource(R.string.search_open_now)) },
                    )
                }
                item {
                    AssistChip(
                        onClick = onShowOnMap,
                        enabled = model.hits.isNotEmpty(),
                        label = { Text(stringResource(R.string.search_show_on_map)) },
                        leadingIcon = { Icon(Icons.Outlined.Map, null, Modifier.size(18.dp)) },
                    )
                }
            }
        }
        if (hits.isEmpty() && !model.searching) {
            item { NothingFound() }
        } else if (hits.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.search_results_nearby)) }
        }
        items(hits, key = { it.index }) { hit -> ResultRow(hit) { onHit(hit) } }
    }
}

@Composable
private fun ResultRow(hit: Hit, onClick: () -> Unit) {
    val context = LocalContext.current
    val description = hit.result.description
    val distance = description?.distance?.takeIf { it.isValid }?.toString(context)
    ListRow(
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(
                    40.dp,
                ).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Icon(
                    Icons.Outlined.Place,
                    null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        title = hit.result.getTitle(context),
        subtitle = { ResultSubtitle(hit.result) },
        trailing = distance,
        onClick = onClick,
    )
}

@Composable
private fun ResultSubtitle(result: SearchResult) {
    val description = result.description ?: return
    val parts = listOfNotNull(description.localizedFeatureType.takeIf { it.isNotBlank() })
    val status =
        when (description.openNow) {
            SearchResult.OPEN_NOW_YES ->
                if (description.minutesUntilClosed in 1..59) {
                    stringResource(R.string.search_closes_in, description.minutesUntilClosed)
                } else {
                    stringResource(R.string.search_open)
                }
            SearchResult.OPEN_NOW_NO ->
                if (description.minutesUntilOpen in 1..59) {
                    stringResource(R.string.search_opens_in, description.minutesUntilOpen)
                } else {
                    stringResource(R.string.search_closed)
                }
            else -> null
        }
    val statusColor =
        if (description.openNow ==
            SearchResult.OPEN_NOW_YES
        ) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        }
    Row {
        val secondary = (
            parts + listOfNotNull(
                description.region.takeIf {
                    status == null && it.isNotBlank()
                },
            )
            ).joinToString(" · ")
        if (secondary.isNotEmpty()) {
            Text(
                secondary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (status != null) {
            if (secondary.isNotEmpty()) {
                Text(
                    " · ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = statusColor, maxLines = 1)
        }
    }
}

@Composable
private fun NothingFound() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp),
    ) {
        Icon(Icons.Outlined.SearchOff, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.search_nothing_found), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.search_nothing_found_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
    )
}

@Composable
internal fun ListRow(
    icon: @Composable () -> Unit,
    title: String,
    onClick: () -> Unit,
    subtitle: (@Composable () -> Unit)? = null,
    trailing: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(
            min = 64.dp,
        ).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        icon()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.invoke()
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(
        Modifier.padding(start = 76.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}
