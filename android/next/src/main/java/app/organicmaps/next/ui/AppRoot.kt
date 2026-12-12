package app.organicmaps.next.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SdCardAlert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.next.home.HomeScreen
import app.organicmaps.next.home.Welcome
import app.organicmaps.next.settings.Prefs
import app.organicmaps.next.ui.theme.Motion
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.settings.UnitLocale

@Composable
fun AppRoot(sdk: OrganicMaps, prefs: Prefs, dark: Boolean, initFailed: Boolean) {
    if (initFailed) {
        CenteredMessage(
            icon = {
                Icon(Icons.Outlined.SdCardAlert, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.error)
            },
            title = stringResource(R.string.init_failed_title),
            body = stringResource(R.string.init_failed_body),
        )
        return
    }

    if (!prefs.welcomed) {
        Welcome(prefs, onDone = prefs::markWelcomed)
        return
    }

    var ready by remember { mutableStateOf(false) }
    DisposableEffect(sdk) {
        val task =
            Runnable {
                UnitLocale.initializeCurrentUnits()
                ready = true
            }
        sdk.mapsReadiness.runWhenReady(task)
        onDispose { sdk.mapsReadiness.cancel(task) }
    }

    Crossfade(ready, animationSpec = Motion.standard(), label = "root") { isReady ->
        if (isReady) {
            HomeScreen(sdk, prefs, dark)
        } else {
            CenteredMessage(
                icon = { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) },
                title = stringResource(R.string.loading_maps),
            )
        }
    }
}

@Composable
private fun CenteredMessage(icon: @Composable () -> Unit, title: String, body: String? = null) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 40.dp),
        ) {
            icon()
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (body != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
