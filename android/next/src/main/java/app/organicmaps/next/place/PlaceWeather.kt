package app.organicmaps.next.place

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.route.RainBlue
import app.organicmaps.next.route.fetch
import app.organicmaps.next.route.weatherIcon
import app.organicmaps.sdk.settings.UnitLocale
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The forecast of one hour at a place. */
data class HourWeather(
    val millis: Long,
    val temperature: Double,
    val rainChance: Int,
    val precipitationMm: Double,
    val code: Int,
    val day: Boolean,
)

sealed interface PlaceWeather {
    data object Loading : PlaceWeather

    data object Failed : PlaceWeather

    /** [hours] start with the current hour. */
    data class Ready(val hours: List<HourWeather>) : PlaceWeather
}

private const val HOURS = 72
private const val CACHE_MILLIS = 30 * 60_000L
private const val CACHE_SIZE = 16

private fun HourWeather.rainy() = rainChance >= 50 || precipitationMm >= 0.5

// About 1 km, so the request does not reveal the exact place.
private fun round2(value: Double) = (value * 100).roundToInt() / 100.0

// Opening a few places nearby, or the same one again, should not ask every time.
private val cache = object : LinkedHashMap<String, Pair<Long, PlaceWeather.Ready>>() {
    override fun removeEldestEntry(eldest: Map.Entry<String, Pair<Long, PlaceWeather.Ready>>) = size > CACHE_SIZE
}

/** Asks Open-Meteo for the next [HOURS] hours at the place. */
suspend fun loadPlaceWeather(lat: Double, lon: Double): PlaceWeather {
    val imperial = UnitLocale.getUnits() == UnitLocale.UNITS_FOOT
    val key = "${round2(lat)},${round2(lon)},$imperial"
    val now = System.currentTimeMillis()
    synchronized(cache) { cache[key]?.takeIf { now - it.first < CACHE_MILLIS }?.let { return it.second } }

    val url =
        "https://api.open-meteo.com/v1/forecast?latitude=${round2(lat)}&longitude=${round2(lon)}" +
            "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,is_day" +
            "&timeformat=unixtime&forecast_days=4" +
            (if (imperial) "&temperature_unit=fahrenheit" else "")
    return withContext(Dispatchers.IO) {
        runCatching {
            val hourly = JSONObject(fetch(url)).getJSONObject("hourly")
            val time = hourly.getJSONArray("time")
            fun values(name: String) = hourly.getJSONArray(name)
            val temperature = values("temperature_2m")
            val chance = values("precipitation_probability")
            val precipitation = values("precipitation")
            val code = values("weather_code")
            val isDay = values("is_day")
            val hourStart = now - now % 3_600_000L
            val hours = (0 until time.length())
                .map { i ->
                    HourWeather(
                        millis = time.getLong(i) * 1000,
                        temperature = temperature.optDouble(i, 0.0),
                        rainChance = chance.optInt(i, 0),
                        precipitationMm = precipitation.optDouble(i, 0.0),
                        code = code.optInt(i, 3),
                        day = isDay.optInt(i, 1) == 1,
                    )
                }.filter { it.millis >= hourStart }
                .take(HOURS + 1)
            if (hours.isEmpty()) {
                PlaceWeather.Failed
            } else {
                PlaceWeather.Ready(hours).also { synchronized(cache) { cache[key] = now to it } }
            }
        }.getOrDefault(PlaceWeather.Failed)
    }
}

/** The weather now and a strip of the next three days, or an offer to turn weather on. */
@Composable
fun PlaceWeatherRow(lat: Double, lon: Double, enabled: Boolean, onEnable: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    if (!enabled) {
        TextButton(onClick = onEnable, contentPadding = PaddingValues(horizontal = 12.dp), modifier = modifier) {
            Icon(Icons.Outlined.Cloud, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.route_weather_enable))
        }
        return
    }
    val weather by produceState<PlaceWeather>(PlaceWeather.Loading, lat, lon) { value = loadPlaceWeather(lat, lon) }
    Column(modifier) {
        when (val shown = weather) {
            PlaceWeather.Loading -> Hint(stringResource(R.string.route_weather_loading))

            PlaceWeather.Failed -> Hint(stringResource(R.string.route_weather_offline))

            is PlaceWeather.Ready -> {
                val now = shown.hours.first()
                val day = shown.hours.take(24)
                val warning = day.any { it.rainy() || it.code >= 95 }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 24.dp)) {
                    Icon(weatherIcon(now.code, now.day), null, Modifier.size(20.dp), tint = colors.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text("${now.temperature.roundToInt()}°", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        weatherNote(day),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (warning) RainBlue else colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                HourStrip(shown.hours)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun weatherNote(hours: List<HourWeather>): String {
    val context = LocalContext.current
    hours.firstOrNull { it.code >= 95 }?.let { return stringResource(R.string.weather_thunder) }
    val rain = hours.indexOfFirst { it.rainy() }
    return when {
        rain == 0 -> stringResource(R.string.place_weather_rain_now)

        rain > 0 -> stringResource(
            R.string.weather_rain_from,
            DateFormat.getTimeFormat(context).format(Date(hours[rain].millis)),
        )

        else -> stringResource(R.string.place_weather_dry)
    }
}

@Composable
private fun HourStrip(hours: List<HourWeather>) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val hourPattern = remember { if (DateFormat.is24HourFormat(context)) "H" else "ha" }
    val calendar = remember { Calendar.getInstance() }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(hours, key = { _, it -> it.millis }) { i, hour ->
            calendar.timeInMillis = hour.millis
            val midnight = calendar.get(Calendar.HOUR_OF_DAY) == 0
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .width(48.dp)
                    .let {
                        if (i ==
                            0
                        ) {
                            it.background(colors.primary.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        } else {
                            it
                        }
                    }
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    when {
                        i == 0 -> stringResource(R.string.place_weather_now)
                        midnight -> DateFormat.format("EEE", hour.millis).toString()
                        else -> DateFormat.format(hourPattern, hour.millis).toString()
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (i == 0 || midnight) FontWeight.Bold else null,
                    color = if (i == 0 || midnight) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
                Icon(weatherIcon(hour.code, hour.day), null, Modifier.size(20.dp), tint = colors.onSurface)
                Text("${hour.temperature.roundToInt()}°", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (hour.rainChance >= 20) "${hour.rainChance} %" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = RainBlue,
                    maxLines = 1,
                )
            }
        }
        item {
            Text(
                stringResource(R.string.route_weather_source_short),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
