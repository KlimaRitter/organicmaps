package app.organicmaps.next.search

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.search.SearchEngine
import app.organicmaps.sdk.search.SearchListener
import app.organicmaps.sdk.search.SearchRecents
import app.organicmaps.sdk.search.SearchResult
import app.organicmaps.sdk.util.Language

/** A search result together with its index in the engine's snapshot, which showResult() needs. */
data class Hit(val index: Int, val result: SearchResult)

/**
 * Runs interactive searches: results come back as a list and as pins on the map.
 * Only callbacks for the latest request are applied.
 */
class SearchModel(private val context: Context, private val sdk: OrganicMaps) : SearchListener {
    var query by mutableStateOf("")
        private set
    var hits by mutableStateOf<List<Hit>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var openNowOnly by mutableStateOf(false)
    var recents by mutableStateOf<List<String>>(emptyList())
        private set

    private var timestamp = 0L

    val visibleHits: List<Hit>
        get() =
            if (openNowOnly) {
                hits.filter { it.result.description?.openNow == SearchResult.OPEN_NOW_YES }
            } else {
                hits
            }

    fun attach() {
        SearchEngine.INSTANCE.addListener(this)
        refreshRecents()
    }

    fun detach() {
        SearchEngine.INSTANCE.removeListener(this)
        timestamp = 0
        searching = false
    }

    fun search(text: String, isCategory: Boolean = false) {
        query = text
        if (text.isBlank()) {
            clear()
            return
        }
        timestamp = System.nanoTime()
        searching = true
        val location = sdk.locationHelper.savedLocation
        SearchEngine.INSTANCE.searchInteractive(
            text,
            isCategory,
            Language.getKeyboardLocale(context),
            timestamp,
            true,
            location != null,
            location?.latitude ?: 0.0,
            location?.longitude ?: 0.0,
        )
    }

    fun clear() {
        query = ""
        hits = emptyList()
        searching = false
        timestamp = 0
        SearchEngine.INSTANCE.cancel()
    }

    /** Centers the map on a result and remembers the query. */
    fun show(hit: Hit) {
        if (query.isNotBlank()) SearchRecents.add(query.trim(), context)
        SearchEngine.INSTANCE.showResult(hit.index)
        refreshRecents()
    }

    fun showAllOnMap() {
        if (query.isNotBlank()) SearchRecents.add(query.trim(), context)
        SearchEngine.INSTANCE.updateViewportWithLastResults()
    }

    fun refreshRecents() {
        SearchRecents.refresh()
        recents = (0 until SearchRecents.getSize()).map { SearchRecents.get(it) }
    }

    override fun onResultsUpdate(results: Array<SearchResult>, timestamp: Long) {
        if (timestamp != this.timestamp) return
        hits = results.mapIndexed { i, r -> Hit(i, r) }.filter { it.result.type == SearchResult.TYPE_RESULT }
    }

    override fun onResultsEnd(timestamp: Long) {
        if (timestamp != this.timestamp) return
        searching = false
    }
}
