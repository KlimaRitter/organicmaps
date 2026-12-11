package app.organicmaps.next

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import app.organicmaps.next.home.Incoming
import app.organicmaps.next.settings.Prefs
import app.organicmaps.next.settings.ThemeMode
import app.organicmaps.next.ui.AppRoot
import app.organicmaps.next.ui.theme.NextTheme
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val sdk = (application as NextApp).sdk
        val initFailed =
            try {
                sdk.init()
                false
            } catch (e: IOException) {
                true
            }
        if (savedInstanceState == null) Incoming.offer(intent)
        val prefs = Prefs(this)
        setContent {
            val dark =
                when (prefs.theme) {
                    ThemeMode.System -> isSystemInDarkTheme()
                    ThemeMode.Light -> false
                    ThemeMode.Dark -> true
                }
            DisposableEffect(dark) {
                val transparent = Color.TRANSPARENT
                val style = if (dark) {
                    SystemBarStyle.dark(
                        transparent,
                    )
                } else {
                    SystemBarStyle.light(transparent, transparent)
                }
                enableEdgeToEdge(style, style)
                onDispose {}
            }
            NextTheme(dark = dark) {
                AppRoot(sdk = sdk, prefs = prefs, dark = dark, initFailed = initFailed)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Incoming.offer(intent)
    }
}
