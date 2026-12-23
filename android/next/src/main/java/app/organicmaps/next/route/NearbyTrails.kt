package app.organicmaps.next.route

import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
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
    Slopes("slopes.waymarkedtrails.org"),
}

enum class WinterSport(val code: Int) {
    Downhill(1),
    Nordic(2),
    Skitour(3),
    Sled(4),
    WinterHike(5),
    Sleigh(6),
    ;

    companion object {
        fun of(code: Int): WinterSport? = entries.firstOrNull { it.code == code }
    }
}

/** How far a route reaches: from a local loop to a long-distance trail across countries. */
enum class TrailReach(val code: String) {
    International("INT"),
    National("NAT"),
    Regional("REG"),
    Local("LOC"),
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
    val winterSport: WinterSport? = null,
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
        val trails = List(results.length()) { i -> parseTrail(kind, results.getJSONObject(i)) }
            .filter { it.name.isNotBlank() || it.ref.isNotBlank() }
        NearbyTrails.Ready(trails, area)
    }.getOrDefault(NearbyTrails.Failed)
}

internal fun parseTrail(kind: TrailKind, item: JSONObject): Trail {
    val stops = item.optJSONArray("itinerary")
    return Trail(
        kind = kind,
        type = item.optString("type", "relation"),
        id = item.getLong("id"),
        name = item.optString("name"),
        ref = item.optString("ref"),
        reach = if (kind == TrailKind.Slopes) null else TrailReach.of(item.optString("group")),
        itinerary = stops?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
        winterSport = if (kind == TrailKind.Slopes) WinterSport.of(item.optInt("group")) else null,
    )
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

/** A route's full course as latitude and longitude pairs, and its length in metres as the server measured it. */
class TrailDetails(val lengthM: Double?, val lines: List<DoubleArray>)

// Details carry the whole course, so the few rows on screen and a save share one download.
private val detailsCache = LruCache<String, TrailDetails>(24)

/** The route's details; null without a connection. */
suspend fun loadTrailDetails(trail: Trail): TrailDetails? = withContext(Dispatchers.IO) {
    val key = "${trail.kind}/${trail.type}/${trail.id}"
    detailsCache.get(key) ?: runCatching {
        val details = JSONObject(fetchTrails("https://${trail.kind.host}/api/v1/details/${trail.type}/${trail.id}"))
        val route = details.get("route")
        val lines = mutableListOf<DoubleArray>()
        collectLines(route, lines)
        val length = (route as? JSONObject)?.optDouble("length")?.takeIf { !it.isNaN() && it > 0 }
        TrailDetails(length, lines).also { detailsCache.put(key, it) }
    }.getOrNull()
}

/**
 * Saves the route as a GPX file into [dir], named after it so the saved list gets a readable name. The API has no
 * GPX export any more, so the file is written from the route's geometry in its details.
 */
suspend fun downloadTrailGpx(trail: Trail, dir: File): File? {
    val lines = loadTrailDetails(trail)?.lines?.takeIf { it.isNotEmpty() } ?: return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val name = trail.name.ifBlank { trail.ref }
            val title = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80)
            File(dir, "${title.ifBlank { "trail-${trail.id}" }}.gpx").apply {
                parentFile?.mkdirs()
                writeText(gpx(name, lines))
            }
        }.getOrNull()
    }
}

/** Metres from [lat], [lon] to the closest point of [course]. */
fun distanceTo(course: TrailLines, lat: Double, lon: Double): Double {
    val kx = 111_320.0 * cos(lat * PI / 180)
    var best = Double.MAX_VALUE
    course.lines.forEach { line ->
        for (i in line.indices step 2) {
            best = min(best, hypot((line[i] - lat) * 110_540.0, (line[i + 1] - lon) * kx))
        }
    }
    return best
}

/**
 * The courses of [trails] as one KML list named [listName], each in its [color] (ARGB), so the map can show them
 * like any saved list.
 */
suspend fun writeTrailsKml(
    listName: String,
    trails: List<Trail>,
    courses: Map<Long, TrailLines>,
    color: (Trail) -> Int,
    file: File,
): File = withContext(Dispatchers.IO) {
    file.parentFile?.mkdirs()
    file.writeText(
        buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n")
            append("<name>").append(xmlEscape(listName)).append("</name>\n")
            trails.forEach { trail ->
                val course = courses[trail.id] ?: return@forEach
                val argb = color(trail)
                // KML colours are aabbggrr.
                val abgr = (argb and 0xFF00FF00.toInt()) or ((argb shr 16) and 0xFF) or ((argb and 0xFF) shl 16)
                append("<Placemark><name>").append(xmlEscape(trail.name.ifBlank { trail.ref })).append("</name>\n")
                append("<description>").append(xmlEscape(trail.link())).append("</description>\n")
                append("<Style><LineStyle><color>%08x</color><width>5</width></LineStyle></Style>\n".format(abgr))
                append("<MultiGeometry>\n")
                course.lines.forEach { line ->
                    append("<LineString><coordinates>")
                    for (i in line.indices step 2) {
                        append("%.6f,%.6f ".format(Locale.ROOT, line[i + 1], line[i]))
                    }
                    append("</coordinates></LineString>\n")
                }
                append("</MultiGeometry></Placemark>\n")
            }
            append("</Document></kml>\n")
        },
    )
    file
}

/** The route on the Waymarked Trails website; its query also lets [trailFromLink] tell the route again. */
fun Trail.link(): String {
    val group = winterSport?.code?.toString() ?: reach?.code.orEmpty()
    val query = listOf("id" to id.toString(), "type" to type, "ref" to ref, "group" to group)
        .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
    return "https://${kind.host}/#route?$query"
}

/** The route a track on the map shows, if it came from the nearby trails; [name] is the track's name. */
fun trailFromLink(name: String, description: String): Trail? {
    val match = Regex("https://([a-z]+\\.waymarkedtrails\\.org)/#route\\?(\\S+)").find(description) ?: return null
    val kind = TrailKind.entries.firstOrNull { it.host == match.groupValues[1] } ?: return null
    val params = match.groupValues[2].split("&").associate {
        it.substringBefore("=") to URLDecoder.decode(it.substringAfter("=", ""), "UTF-8")
    }
    val group = params["group"].orEmpty()
    return Trail(
        kind = kind,
        type = params["type"]?.ifBlank { null } ?: "relation",
        id = params["id"]?.toLongOrNull() ?: return null,
        name = name,
        ref = params["ref"].orEmpty(),
        reach = if (kind == TrailKind.Slopes) null else TrailReach.of(group),
        itinerary = emptyList(),
        winterSport = if (kind == TrailKind.Slopes) WinterSport.of(group.toIntOrNull() ?: 0) else null,
    )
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
            append("<trkpt lat=\"%.6f\" lon=\"%.6f\"/>".format(Locale.ROOT, line[i], line[i + 1]))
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
