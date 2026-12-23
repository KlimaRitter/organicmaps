package app.organicmaps.next.route

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.settings.UnitLocale
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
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
    /** False between sunset and sunrise, so a clear sky shows a moon. */
    val day: Boolean = true,
)

/** A forecast pinned to a place on the route, for the labels on the map. */
data class WeatherPlace(val lat: Double, val lon: Double, val sample: WeatherSample)

sealed interface RouteWeather {
    /** The user has not turned route weather on. */
    data object Off : RouteWeather

    data object Loading : RouteWeather

    data object Failed : RouteWeather

    /** [samples] follow the trip in even time steps; [places] are the points the forecast was asked for. */
    data class Ready(val samples: List<WeatherSample>, val places: List<WeatherPlace>, val imperial: Boolean) :
        RouteWeather
}

private const val MAX_PLACES = 8
private const val METERS_PER_PLACE = 1000.0
private const val MAX_STEPS = 24
private const val STEP_MILLIS = 5 * 60_000L
private const val HOUR_SEC = 3600

// About 1 km, so the request does not reveal the exact route.
private fun round2(value: Double) = (value * 100).roundToInt() / 100.0

/** Hourly forecast of one location, read between the hours. */
private class Hourly(private val times: LongArray, private val values: Map<String, DoubleArray>) {
    fun at(etaMillis: Long, distanceM: Double): WeatherSample? {
        if (times.isEmpty()) return null
        val sec = etaMillis / 1000.0
        if (sec < times.first() - HOUR_SEC || sec > times.last() + HOUR_SEC) return null
        val i = times.indexOfLast { it <= sec }.coerceAtLeast(0)
        val j = min(i + 1, times.size - 1)
        val f = if (j > i) ((sec - times[i]) / (times[j] - times[i])).coerceIn(0.0, 1.0) else 0.0
        fun value(name: String) = values.getValue(name).let { it[i] * (1 - f) + it[j] * f }
        return WeatherSample(
            distanceM = distanceM,
            etaMillis = etaMillis,
            temperature = value("temperature_2m"),
            rainChance = value("precipitation_probability").roundToInt(),
            precipitationMm = value("precipitation"),
            wind = value("wind_speed_10m"),
            gusts = value("wind_gusts_10m"),
            code = values.getValue("weather_code")[if (f < 0.5) i else j].toInt(),
            day = values.getValue("is_day")[if (f < 0.5) i else j] > 0.5,
        )
    }

    companion object {
        val fields = listOf(
            "temperature_2m",
            "precipitation_probability",
            "precipitation",
            "weather_code",
            "wind_speed_10m",
            "wind_gusts_10m",
            "is_day",
        )

        fun parse(location: JSONObject): Hourly {
            val hourly = location.getJSONObject("hourly")
            val time = hourly.getJSONArray("time")
            val times = LongArray(time.length()) { time.getLong(it) }
            val values = fields.associateWith { name ->
                val array = hourly.getJSONArray(name)
                DoubleArray(times.size) { array.optDouble(it, 0.0) }
            }
            return Hourly(times, values)
        }
    }
}

/**
 * Asks Open-Meteo for the weather at points of the built route and follows the trip in steps of about five
 * minutes, each at the time the user should get there when leaving now and travelling for [durationSec].
 */
suspend fun loadRouteWeather(lengthM: Double, durationSec: Int): RouteWeather {
    val placeCount = (ceil(lengthM / METERS_PER_PLACE).toInt() + 1).coerceIn(2, MAX_PLACES)
    val placeDistances = DoubleArray(placeCount) { lengthM * it / (placeCount - 1) }
    val latLons = Framework.nativeGetRoutePointsAtDistances(placeDistances) ?: return RouteWeather.Failed
    val now = System.currentTimeMillis()
    val durationMs = (durationSec * 1000L).coerceAtLeast(1L)
    fun etaAt(distanceM: Double) = now + (durationMs * distanceM / lengthM.coerceAtLeast(1.0)).toLong()
    val imperial = UnitLocale.getUnits() == UnitLocale.UNITS_FOOT

    // Points of a short route often round to the same place: ask once for each.
    val keys = (0 until placeCount).map { round2(latLons[2 * it]) to round2(latLons[2 * it + 1]) }
    val unique = keys.distinct()
    val url =
        "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${unique.joinToString(",") { it.first.toString() }}" +
            "&longitude=${unique.joinToString(",") { it.second.toString() }}" +
            "&hourly=${Hourly.fields.joinToString(",")}&timeformat=unixtime&forecast_days=3" +
            (if (imperial) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else "")

    return withContext(Dispatchers.IO) {
        runCatching {
            val body = fetch(url)
            // One location comes back as an object, several as an array.
            val locations =
                if (body.trimStart().startsWith("[")) {
                    JSONArray(body).let { a -> List(a.length()) { Hourly.parse(a.getJSONObject(it)) } }
                } else {
                    listOf(Hourly.parse(JSONObject(body)))
                }
            val series = keys.map { locations[unique.indexOf(it)] }

            val step = max(STEP_MILLIS, ceil(durationMs.toDouble() / MAX_STEPS / STEP_MILLIS).toLong() * STEP_MILLIS)
            val offsets = generateSequence(0L) { it + step }.takeWhile { it < durationMs }.toList() + durationMs
            val samples = offsets.mapNotNull { offset ->
                val distance = lengthM * offset / durationMs
                val nearest = placeDistances.indices.minBy { abs(placeDistances[it] - distance) }
                series[nearest].at(now + offset, distance)
            }
            val places = placeDistances.indices.mapNotNull { i ->
                series[i].at(etaAt(placeDistances[i]), placeDistances[i])?.let {
                    WeatherPlace(latLons[2 * i], latLons[2 * i + 1], it)
                }
            }
            if (samples.size < 2) RouteWeather.Failed else RouteWeather.Ready(samples, places, imperial)
        }.getOrDefault(RouteWeather.Failed)
    }
}

