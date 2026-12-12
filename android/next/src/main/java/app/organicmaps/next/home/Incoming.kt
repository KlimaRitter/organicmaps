package app.organicmaps.next.home

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import app.organicmaps.next.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.api.RequestType
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.util.StorageUtils
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A place, route or file another app handed over; it waits here until the map can take it. */
object Incoming {
    var intent by mutableStateOf<Intent?>(null)
        private set

    fun offer(intent: Intent?) {
        if (intent == null || intent.action == Intent.ACTION_MAIN) return
        this.intent = intent
    }

    fun consume() {
        intent = null
    }
}

/** What the map should show after an intent was handled. */
sealed interface IncomingResult {
    data object Map : IncomingResult

    data class Search(val query: String) : IncomingResult

    data object Imported : IncomingResult

    data object Nothing : IncomingResult
}

/** Opens the place, route, search or file in [intent]; links need the map engine, so this waits for it. */
suspend fun handleIncoming(context: Context, intent: Intent): IncomingResult {
    streams(intent)?.let { uris ->
        importFiles(context, uris)
        return IncomingResult.Imported
    }
    val uri = intent.data ?: return IncomingResult.Nothing
    repeat(50) {
        if (Map.isEngineCreated()) return@repeat
        delay(100)
    }
    return when (Framework.nativeParseAndSetApiUrl(uri.toString())) {
        RequestType.MAP -> {
            Map.executeMapApiRequest()
            IncomingResult.Map
        }
        RequestType.ROUTE -> {
            val data = Framework.nativeGetParsedRoutingData()
            val from = data.mPoints[0]
            val to = data.mPoints[1]
            RoutingController.get().prepare(
                MapObject.createMapObject(MapObject.API_POINT, from.mName, "", from.mLat, from.mLon),
                MapObject.createMapObject(MapObject.API_POINT, to.mName, "", to.mLat, to.mLon),
                data.mRouterType,
            )
            IncomingResult.Map
        }
        RequestType.SEARCH -> {
            val request = Framework.nativeGetParsedSearchRequest()
            Framework.nativeGetParsedCenterLatLon()?.let {
                Framework.nativeStopLocationFollow()
                Framework.nativeSetViewportCenter(it[0], it[1], 16)
            }
            IncomingResult.Search(request.mQuery)
        }
        else -> IncomingResult.Nothing
    }
}

// Files arrive as the data of a view or as streams of a share; links are left to the parser.
private fun streams(intent: Intent): List<Uri>? {
    val uris = when (intent.action) {
        Intent.ACTION_VIEW -> listOfNotNull(intent.data)
        Intent.ACTION_SEND -> listOfNotNull(
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
        )
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }
    val files = uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT || it.scheme == ContentResolver.SCHEME_FILE }
    return files.takeIf { it.isNotEmpty() }
}

/** Imports GPX, KML and KMZ files into the saved lists; the lists refresh once the engine has read them. */
suspend fun importFiles(context: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    Toast.makeText(context, R.string.import_started, Toast.LENGTH_SHORT).show()
    val tempDir = File(StorageUtils.getTempPath(context))
    val resolver = context.contentResolver
    withContext(Dispatchers.IO) { BookmarkManager.INSTANCE.importBookmarksFiles(resolver, uris, tempDir) }
}
