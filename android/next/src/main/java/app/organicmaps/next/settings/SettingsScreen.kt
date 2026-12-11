package app.organicmaps.next.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.BuildConfig
import app.organicmaps.next.R
import app.organicmaps.next.ui.components.Page
import app.organicmaps.next.ui.components.SectionTitle
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.routing.RoutingOptions
import app.organicmaps.sdk.settings.RoadType
import app.organicmaps.sdk.settings.UnitLocale
import app.organicmaps.sdk.sound.TtsPlayer

@Composable
fun SettingsPage(prefs: Prefs, onBack: () -> Unit, onDownloads: () -> Unit) {
    Page(title = stringResource(R.string.settings_title), onBack = onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable(
                        onClick = onDownloads,
                    ).padding(horizontal = 16.dp, vertical = 18.dp),
                ) {
                    Icon(Icons.Outlined.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_downloads_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionTitle(stringResource(R.string.settings_maps))
            Card {
                Toggle(
                    stringResource(R.string.settings_auto_download),
                    stringResource(R.string.settings_auto_download_body),
                    prefs.autoDownload,
                    prefs::updateAutoDownload,
                )
                if (prefs.autoDownload) {
                    Toggle(
                        stringResource(R.string.settings_auto_download_mobile),
                        stringResource(R.string.settings_auto_download_mobile_body),
                        prefs.autoDownloadMobile,
                        prefs::updateAutoDownloadMobile,
                    )
                }
            }

            SectionTitle(stringResource(R.string.settings_appearance))
            Card {
                Choice(
                    label = stringResource(R.string.settings_theme),
                    options = listOf(
                        R.string.settings_theme_system,
                        R.string.settings_theme_light,
                        R.string.settings_theme_dark,
                    ),
                    selected = prefs.theme.ordinal,
                    onSelect = { prefs.updateTheme(ThemeMode.entries[it]) },
                )
                var units by remember { mutableIntStateOf(UnitLocale.getUnits()) }
                Choice(
                    label = stringResource(R.string.settings_units),
                    options = listOf(R.string.settings_units_metric, R.string.settings_units_imperial),
                    selected = if (units == UnitLocale.UNITS_FOOT) 1 else 0,
                    onSelect = {
                        units = if (it == 1) UnitLocale.UNITS_FOOT else UnitLocale.UNITS_METRIC
                        UnitLocale.setUnits(units)
                    },
                )
            }

            SectionTitle(stringResource(R.string.settings_navigation))
            Card {
                var voice by remember { mutableStateOf(TtsPlayer.isEnabled()) }
                Toggle(stringResource(R.string.settings_voice), stringResource(R.string.settings_voice_body), voice) {
                    voice = it
                    TtsPlayer.setEnabled(it)
                }
                Toggle(
                    stringResource(R.string.settings_route_weather),
                    stringResource(R.string.settings_route_weather_body),
                    prefs.routeWeather,
                    prefs::updateRouteWeather,
                )
                AvoidToggle(R.string.settings_avoid_tolls, RoadType.Toll)
                AvoidToggle(R.string.settings_avoid_motorways, RoadType.Motorway)
                AvoidToggle(R.string.settings_avoid_ferries, RoadType.Ferry)
                AvoidToggle(R.string.settings_avoid_unpaved, RoadType.Dirty)
            }

            SectionTitle(stringResource(R.string.settings_about))
            Card {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.padding(top = 12.dp))
                    Text(
                        stringResource(R.string.settings_credits),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
    ) { Column { content() } }
}

@Composable
private fun Choice(label: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.padding(top = 10.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, option ->
                SegmentedButton(
                    selected = selected == i,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(stringResource(option)) }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, body: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable {
            onChange(!checked)
        }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (body != null) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Road types to avoid apply to car routes; the current route rebuilds right away. */
@Composable
private fun AvoidToggle(label: Int, type: RoadType) {
    var on by remember { mutableStateOf(RoutingOptions.hasOption(Router.Vehicle, type)) }
    Toggle(stringResource(label), null, on) {
        on = it
        if (it) RoutingOptions.addOption(Router.Vehicle, type) else RoutingOptions.removeOption(Router.Vehicle, type)
        RoutingController.get().onRoutingOptionsChanged()
    }
}
