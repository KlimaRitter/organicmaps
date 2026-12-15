package app.organicmaps.next.route

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    data class Ready(val trails: List<Trail>) : NearbyTrails

    data object Failed : NearbyTrails
}

// About ten kilometres around the user. Rounding to a grid keeps the exact position on the phone.
private const val RADIUS_M = 10_000.0
private const val GRID_DEG = 0.05
private const val LIMIT = 40
private const val EARTH_RADIUS_M = 6_378_137.0
private const val TIMEOUT_MS = 10_000

/** Waymarked routes that cross the area around [lat], [lon]; the most important first, as the server ranks them. */
suspend fun loadNearbyTrails(kind: TrailKind, lat: Double, lon: Double): NearbyTrails = withContext(Dispatchers.IO) {
    runCatching {
        val centerLat = (lat / GRID_DEG).roundToInt() * GRID_DEG
        val centerLon = (lon / GRID_DEG).roundToInt() * GRID_DEG
        val dLat = RADIUS_M / 111_320.0
        val dLon = RADIUS_M / (111_320.0 * cos(centerLat * PI / 180))
        // The API takes the box in Web Mercator metres, like the map on the website.
        val bbox = listOf(
            mercatorX(centerLon - dLon),
            mercatorY(centerLat - dLat),
            mercatorX(centerLon + dLon),
            mercatorY(centerLat + dLat),
        ).joinToString(",") { it.roundToInt().toString() }
        val body = fetch("https://${kind.host}/api/v1/list/by_area?bbox=$bbox&limit=$LIMIT")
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
        NearbyTrails.Ready(trails)
    }.getOrDefault(NearbyTrails.Failed)
}

/** Downloads the route as a GPX file into [dir], named after it so the saved list gets a readable name. */
suspend fun downloadTrailGpx(trail: Trail, dir: File): File? = withContext(Dispatchers.IO) {
    runCatching {
        val gpx = fetch("https://${trail.kind.host}/api/v1/details/${trail.type}/${trail.id}/geometry/gpx")
        check(gpx.contains("<gpx")) { "Not a GPX file" }
        val title = trail.name.ifBlank { trail.ref }.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80)
        File(dir, "${title.ifBlank { "trail-${trail.id}" }}.gpx").apply {
            parentFile?.mkdirs()
            writeText(gpx)
        }
    }.getOrNull()
}

private fun mercatorX(lon: Double) = EARTH_RADIUS_M * lon * PI / 180

private fun mercatorY(lat: Double) = EARTH_RADIUS_M * ln(tan(PI / 4 + lat * PI / 360))

private fun fetch(url: String): String {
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
