package app.organicmaps.next.place

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.PlacePageActivationListener
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.widget.placepage.PlacePageData

/** The place selected on the map. The engine owns the selection; this mirrors it for the sheet. */
class PlaceModel : PlacePageActivationListener {
    var place by mutableStateOf<MapObject?>(null)
        private set

    fun attach() = Framework.nativePlacePageActivationListener(this)

    fun detach() = Framework.nativeRemovePlacePageActivationListener(this)

    override fun onPlacePageActivated(data: PlacePageData) {
        // Tracks and elevation previews are not shown in this app yet.
        place = (data as? MapObject)?.takeUnless { it.isTrack || it.isTrackRecording }
    }

    override fun onPlacePageDeactivated() {
        place = null
    }

    fun close() {
        Framework.nativeDeactivatePopup()
        place = null
    }

    /** Shows the edited bookmark, or closes the card when it was deleted. */
    fun reloadBookmark(id: Long) {
        if (BookmarkManager.INSTANCE.getBookmarkInfo(id) == null) {
            close()
        } else {
            BookmarkManager.INSTANCE.updateBookmarkPlacePage(id)?.let { place = it }
        }
    }

    /** The engine reopens the selection as a bookmark (or a plain place), which updates [place]. */
    fun toggleSaved() {
        val current = place ?: return
        if (current.isBookmark) {
            Framework.nativeDeleteBookmarkFromMapObject()
        } else {
            BookmarkManager.INSTANCE.addNewBookmark(current.lat, current.lon)
        }
    }
}
