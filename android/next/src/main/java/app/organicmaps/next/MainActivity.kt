package app.organicmaps.next

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
        setContent {
            NextTheme {
                AppRoot(sdk = sdk, initFailed = initFailed)
            }
        }
    }
}
