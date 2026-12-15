package app.organicmaps.next.route

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The kinds of waymarked routes Waymarked Trails keeps apart, each on its own host. */
enum class TrailKind(val host: String) {
    Hiking("hiking.waymarkedtrails.org"),
    Cycling("cycling.waymarkedtrails.org"),
    Mtb("mtb.waymarkedtrails.org"),
}

/** How far a route reaches: from a local loop to a long-distance trail across countries. */
enum class TrailReach {
    International,
    National,
    Regional,
    Local,
    ;

    companion object {
        fun of(group: String): TrailReach? = when (group.uppercase()) {
            "INT" -> International
            "NAT" -> National
            "REG" -> Regional
            "LOC" -> Local
            else -> null
        }
    }
}

/** A waymarked route from OpenStreetMap; [type] is "relation" or "wayset" and picks the geometry endpoint. */
data class Trail(
    val kind: TrailKind,
    val type: String,
    val id: Long,
    val name: String,
    val ref: String,
    val reach: TrailReach?,
    val itinerary: List<String>,
)

sealed interface NearbyTrails {
    data object Loading : NearbyTrails

    data class Ready(val trails: List<Trail>, val area: TrailArea) : NearbyTrails

    data object Failed : NearbyTrails
}

// About ten kilometres around the user. Rounding to a grid keeps the exact position on the phone.
private const val RADIUS_M = 10_000.0
private const val GRID_DEG = 0.05
private const val LIMIT = 40
private const val EARTH_RADIUS_M = 6_378_137.0
private const val TIMEOUT_MS = 15_000

/** The box around the user that the list and the map cover. */
class TrailArea(lat: Double, lon: Double) {
    val centerLat = (lat / GRID_DEG).roundToInt() * GRID_DEG
    val centerLon = (lon / GRID_DEG).roundToInt() * GRID_DEG
    private val dLat = RADIUS_M / 111_320.0
    private val dLon = RADIUS_M / (111_320.0 * cos(centerLat * PI / 180))
    val minLat = centerLat - dLat
    val maxLat = centerLat + dLat
    val minLon = centerLon - dLon
    val maxLon = centerLon + dLon

    /** The box as the API takes it, in Web Mercator metres. */
    val bbox = listOf(mercatorX(minLon), mercatorY(minLat), mercatorX(maxLon), mercatorY(maxLat))
        .joinToString(",") { it.roundToInt().toString() }
}

/** A route's course as lines of latitude and longitude pairs, the way the API splits it. */
class TrailLines(val lines: List<DoubleArray>)

/** Waymarked routes that cross the area around [lat], [lon]; the most important first, as the server ranks them. */
suspend fun loadNearbyTrails(kind: TrailKind, lat: Double, lon: Double): NearbyTrails = withContext(Dispatchers.IO) {
    runCatching {
        val area = TrailArea(lat, lon)
        val body = fetchTrails("https://${kind.host}/api/v1/list/by_area?bbox=${area.bbox}&limit=$LIMIT")
        val results = JSONObject(body).getJSONArray("results")
        val trails = List(results.length()) { i ->
            val item = results.getJSONObject(i)
            val stops = item.optJSONArray("itinerary")
            Trail(
                kind = kind,
                type = item.optString("type", "relation"),
                id = item.getLong("id"),
                name = item.optString("name"),
                ref = item.optString("ref"),
                reach = TrailReach.of(item.optString("group")),
                itinerary = stops?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
            )
        }.filter { it.name.isNotBlank() || it.ref.isNotBlank() }
        NearbyTrails.Ready(trails, area)
    }.getOrDefault(NearbyTrails.Failed)
}

/** The courses of [trails] inside [area], simplified by the server, in one request; null without a connection. */
suspend fun loadTrailLines(kind: TrailKind, area: TrailArea, trails: List<Trail>): Map<Long, TrailLines>? =
    withContext(Dispatchers.IO) {
        runCatching {
            val ids = trails.joinToString(",") { it.id.toString() }
            val body = fetchTrails("https://${kind.host}/api/v1/list/segments?bbox=${area.bbox}&relations=$ids")
            val features = JSONObject(body).getJSONArray("features")
            val result = mutableMapOf<Long, MutableList<DoubleArray>>()
            for (i in 0 until features.length()) {
                val feature = features.getJSONObject(i)
                val lines = result.getOrPut(feature.getLong("id")) { mutableListOf() }
                collectLines(feature.getJSONObject("geometry"), lines)
            }
            result.mapValues { TrailLines(it.value) }
        }.getOrNull()
    }

/**
 * Saves the route as a GPX file into [dir], named after it so the saved list gets a readable name. The API has no
 * GPX export any more, so the file is written from the route's geometry in its details.
 */
suspend fun downloadTrailGpx(trail: Trail, dir: File): File? = withContext(Dispatchers.IO) {
    runCatching {
        val details = JSONObject(fetchTrails("https://${trail.kind.host}/api/v1/details/${trail.type}/${trail.id}"))
        val lines = mutableListOf<DoubleArray>()
        collectLines(details.get("route"), lines)
        check(lines.isNotEmpty()) { "Route without geometry" }
        val name = trail.name.ifBlank { trail.ref }
        val title = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80)
        File(dir, "${title.ifBlank { "trail-${trail.id}" }}.gpx").apply {
            parentFile?.mkdirs()
            writeText(gpx(name, lines))
        }
    }.getOrNull()
}

/** Every line string below [node], with Web Mercator metres turned into latitude and longitude pairs. */
private fun collectLines(node: Any?, out: MutableList<DoubleArray>) {
    when (node) {
        is JSONArray -> for (i in 0 until node.length()) collectLines(node.get(i), out)
        is JSONObject -> when (node.optString("type")) {
            "LineString" -> out.add(toLatLon(node.getJSONArray("coordinates")))
            "MultiLineString" -> {
                val parts = node.getJSONArray("coordinates")
                for (i in 0 until parts.length()) out.add(toLatLon(parts.getJSONArray(i)))
            }
            else -> node.keys().forEach { key -> if (key != "tags") collectLines(node.get(key), out) }
        }
    }
}

private fun toLatLon(coords: JSONArray): DoubleArray = DoubleArray(coords.length() * 2) { i ->
    val point = coords.getJSONArray(i / 2)
    if (i % 2 == 0) latitude(point.getDouble(1)) else longitude(point.getDouble(0))
}

private fun gpx(name: String, lines: List<DoubleArray>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"Fernweh\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("<trk><name>").append(xmlEscape(name)).append("</name>\n")
    lines.forEach { line ->
        append("<trkseg>")
        for (i in line.indices step 2) {
            append("<trkpt lat=\"%.6f\" lon=\"%.6f\"/>".format(java.util.Locale.ROOT, line[i], line[i + 1]))
        }
        append("</trkseg>\n")
    }
    append("</trk>\n</gpx>\n")
}

private fun xmlEscape(text: String) =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun longitude(x: Double) = x / EARTH_RADIUS_M * 180 / PI

private fun latitude(y: Double) = (2 * atan(exp(y / EARTH_RADIUS_M)) - PI / 2) * 180 / PI

private fun mercatorX(lon: Double) = EARTH_RADIUS_M * lon * PI / 180

private fun mercatorY(lat: Double) = EARTH_RADIUS_M * ln(tan(PI / 4 + lat * PI / 360))

private fun fetchTrails(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "Fernweh (Android)")
        check(connection.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${connection.responseCode}" }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