internal fun fetch(url: String): String {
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

/** The sky of a forecast: WMO weather codes, as Open-Meteo reports them, with a moon at night. */
fun weatherIcon(sample: WeatherSample): ImageVector = weatherIcon(sample.code, sample.day)

fun weatherIcon(code: Int, day: Boolean): ImageVector = when (code) {
    0 -> if (day) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode
    1, 2 -> if (day) Icons.Outlined.WbCloudy else Icons.Outlined.NightsStay
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    in 51..67, in 80..82 -> Icons.Outlined.WaterDrop
    in 95..99 -> Icons.Outlined.Thunderstorm
    else -> Icons.Outlined.Cloud
}

private val WeatherIcons = listOf(
    Icons.Outlined.WbSunny,
    Icons.Outlined.DarkMode,
    Icons.Outlined.NightsStay,
    Icons.Outlined.WbCloudy,
    Icons.Outlined.AcUnit,
    Icons.Outlined.WaterDrop,
    Icons.Outlined.Thunderstorm,
    Icons.Outlined.Cloud,
)

internal val RainBlue = Color(0xFF7FA7C9)

private fun speed(value: Double, imperial: Boolean) = "${value.roundToInt()} ${if (imperial) "mph" else "km/h"}"

/** The sample closest to [millis], for the weather now during navigation. */
fun RouteWeather.Ready.at(millis: Long): WeatherSample = samples.minBy { abs(it.etaMillis - millis) }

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

/** Weather along the route: an invitation while it is off, the forecast as a timeline once it is on. */
@Composable
fun WeatherSection(
    weather: RouteWeather,
    onMap: Boolean,
    onEnable: () -> Unit,
    onRetry: () -> Unit,
    onToggleMap: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(36.dp)) {
            Text(
                stringResource(R.string.route_weather),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (weather is RouteWeather.Ready) {
                FilterChip(
                    selected = onMap,
                    onClick = { onToggleMap(!onMap) },
                    label = { Text(stringResource(R.string.route_weather_on_map)) },
                    leadingIcon = {
                        Icon(
                            if (onMap) Icons.Outlined.Check else Icons.Outlined.Map,
                            null,
                            Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                    shape = CircleShape,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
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
    WeatherChart(samples, weather.imperial)
    Spacer(Modifier.height(8.dp))
    // On a narrow screen the source moves to its own line instead of breaking mid-word.
    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 14.dp)) {
            LegendDot(colors.tertiary, stringResource(R.string.weather_legend_temperature))
            Spacer(Modifier.width(14.dp))
            LegendDot(RainBlue, stringResource(R.string.weather_legend_rain))
            Spacer(Modifier.width(14.dp))
            Icon(Icons.Outlined.Air, null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text(
                if (weather.imperial) "mph" else "km/h",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.route_weather_source_short),
            style = MaterialTheme.typography.labelSmall,
            color = colors.outline,
            softWrap = false,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Box(Modifier.size(9.dp).background(color, RoundedCornerShape(3.dp)))
    Spacer(Modifier.width(5.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * The trip as a timeline: sky on top, a soft temperature curve, rain chance as bars and wind below.
 * Dragging across shows each step's values.
 */
@Composable
private fun WeatherChart(samples: List<WeatherSample>, imperial: Boolean) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val painters = WeatherIcons.associateWith { rememberVectorPainter(it) }
    val windPainter = rememberVectorPainter(Icons.Outlined.Air)
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface)
    val tipStyle = MaterialTheme.typography.labelMedium.copy(color = colors.inverseOnSurface)
    var selected by remember(samples) { mutableStateOf<Int?>(null) }
    val n = samples.size

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .pointerInput(samples) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pad = 12.dp.toPx()
                    fun update(x: Float) {
                        val fraction = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                        selected = (fraction * (n - 1)).roundToInt()
                    }
                    update(down.position.x)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (change.pressed) {
                            update(change.position.x)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val w = size.width
        val pad = 12.dp.toPx()
        fun x(i: Int) = pad + (w - 2 * pad) * i / (n - 1)
        val every = ceil(n / 6.0).toInt().coerceAtLeast(1)

        // Sky.
        val iconSize = 18.dp.toPx()
        for (i in 0 until n step every) {
            drawIcon(painters.getValue(weatherIcon(samples[i])), x(i) - iconSize / 2, 0f, iconSize, colors.primary)
        }

        // Temperature: never stretch less than 3 degrees over the band, so a calm day looks calm.
        val top = 44.dp.toPx()
        val bottom = 104.dp.toPx()
        val tLow = samples.minOf { it.temperature }
        val tSpan = (samples.maxOf { it.temperature } - tLow).coerceAtLeast(3.0)
        val tMid = tLow + (samples.maxOf { it.temperature } - tLow) / 2
        fun y(t: Double) = ((top + bottom) / 2 - (t - tMid) / tSpan * (bottom - top)).toFloat()
        val curve = Path().apply {
            moveTo(x(0), y(samples[0].temperature))
            for (i in 1 until n) {
                val cx = (x(i - 1) + x(i)) / 2
                cubicTo(
                    cx,
                    y(samples[i - 1].temperature),
                    cx,
                    y(samples[i].temperature),
                    x(i),
                    y(samples[i].temperature),
                )
            }
        }
        val area = Path().apply {
            addPath(curve)
            lineTo(x(n - 1), bottom + 12.dp.toPx())
            lineTo(x(0), bottom + 12.dp.toPx())
            close()
        }
        drawPath(
            area,
            Brush.verticalGradient(
                listOf(colors.tertiary.copy(alpha = 0.28f), colors.tertiary.copy(alpha = 0f)),
                startY = top,
                endY = bottom + 12.dp.toPx(),
            ),
        )
        drawPath(curve, colors.tertiary, style = Stroke(2.5.dp.toPx()))

        // Label the start, the end and the extremes, skipping any that would crowd another.
        val labelled = mutableListOf<Float>()
        val candidates = listOf(
            0,
            n - 1,
            samples.indices.maxBy { samples[it].temperature },
            samples.indices.minBy { samples[it].temperature },
        )
        for (i in candidates.distinct()) {
            if (labelled.any { abs(it - x(i)) < 40.dp.toPx() }) continue
            labelled += x(i)
            val text = measurer.measure("${samples[i].temperature.roundToInt()}°", valueStyle)
            val tx = (x(i) - text.size.width / 2).coerceIn(0f, w - text.size.width)
            drawText(text, topLeft = Offset(tx, y(samples[i].temperature) - text.size.height - 4.dp.toPx()))
        }

        // Rain chance.
        val base = 146.dp.toPx()
        val barWidth = min(12.dp.toPx(), (w - 2 * pad) / n * 0.6f)
        for (i in 0 until n) {
            val chance = samples[i].rainChance
            val height = 3.dp.toPx() + 27.dp.toPx() * chance / 100f
            drawRoundRect(
                RainBlue.copy(alpha = if (chance > 0) 0.9f else 0.3f),
                topLeft = Offset(x(i) - barWidth / 2, base - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
        drawLine(colors.outlineVariant, Offset(0f, base + 0.5f), Offset(w, base + 0.5f), 1f)

        // Wind.
        val windSize = 10.dp.toPx()
        for (i in 0 until n step every) {
            val text = measurer.measure(samples[i].wind.roundToInt().toString(), labelStyle)
            val total = windSize + 2.dp.toPx() + text.size.width
            val left = (x(i) - total / 2).coerceIn(0f, w - total)
            val ty = 152.dp.toPx()
            drawIcon(windPainter, left, ty + (text.size.height - windSize) / 2, windSize, colors.onSurfaceVariant)
            drawText(text, topLeft = Offset(left + windSize + 2.dp.toPx(), ty))
        }

        // Time axis: a tick per step, a label every few.
        val tickTop = 170.dp.toPx()
        val labelEvery = ceil((n - 1) / 4.0).toInt().coerceAtLeast(1)
        for (i in 0 until n) {
            val long = i % labelEvery == 0 || i == n - 1
            drawLine(
                colors.outline,
                Offset(x(i), tickTop),
                Offset(x(i), tickTop + if (long) 6.dp.toPx() else 3.dp.toPx()),
                1.dp.toPx(),
            )
        }
        for (i in 0 until n) {
            val last = i == n - 1
            if (i % labelEvery != 0 && !last) continue
            if (!last && x(n - 1) - x(i) < 44.dp.toPx() && i != 0) continue
            val text = measurer.measure(timeFormat.format(Date(samples[i].etaMillis)), labelStyle)
            val tx = (x(i) - text.size.width / 2).coerceIn(0f, w - text.size.width)
            drawText(text, topLeft = Offset(tx, tickTop + 8.dp.toPx()))
        }

        selected?.let { i ->
            val sx = x(i)
            drawLine(
                colors.onSurface.copy(alpha = 0.6f),
                Offset(sx, top - 6.dp.toPx()),
                Offset(sx, base),
                1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            drawCircle(colors.surface, 6.dp.toPx(), Offset(sx, y(samples[i].temperature)))
            drawCircle(colors.tertiary, 4.dp.toPx(), Offset(sx, y(samples[i].temperature)))
            val s = samples[i]
            val tip = measurer.measure(
                "${timeFormat.format(Date(s.etaMillis))} · ${s.temperature.roundToInt()}° · " +
                    "${s.rainChance} % · ${speed(s.wind, imperial)}",
                tipStyle,
            )
            val tw = tip.size.width + 20.dp.toPx()
            val th = tip.size.height + 8.dp.toPx()
            val tx = (sx - tw / 2).coerceIn(0f, w - tw)
            val ty = 20.dp.toPx()
            drawRoundRect(colors.inverseSurface, Offset(tx, ty), Size(tw, th), CornerRadius(th / 2))
            drawText(tip, topLeft = Offset(tx + 10.dp.toPx(), ty + 4.dp.toPx()))
        }
    }
}

private fun DrawScope.drawIcon(painter: VectorPainter, left: Float, top: Float, size: Float, tint: Color) {
    translate(left, top) {
        with(painter) { draw(Size(size, size), colorFilter = ColorFilter.tint(tint)) }
    }
}

/**
 * Small weather labels pinned to the route on the map, each for the time the user gets there. While navigating,
 * only the next one ahead is shown.
 */
@Composable
fun BoxScope.WeatherMapLabels(weather: RouteWeather.Ready, traveledM: Double?) {
    val places = remember(weather, traveledM == null) { weather.places }
        .filter { traveledM == null || it.sample.distanceM >= traveledM }
        .let { if (traveledM != null) it.take(1) else it }
    if (places.isEmpty()) return
    val latLons = remember(places) { places.flatMap { listOf(it.lat, it.lon) }.toDoubleArray() }
    var pixels by remember(latLons) { mutableStateOf(FloatArray(0)) }
    // The labels follow the map frame by frame; the projection is a cheap call for a handful of points.
    LaunchedEffect(latLons) {
        while (true) {
            withFrameNanos { }
            val next = Framework.nativeGetScreenPoints(latLons)
            if (!next.contentEquals(pixels)) pixels = next
        }
    }
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    Box(Modifier.fillMaxSize()) {
        places.forEachIndexed { i, place ->
            val px = pixels.getOrNull(2 * i) ?: return@forEachIndexed
            val py = pixels.getOrNull(2 * i + 1) ?: return@forEachIndexed
            if (px.isNaN() || py.isNaN()) return@forEachIndexed
            val rainy = place.sample.rainChance >= 30
            Surface(
                shape = CircleShape,
                color = if (rainy) {
                    lerp(
                        colors.surfaceContainerLowest,
                        RainBlue,
                        0.3f,
                    )
                } else {
                    colors.surfaceContainerLowest
                },
                shadowElevation = 5.dp,
                modifier = Modifier
                    .offset { IntOffset(px.roundToInt(), py.roundToInt()) }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(-placeable.width / 2, -placeable.height - 10.dp.roundToPx())
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 8.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
                ) {
                    Icon(weatherIcon(place.sample), null, Modifier.size(16.dp), tint = colors.primary)
                    Spacer(Modifier.width(5.dp))
                    Text("${place.sample.temperature.roundToInt()}°", style = MaterialTheme.typography.labelLarge)
                    if (rainy) {
                        Text(
                            " · ${place.sample.rainChance} %",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        timeFormat.format(Date(place.sample.etaMillis)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
