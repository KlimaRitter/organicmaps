package app.organicmaps.next.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.util.ConnectionState

/** Map downloads: the region under the map, the catalogue and live progress. */
class DownloadsModel(private val sdk: OrganicMaps) :
    MapManager.StorageCallback,
    MapManager.CurrentCountryChangedListener {
    private var slot = 0

    /** The region shown on the map, when its map isn't downloaded yet. */
    var currentRegion by mutableStateOf<CountryItem?>(null)
        private set

    /** Whether the region in view still needs its map. */
    val promptVisible: Boolean
        get() =
            currentRegion?.status in
                setOf(
                    CountryItem.STATUS_DOWNLOADABLE,
                    CountryItem.STATUS_FAILED,
                    CountryItem.STATUS_PROGRESS,
                    CountryItem.STATUS_ENQUEUED,
                    CountryItem.STATUS_APPLYING,
                )

    /** Bumped on every status change so lists re-read the catalogue. */
    var version by mutableIntStateOf(0)
        private set

    /** Download progress in 0..1 per region id. */
    val progress = mutableStateMapOf<String, Float>()

    fun attach() {
        slot = MapManager.nativeSubscribe(this)
        MapManager.nativeSubscribeOnCountryChanged(this)
    }

    fun detach() {
        MapManager.nativeUnsubscribe(slot)
        MapManager.nativeUnsubscribeOnCountryChanged()
    }

    override fun onCurrentCountryChanged(countryId: String?) {
        currentRegion = countryId?.takeIf { it.isNotEmpty() }?.let { CountryItem.fill(it) }
    }

    override fun onStatusChanged(data: List<MapManager.StorageCallbackData>) {
        data.forEach { if (it.newStatus != CountryItem.STATUS_PROGRESS) progress.remove(it.countryId) }
        currentRegion?.let { currentRegion = CountryItem.fill(it.id) }
        version++
    }

    override fun onProgress(countryId: String, progress: MapManager.Progress) {
        val total = progress.totalBytes
        if (total > 0) this.progress[countryId] = progress.downloadedBytes.toFloat() / total
    }

    /** Downloaded regions, or the children of [root] in the catalogue. */
    fun list(root: String?): List<CountryItem> {
        val result = mutableListOf<CountryItem>()
        val location = sdk.locationHelper.savedLocation
        val nearby = root != null && CountryItem.isRoot(root) && location != null
        MapManager.nativeListItems(
            root,
            if (nearby) location.latitude else 0.0,
            if (nearby) location.longitude else 0.0,
            nearby,
            root == null,
            result,
        )
        return result
    }

    /** A download waiting for the user to allow mobile data. */
    var pendingCellular by mutableStateOf<(() -> Unit)?>(null)
        private set

    /** Set when a region doesn't fit in the free storage. */
    var noSpace by mutableStateOf(false)
        private set

    /**
     * The engine refuses to download over mobile data until the user allows it (for the next hour), and would
     * report the region as failed instead. Ask first.
     */
    private fun guarded(id: String, action: () -> Unit) {
        if (!MapManager.nativeHasSpaceToDownloadCountry(id)) {
            noSpace = true
            return
        }
        if (ConnectionState.INSTANCE.isMobileConnected && !MapManager.nativeIsDownloadOn3gEnabled()) {
            pendingCellular = action
            return
        }
        action()
    }

    fun allowCellular() {
        MapManager.nativeEnableDownloadOn3g()
        pendingCellular?.invoke()
        pendingCellular = null
    }

    fun dismissDialogs() {
        pendingCellular = null
        noSpace = false
    }

    fun download(id: String) = guarded(id) { MapManager.startDownload(id) }

    fun cancel(id: String) = MapManager.cancel(id)

    fun retry(id: String) = guarded(id) { MapManager.retryDownload(id) }

    fun update(id: String) = guarded(id) { MapManager.startUpdate(id) }

    fun delete(id: String) {
        MapManager.nativeDelete(id)
        version++
    }

    fun updateAll() = CountryItem.getRootId().let { root -> guarded(root) { MapManager.startUpdate(root) } }

    fun updatableCount(): Int = MapManager.nativeGetUpdateInfo(CountryItem.getRootId())?.filesCount ?: 0
}
