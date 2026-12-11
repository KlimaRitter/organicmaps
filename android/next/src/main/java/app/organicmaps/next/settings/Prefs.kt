package app.organicmaps.next.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class ThemeMode { System, Light, Dark }

/** The app's own preferences; engine settings live in the SDK. */
class Prefs(context: Context) {
    private val store = context.getSharedPreferences("next", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeMode.entries[store.getInt("theme", 0).coerceIn(0, 2)])
        private set
    var outdoors by mutableStateOf(store.getBoolean("outdoors", false))
        private set

    fun updateTheme(value: ThemeMode) {
        theme = value
        store.edit { putInt("theme", value.ordinal) }
    }

    fun updateOutdoors(value: Boolean) {
        outdoors = value
        store.edit { putBoolean("outdoors", value) }
    }
}
