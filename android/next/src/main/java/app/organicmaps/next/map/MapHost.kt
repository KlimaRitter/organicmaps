package app.organicmaps.next.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.MapController
import app.organicmaps.sdk.MapRenderingListener
import app.organicmaps.sdk.MapStyle
import app.organicmaps.sdk.MapView
import app.organicmaps.sdk.OrganicMaps

/** Engine widget offsets in screen pixels: compass from the top-right, ruler and copyright from the bottom-left. */
/** Pixels the UI covers; [arrowBottom] keeps the navigation arrow clear of the bottom card. */
data class MapWidgetInsets(
    val compassRight: Int,
    val compassTop: Int,
    val bottomLeft: Int,
    val bottom: Int,
    val arrowBottom: Int,
)

fun mapStyleFor(dark: Boolean, outdoors: Boolean, vehicle: Boolean): MapStyle = when {
    vehicle && dark -> MapStyle.VehicleDark
    vehicle -> MapStyle.VehicleClear
    outdoors && dark -> MapStyle.OutdoorsDark
    outdoors -> MapStyle.OutdoorsClear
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
