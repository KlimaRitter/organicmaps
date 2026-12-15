package app.organicmaps.next.place

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.next.route.Trail
import app.organicmaps.next.route.trailFromLink
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.PlacePageActivationListener
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.bookmarks.data.Track
import app.organicmaps.sdk.widget.placepage.PlacePageData

/** The place selected on the map. The engine owns the selection; this mirrors it for the sheet. */
class PlaceModel : PlacePageActivationListener {
    var place by mutableStateOf<MapObject?>(null)
        private set

    /** A route from the nearby trails, when its track on the map is selected. */
    var trail by mutableStateOf<Trail?>(null)
        private set

    fun attach() = Framework.nativePlacePageActivationListener(this)

    fun detach() = Framework.nativeRemovePlacePageActivationListener(this)

    override fun onPlacePageActivated(data: PlacePageData) {
        // Tracks and elevation previews are not shown in this app yet.
        place = (data as? MapObject)?.takeUnless { it.isTrack || it.isTrackRecording }
        trail = (data as? Track)?.let { trailFromLink(it.name, it.description) }
    }

    override fun onPlacePageDeactivated() {
        place = null
        trail = null
    }

    fun close() {
        Framework.nativeDeactivatePopup()
        place = null
        trail = null
    }

    /** Shows the edited bookmark, or closes the card when it was deleted. */
    fun reloadBookmark(id: Long) {
        if (BookmarkManager.INSTANCE.getBookmarkInfo(id) == null) {
            close()
        } else {
            BookmarkManager.INSTANCE.updateBookmarkPlacePage(id)?.let { place = it }
        }
    }

    /** Removes the shown bookmark; the engine reopens the selection as a plain place. */
    fun unsave() {
        if (place?.isBookmark == true) Framework.nativeDeleteBookmarkFromMapObject()
    }

    /** Saves the shown place into [listId]; the engine reopens the selection as a bookmark. */
    fun save(listId: Long) {
        val current = place ?: return
        if (current.isBookmark) return
        val manager = BookmarkManager.INSTANCE
        val bookmark = manager.addNewBookmark(current.lat, current.lon) ?: return
        // A move also makes the list the next default.
        if (bookmark.categoryId != listId) {
            manager.getBookmarkInfo(bookmark.bookmarkId)?.changeCategory(listId)
            reloadBookmark(bookmark.bookmarkId)
        }
    }
}
