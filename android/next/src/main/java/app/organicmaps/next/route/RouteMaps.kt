package app.organicmaps.next.route

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.downloader.MapManager
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

// Regions are far larger than this, so checking a point every few kilometres finds them all.
private const val SAMPLE_STEP_M = 3000.0

/** The maps a route crosses, and whether each is on the phone and up to date. */
class RouteMaps(private val onAllReady: () -> Unit) : MapManager.StorageCallback {
    var maps by mutableStateOf<List<CountryItem>>(emptyList())
        private set

    /** Maps still to download or update. */
    var pending by mutableStateOf<List<CountryItem>>(emptyList())
        private set
    var remainingBytes by mutableLongStateOf(0L)
        private set

    /** Overall download progress in percent while [downloading]. */
    var progress by mutableIntStateOf(0)
        private set

    val downloading get() = pending.any { it.status in Busy }

    private var slot = 0

    fun attach() {
        if (slot == 0) slot = MapManager.nativeSubscribe(this)
        reload()
    }

    fun detach() {
        if (slot != 0) MapManager.nativeUnsubscribe(slot)
        slot = 0
    }

    /** The maps along the built route. */
    fun loadAlongRoute() {
        val points = Framework.nativeGetRouteJunctionPoints(Double.MAX_VALUE)
        if (points.isNullOrEmpty()) {
            clear()
            return
        }
        val ids = LinkedHashSet<String>()
        var lastLat = Double.NaN
        var lastLon = Double.NaN
        points.forEachIndexed { i, point ->
            val far = lastLat.isNaN() ||
                hypot(
                    (point.mLat - lastLat) * 111_320.0,
                    (point.mLon - lastLon) * 111_320.0 * cos(point.mLat * PI / 180),
                ) > SAMPLE_STEP_M
            if (far || i == points.lastIndex) {
                MapManager.nativeFindCountry(point.mLat, point.mLon)?.let(ids::add)
                lastLat = point.mLat
                lastLon = point.mLon
            }
        }
        show(ids.toList())
    }

    /** Shows exactly these maps, e.g. those a failed build is missing. */
    fun show(ids: List<String>) {
        maps = ids.map { CountryItem.fill(it) }
        reload()
    }

    fun clear() = show(emptyList())

    fun download() {
        pending.forEach {
            when (it.status) {
                CountryItem.STATUS_UPDATABLE -> MapManager.startUpdate(it.id)
                CountryItem.STATUS_FAILED -> MapManager.retryDownload(it.id)
                CountryItem.STATUS_DOWNLOADABLE, CountryItem.STATUS_PARTLY -> MapManager.startDownload(it.id)
            }
        }
    }

    private fun reload() {
        maps = maps.map { CountryItem.fill(it.id) }
        pending = maps.filter { it.status != CountryItem.STATUS_DONE }
        val ids = pending.map { it.id }.toTypedArray()
        remainingBytes = if (ids.isEmpty()) 0 else MapManager.nativeGetRemainingDownloadSize(ids, true)
        progress = if (ids.isEmpty()) 0 else MapManager.getOverallProgress(ids)
    }

    override fun onStatusChanged(data: List<MapManager.StorageCallbackData>) {
        if (maps.none { map -> data.any { it.countryId == map.id } }) return
        val wasPending = pending.isNotEmpty()
        reload()
        if (wasPending && pending.isEmpty()) onAllReady()
    }

    override fun onProgress(countryId: String, progress: MapManager.Progress) {
        if (pending.any { it.id == countryId }) {
            this.progress = MapManager.getOverallProgress(pending.map { it.id }.toTypedArray())
        }
    }

    private companion object {
        val Busy = setOf(CountryItem.STATUS_PROGRESS, CountryItem.STATUS_ENQUEUED, CountryItem.STATUS_APPLYING)
    }
}
