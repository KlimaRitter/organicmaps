package app.organicmaps.next.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class ThemeMode { System, Light, Dark }

enum class MapStylePreference { Standard, Outdoors, Winter }

/** The app's own preferences; engine settings live in the SDK. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("next", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeMode.entries[store.getInt("theme", 0).coerceIn(0, 2)])
        private set
    var mapStyle by mutableStateOf(
        MapStylePreference.entries[
            store.getInt("map_style", if (store.getBoolean("outdoors", false)) 1 else 0)
                .coerceIn(0, MapStylePreference.entries.size - 1),
        ],
    )
        private set

    /** Load the map of the region in view by itself, so the app feels online. */
    var autoDownload by mutableStateOf(store.getBoolean("auto_download", true))
        private set
    var autoDownloadMobile by mutableStateOf(store.getBoolean("auto_download_mobile", false))
        private set

    /** Forecast along walking and cycling routes from Open-Meteo; off until the user turns it on. */
    var routeWeather by mutableStateOf(store.getBoolean("route_weather", false))
        private set

    var weatherOnMap by mutableStateOf(store.getBoolean("weather_on_map", false))
        private set

    fun updateWeatherOnMap(value: Boolean) {
        weatherOnMap = value
        store.edit { putBoolean("weather_on_map", value) }
    }

    /** While navigating, the map turns with the compass instead of the travel direction. */
    var navHeadingCompass by mutableStateOf(store.getBoolean("nav_heading_compass", false))
        private set

    fun updateNavHeadingCompass(value: Boolean) {
        navHeadingCompass = value
        store.edit { putBoolean("nav_heading_compass", value) }
    }

    /** Stops are put in the order with the shortest way whenever they change. */
    var autoStopOrder by mutableStateOf(store.getBoolean("auto_stop_order", false))
        private set

    fun updateAutoStopOrder(value: Boolean) {
        autoStopOrder = value
        store.edit { putBoolean("auto_stop_order", value) }
    }

    fun updateRouteWeather(value: Boolean) {
        routeWeather = value
        store.edit { putBoolean("route_weather", value) }
    }

    fun updateAutoDownload(value: Boolean) {
        autoDownload = value
        store.edit { putBoolean("auto_download", value) }
    }

    fun updateAutoDownloadMobile(value: Boolean) {
        autoDownloadMobile = value
        store.edit { putBoolean("auto_download_mobile", value) }
    }

    /** The welcome pages were seen once. */
    var welcomed by mutableStateOf(store.getBoolean("welcomed", false))
        private set

    fun markWelcomed() {
        welcomed = true
        store.edit { putBoolean("welcomed", true) }
    }

    fun updateTheme(value: ThemeMode) {
        theme = value
        store.edit { putInt("theme", value.ordinal) }
    }

    fun updateMapStyle(value: MapStylePreference) {
        mapStyle = value
        store.edit {
            putInt("map_style", value.ordinal)
            remove("outdoors")
        }
    }
}
