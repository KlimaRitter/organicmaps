package app.organicmaps.next.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.organicmaps.next.R
import app.organicmaps.next.settings.Prefs
import app.organicmaps.next.ui.theme.Motion
import kotlinx.coroutines.launch

private const val PAGES = 3

/** Three calm pages on first start: what Fernweh is, why it asks for the position, and how maps arrive. */
@Composable
fun Welcome(prefs: Prefs, onDone: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    var locationAsked by remember { mutableStateOf(false) }

    fun next() {
        if (pager.currentPage ==
            PAGES - 1
        ) {
            onDone()
        } else {
            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }
    }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            locationAsked = true
            next()
        }
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDone) { Text(stringResource(R.string.welcome_skip)) }
            }
            HorizontalPager(pager, modifier = Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> Page(
                        art = {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(168.dp)
                                    .shadow(12.dp, RoundedCornerShape(48.dp))
                                    .background(
                                        colorResource(R.color.fernweh_icon_background),
                                        RoundedCornerShape(48.dp),
                                    ),
                            ) {
                                Image(painterResource(R.drawable.ic_fernweh_foreground), null, Modifier.size(240.dp))
                            }
                        },
                        title = stringResource(R.string.welcome_title),
                        body = stringResource(R.string.welcome_body),
                    )
                    1 -> Page(
                        art = { Art(Icons.Outlined.MyLocation) },
                        title = stringResource(R.string.welcome_location_title),
                        body = stringResource(R.string.welcome_location_body),
                    )
                    else -> Page(
                        art = { Art(Icons.Outlined.DownloadForOffline) },
                        title = stringResource(R.string.welcome_maps_title),
                        body = stringResource(R.string.welcome_maps_body),
                    ) {
                        Spacer(Modifier.height(24.dp))
                        SwitchRow(R.string.welcome_maps_auto, prefs.autoDownload, prefs::updateAutoDownload)
                        SwitchRow(
                            R.string.welcome_maps_mobile,
                            prefs.autoDownloadMobile,
                            prefs::updateAutoDownloadMobile,
                            enabled = prefs.autoDownload,
                        )
                    }
                }
            }
            Dots(pager.currentPage)
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp)) {
                val page = pager.currentPage
                val askLocation = page == 1 && !locationAsked &&
                    !granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
                    !granted(Manifest.permission.ACCESS_COARSE_LOCATION)
                Button(
                    onClick = {
                        if (askLocation) {
                            val wanted = mutableListOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                wanted += Manifest.permission.POST_NOTIFICATIONS
                            }
                            permissions.launch(wanted.toTypedArray())
                        } else {
                            next()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(
                        stringResource(
                            when {
                                askLocation -> R.string.welcome_location_allow
                                page == PAGES - 1 -> R.string.welcome_start
                                else -> R.string.welcome_next
                            },
                        ),
                    )
                }
                // Keeps the button in place when the second action is missing.
                TextButton(
                    onClick = ::next,
                    enabled = askLocation,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Text(if (askLocation) stringResource(R.string.welcome_later) else "")
                }
            }
        }
    }
}

@Composable
private fun Page(art: @Composable () -> Unit, title: String, body: String, extra: @Composable () -> Unit = {}) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
    ) {
        art()
        Spacer(Modifier.height(40.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        extra()
    }
}

@Composable
private fun Art(icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(168.dp)
            .shadow(8.dp, CircleShape)
            .background(colors.primaryContainer, CircleShape),
    ) {
        Icon(icon, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(72.dp))
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun Dots(current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth(),
    ) {
        repeat(PAGES) { i ->
            val selected = i == current
            val width by animateDpAsState(if (selected) 24.dp else 8.dp, Motion.standard(), label = "dotWidth")
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                Motion.standard(),
                label = "dotColor",
            )
            Box(Modifier.height(8.dp).width(width).background(color, CircleShape))
        }
    }
}
