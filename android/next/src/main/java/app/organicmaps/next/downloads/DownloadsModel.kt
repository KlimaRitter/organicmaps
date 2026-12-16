package app.organicmaps.next.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import app.organicmaps.next.record.Recording
import app.organicmaps.next.settings.Prefs
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.util.ConnectionState

/** Map downloads: the region under the map, the catalogue and live progress. */
class DownloadsModel(private val sdk: OrganicMaps, private val prefs: Prefs, val leases: MapLeases) :
    MapManager.StorageCallback,
    MapManager.CurrentCountryChangedListener {
    private var slot = 0

    /**
     * The region shown on the map, when its map isn't downloaded yet. CountryItem equals by id only, so a re-read
     * of the same region with a new status must still count as a change.
     */
    var currentRegion by mutableStateOf<CountryItem?>(null, neverEqualPolicy())
        private set

    /** Whether the region in view is loading its map or failed to; a missing map tears the map open instead. */
    val promptVisible: Boolean
        get() =
            currentRegion?.status in
                setOf(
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
        sweep()
    }

    /** Silently drops borrowed maps that ran out; never under a running recording, which may need them. */
    private fun sweep() {
        if (Recording.active) return
        leases.expired().forEach { id ->
            when (CountryItem.fill(id).status) {
                CountryItem.STATUS_DONE, CountryItem.STATUS_UPDATABLE -> {
                    MapManager.nativeDelete(id)
                    leases.release(id)
                }

                CountryItem.STATUS_DOWNLOADABLE, CountryItem.STATUS_FAILED -> leases.release(id)

                // A download or update still running keeps its lease until the next start.
                else -> Unit
            }
        }
        version++
    }

    /** The region the map tears open for, to choose between keeping and borrowing it. */
    var choosing by mutableStateOf<CountryItem?>(null)
        private set

    /** The download whose progress runs along the seam of the map, after the choice. */
    var seam by mutableStateOf<String?>(null)
        private set

    fun choose(id: String) {
        choosing = CountryItem.fill(id)
    }

    fun closeChoice() {
        choosing = null
    }

    fun clearSeam() {
        seam = null
    }

    fun detach() {
        MapManager.nativeUnsubscribe(slot)
        MapManager.nativeUnsubscribeOnCountryChanged()
    }

    /** Regions already tried automatically, so a failure isn't retried on every pan. */
    private val autoTried = mutableSetOf<String>()

    override fun onCurrentCountryChanged(countryId: String?) {
        currentRegion = countryId?.takeIf { it.isNotEmpty() }?.let { CountryItem.fill(it) }
        countryId?.let(leases::touch)
        currentRegion?.let(::autoDownload)
    }

    /** The engine names a region only once the map is zoomed in on it, so this never pulls whole continents. */
    private fun autoDownload(region: CountryItem) {
        if (!prefs.autoDownload || region.status != CountryItem.STATUS_DOWNLOADABLE || !autoTried.add(region.id)) return
        val connection = ConnectionState.INSTANCE
        val allowed = connection.isWifiConnected || (connection.isMobileConnected && prefs.autoDownloadMobile)
        if (!allowed || !MapManager.nativeHasSpaceToDownloadCountry(region.id)) return
        if (connection.isMobileConnected) MapManager.nativeEnableDownloadOn3g()
        // Maps the app fetches by itself are borrowed, so panning around never fills the phone for good.
        leases.lease(region.id)
        MapManager.startDownload(region.id)
        refresh()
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

    /** The single regions of [top] on the device, down through its subgroups; [top] itself when it has none. */
    fun downloadedLeaves(top: CountryItem): List<CountryItem> {
        if (!top.isExpandable) return listOf(top)
        val children = mutableListOf<CountryItem>()
        MapManager.nativeListItems(top.id, 0.0, 0.0, false, true, children)
        return children.flatMap(::downloadedLeaves)
    }

    /** Regions the map has already torn open for, so panning back and forth asks only once. */
    private val offered = mutableSetOf<String>()

    /** Tears the map open for the region in view when its map is missing, once per region. */
    fun offerCurrent() {
        val region = currentRegion?.let { CountryItem.fill(it.id) } ?: return
        // Read afresh: an automatic download may have started since the region came into view.
        if (region.status != CountryItem.STATUS_DOWNLOADABLE || choosing != null || !offered.add(region.id)) return
        choose(region.id)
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
        refresh()
    }

    fun allowCellular() {
        MapManager.nativeEnableDownloadOn3g()
        pendingCellular?.invoke()
        pendingCellular = null
        refresh()
    }

    /**
     * The engine reports nothing while it fetches the server list before the first download, but the region is
     * already queued: re-read it so the tap shows at once.
     */
    private fun refresh() {
        currentRegion?.let { currentRegion = CountryItem.fill(it.id) }
        version++
    }

    fun dismissDialogs() {
        pendingCellular = null
        noSpace = false
    }

    /** Downloads [id] for good; a borrowed map that is downloaded again this way stays. */
    fun download(id: String) = guarded(id) {
        leases.release(id)
        seam = id
        MapManager.startDownload(id)
    }

    /** Downloads [id] on loan: it deletes itself [MapLeases.LEASE_DAYS] days after the region was last in view. */
    fun borrow(id: String) = guarded(id) {
        leases.lease(id)
        seam = id
        MapManager.startDownload(id)
    }

    /** Turns a borrowed map into one that stays. */
    fun keep(id: String) {
        leases.release(id)
        version++
    }

    fun cancel(id: String) {
        MapManager.cancel(id)
        refresh()
    }

    fun retry(id: String) = guarded(id) { MapManager.retryDownload(id) }

    fun update(id: String) = guarded(id) { MapManager.startUpdate(id) }

    fun delete(id: String) {
        MapManager.nativeDelete(id)
        leases.release(id)
        version++
    }

    fun updateAll() = CountryItem.getRootId().let { root -> guarded(root) { MapManager.startUpdate(root) } }

    fun updatableCount(): Int = MapManager.nativeGetUpdateInfo(CountryItem.getRootId())?.filesCount ?: 0
}
