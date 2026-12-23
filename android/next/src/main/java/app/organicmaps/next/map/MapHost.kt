package app.organicmaps.next.map

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.organicmaps.next.settings.MapStylePreference
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.MapController
import app.organicmaps.sdk.MapRenderingListener
import app.organicmaps.sdk.MapStyle
import app.organicmaps.sdk.MapView
import app.organicmaps.sdk.OrganicMaps
import java.lang.ref.WeakReference

/** The map's surface, so overlays can take a still picture of it. */
object MapSurface {
    private var view = WeakReference<MapView>(null)

    internal fun bind(mapView: MapView) {
        view = WeakReference(mapView)
    }

    /** Copies what the map shows right now; [onResult] gets null when there is nothing to copy. */
    fun snapshot(onResult: (Bitmap?) -> Unit) {
        val mapView = view.get()
        if (mapView == null || mapView.width == 0 || mapView.height == 0 || !mapView.holder.surface.isValid) {
            onResult(null)
            return
        }
        val bitmap = Bitmap.createBitmap(mapView.width, mapView.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(mapView, bitmap, { result ->
            onResult(if (result == PixelCopy.SUCCESS) bitmap else null)
        }, Handler(Looper.getMainLooper()))
    }
}

/**
 * Pixels the UI covers, as engine widget offsets: compass from the top-right, ruler and copyright from the
 * bottom-left. [arrowBottom] keeps the navigation arrow clear of the bottom card.
 */
data class MapWidgetInsets(
    val compassRight: Int,
    val compassTop: Int,
    val bottomLeft: Int,
    val bottom: Int,
    val arrowBottom: Int,
)

fun mapStyleFor(dark: Boolean, style: MapStylePreference, vehicle: Boolean): MapStyle = when {
    vehicle && dark -> MapStyle.VehicleDark
    vehicle -> MapStyle.VehicleClear
    style == MapStylePreference.Winter && dark -> MapStyle.WinterDark
    style == MapStylePreference.Winter -> MapStyle.WinterClear
    style == MapStylePreference.Outdoors && dark -> MapStyle.OutdoorsDark
    style == MapStylePreference.Outdoors -> MapStyle.OutdoorsClear
    dark -> MapStyle.Dark
    else -> MapStyle.Clear
}

/** The map surface. It stays composed for the whole session; screens slide over it. */
@Composable
fun MapHost(sdk: OrganicMaps, style: MapStyle, widgetInsets: MapWidgetInsets, modifier: Modifier = Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { arrayOfNulls<MapController>(1) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            MapStyle.mark(style)
            val view = MapView(context)
            MapSurface.bind(view)
            // The controller must exist before the view is attached to a window.
            val controller = MapController(view, sdk.locationHelper, object : MapRenderingListener {}, null, false)
            lifecycleOwner.lifecycle.addObserver(controller)
            holder[0] = controller
            view
        },
        update = {
            holder[0]?.let { controller ->
                controller.updateCompassOffset(widgetInsets.compassRight, widgetInsets.compassTop)
                controller.updateBottomWidgetsOffset(widgetInsets.bottomLeft, widgetInsets.bottom)
                controller.updateMyPositionRoutingOffset(widgetInsets.arrowBottom)
            }
        },
    )

    LaunchedEffect(style) {
        if (Map.isEngineCreated() && MapStyle.get() != style) MapStyle.set(style)
    }
}
