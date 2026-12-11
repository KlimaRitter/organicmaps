package app.organicmaps.next.route

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.settings.UnitLocale
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The forecast at one point of the route, for the time the user is expected there. */
data class WeatherSample(
    val distanceM: Double,
    val etaMillis: Long,
    val temperature: Double,
    val rainChance: Int,
    val precipitationMm: Double,
    val wind: Double,
    val gusts: Double,
    val code: Int,
)

sealed interface RouteWeather {
    /** The user has not turned route weather on. */
    data object Off : RouteWeather

    data object Loading : RouteWeather

    data object Failed : RouteWeather

    data class Ready(val samples: List<WeatherSample>, val imperial: Boolean) : RouteWeather
}

private const val MAX_SAMPLES = 6
private const val METERS_PER_SAMPLE = 2000.0

// About 1 km, so the request does not reveal the exact route.
private fun round2(value: Double) = (value * 100).roundToInt() / 100.0

/**
 * Asks Open-Meteo for the weather at a few points of the built route, each at the time the user should get there
 * when leaving now and travelling for [durationSec] over [lengthM].
 */
suspend fun loadRouteWeather(lengthM: Double, durationSec: Int): RouteWeather {
    val count = (ceil(lengthM / METERS_PER_SAMPLE).toInt() + 1).coerceIn(2, MAX_SAMPLES)
    val distances = DoubleArray(count) { lengthM * it / (count - 1) }
    val latLons = Framework.nativeGetRoutePointsAtDistances(distances) ?: return RouteWeather.Failed
    val now = System.currentTimeMillis()
    val etas = distances.map { now + (durationSec * 1000.0 * it / lengthM.coerceAtLeast(1.0)).toLong() }
    val imperial = UnitLocale.getUnits() == UnitLocale.UNITS_FOOT

    val lats = (0 until count).joinToString(",") { round2(latLons[2 * it]).toString() }
    val lons = (0 until count).joinToString(",") { round2(latLons[2 * it + 1]).toString() }
    val url =
        "https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons" +
            "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m," +
            "wind_gusts_10m&timeformat=unixtime&forecast_days=3" +
            (if (imperial) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else "")

    return withContext(Dispatchers.IO) {
        runCatching {
            val body = fetch(url)
            // One location comes back as an object, several as an array.
            val locations =
                if (body.trimStart().startsWith("[")) {
                    JSONArray(body).let { a -> List(a.length()) { a.getJSONObject(it) } }
                } else {
                    listOf(JSONObject(body))
                }
            val samples =
                locations.mapIndexedNotNull { i, location -> sampleAt(location, distances[i], etas[i]) }
            if (samples.isEmpty()) RouteWeather.Failed else RouteWeather.Ready(samples, imperial)
        }.getOrDefault(RouteWeather.Failed)
    }
}

private fun fetch(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        check(connection.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${connection.responseCode}" }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

/** The forecast hour closest to [etaMillis], or none when the route ends beyond the forecast. */
private fun sampleAt(location: JSONObject, distanceM: Double, etaMillis: Long): WeatherSample? {
    val hourly = location.getJSONObject("hourly")
    val times = hourly.getJSONArray("time")
    if (times.length() == 0) return null
    val etaSec = etaMillis / 1000
    val index = (0 until times.length()).minBy { abs(times.getLong(it) - etaSec) }
    if (abs(times.getLong(index) - etaSec) > 3600) return null
    fun value(name: String) = hourly.getJSONArray(name).optDouble(index, 0.0)
    return WeatherSample(
        distanceM = distanceM,
        etaMillis = etaMillis,
        temperature = value("temperature_2m"),
        rainChance = value("precipitation_probability").roundToInt(),
        precipitationMm = value("precipitation"),
        wind = value("wind_speed_10m"),
        gusts = value("wind_gusts_10m"),
        code = value("weather_code").toInt(),
    )
}

/** WMO weather codes, as Open-Meteo reports them. */
private fun weatherIcon(code: Int): ImageVector = when (code) {
    0 -> Icons.Outlined.WbSunny
    1, 2 -> Icons.Outlined.WbCloudy
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    in 51..67, in 80..82 -> Icons.Outlined.WaterDrop
    in 95..99 -> Icons.Outlined.Thunderstorm
    else -> Icons.Outlined.Cloud
}

private fun speed(value: Double, imperial: Boolean) = "${value.roundToInt()} ${if (imperial) "mph" else "km/h"}"

/** The one thing worth knowing before leaving, if anything stands out. */
@Composable
private fun weatherNote(samples: List<WeatherSample>, imperial: Boolean): String? {
    val context = LocalContext.current
    val gustLimit = if (imperial) 30.0 else 50.0
    samples.firstOrNull { it.code >= 95 }?.let { return stringResource(R.string.weather_thunder) }
    samples.firstOrNull { it.rainChance >= 50 || it.precipitationMm >= 0.5 }?.let {
        return stringResource(R.string.weather_rain_from, formatLength(it.distanceM, context))
    }
    samples.maxBy { it.gusts }.takeIf { it.gusts >= gustLimit }?.let {
        return stringResource(R.string.weather_gusts, speed(it.gusts, imperial))
    }
    return null
}

/** Weather along the route: an invitation while it is off, the forecast point by point once it is on. */
@Composable
fun WeatherSection(weather: RouteWeather, onEnable: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.route_weather),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (weather !is RouteWeather.Off) {
                Text(
                    stringResource(R.string.route_weather_source),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        when (weather) {
            RouteWeather.Off -> {
                Text(
                    stringResource(R.string.route_weather_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(onClick = onEnable) { Text(stringResource(R.string.route_weather_enable)) }
            }
            RouteWeather.Loading -> {
                Text(
                    stringResource(R.string.route_weather_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            RouteWeather.Failed ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.route_weather_offline),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.route_retry)) }
                }
            is RouteWeather.Ready -> WeatherForecast(weather)
        }
    }
}

@Composable
private fun WeatherForecast(weather: RouteWeather.Ready) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val samples = weather.samples
    val low = samples.minOf { it.temperature }.roundToInt()
    val high = samples.maxOf { it.temperature }.roundToInt()
    Text(
        stringResource(
            R.string.route_weather_summary,
            if (low == high) "$low°" else "$low–$high°",
            samples.maxOf { it.rainChance },
            speed(samples.maxOf { it.wind }, weather.imperial),
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    weatherNote(samples, weather.imperial)?.let {
        Spacer(Modifier.height(8.dp))
        Text(
            it,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onTertiaryContainer,
            modifier = Modifier
                .background(colors.tertiaryContainer, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        samples.forEach { WeatherPoint(it, context) }
    }
}

@Composable
private fun WeatherPoint(sample: WeatherSample, context: Context) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
        Text(
            DateFormat.getTimeFormat(context).format(Date(sample.etaMillis)),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Icon(weatherIcon(sample.code), null, Modifier.size(22.dp), tint = colors.primary)
        Spacer(Modifier.height(6.dp))
        Text("${sample.temperature.roundToInt()}°", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WaterDrop, null, Modifier.size(11.dp), tint = colors.onSurfaceVariant)
            Text(
                String.format(Locale.getDefault(), "%d%%", sample.rainChance),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Air, null, Modifier.size(11.dp), tint = colors.onSurfaceVariant)
            Text(
                sample.wind.roundToInt().toString(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            formatLength(sample.distanceM, context),
            style = MaterialTheme.typography.labelSmall,
            color = colors.outline,
            textAlign = TextAlign.Center,
        )
    }
}
