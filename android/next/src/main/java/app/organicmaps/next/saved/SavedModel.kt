package app.organicmaps.next.saved

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.DataChangedListener

data class SavedList(val id: Long, val name: String, val places: Int, val tracks: Int, val visible: Boolean)

data class SavedPlace(
    val id: Long,
    val name: String,
    val type: String,
    val address: String,
    val color: Int,
    val iconRes: Int,
    val lat: Double,
    val lon: Double,
)

data class SavedTrack(val id: Long, val name: String, val meters: Double, val color: Int)

/** Bookmark lists, refreshed whenever the engine reports a change. */
class SavedModel :
    DataChangedListener,
    BookmarkManager.BookmarksLoadingListener {
    private val manager = BookmarkManager.INSTANCE

    var lists by mutableStateOf<List<SavedList>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set

    /** Bumped on every change so open list screens re-read their places. */
    var version by mutableIntStateOf(0)
        private set

    fun attach() {
        manager.addCategoriesUpdatesListener(this)
        manager.addLoadingListener(this)
        loading = manager.isAsyncBookmarksLoadingInProgress
        refresh()
    }

    fun detach() {
        manager.removeCategoriesUpdatesListener(this)
        manager.removeLoadingListener(this)
    }

    override fun onChanged() = refresh()

    override fun onBookmarksLoadingStarted() {
        loading = true
    }

    override fun onBookmarksLoadingFinished() {
        loading = false
        refresh()
    }

    private fun refresh() {
        lists =
            manager.categories.map {
                SavedList(it.id, it.name, it.bookmarksCount, it.tracksCount, it.isVisible)
            }
        version++
    }

    fun places(listId: Long): List<SavedPlace> {
        val category = manager.getCategoryById(listId)
        return (0 until category.bookmarksCount).mapNotNull { i ->
            val id = category.getBookmarkIdByPosition(i)
            val info = manager.getBookmarkInfo(id) ?: return@mapNotNull null
            SavedPlace(
                id,
                info.name,
                info.featureType,
                info.address,
                info.icon.argb(),
                info.icon.resId,
                info.lat,
                info.lon,
            )
        }
    }

    fun tracks(listId: Long): List<SavedTrack> {
        val category = manager.getCategoryById(listId)
        return (0 until category.tracksCount).map { i ->
            val track = manager.getTrack(category.getTrackIdByPosition(i))
            val length = track.trackStatistics?.length ?: 0.0
            SavedTrack(track.trackId, track.name, length, track.color)
        }
    }

    fun deleteTrack(trackId: Long) = manager.deleteTrack(trackId)

    fun create(name: String) {
        if (name.isNotBlank()) manager.createCategory(name.trim())
    }

    fun rename(listId: Long, name: String) {
        if (name.isNotBlank()) manager.getCategoryById(listId).name = name.trim()
        refresh()
    }

    fun toggleVisible(listId: Long) {
        manager.getCategoryById(listId).toggleVisibility()
        refresh()
    }

    fun deleteList(listId: Long) {
        manager.deleteCategory(listId)
    }

    fun deletePlace(placeId: Long) {
        manager.deleteBookmark(placeId)
    }

    fun showPlace(placeId: Long) = manager.showBookmarkOnMap(placeId)

    fun showList(listId: Long) = manager.showBookmarkCategoryOnMap(listId)
}
