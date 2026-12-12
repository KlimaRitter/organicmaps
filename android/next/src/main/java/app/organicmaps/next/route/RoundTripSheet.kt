package app.organicmaps.next.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.organicmaps.next.R
import app.organicmaps.sdk.Router
import kotlin.math.roundToInt

/** Lengths that suit each way of travel: from, to and a sensible first choice, in kilometres. */
private data class LengthRange(val min: Float, val max: Float, val start: Float, val step: Float)

private val Ranges =
    mapOf(
        Router.Pedestrian to LengthRange(2f, 30f, 8f, 1f),
        Router.Bicycle to LengthRange(10f, 150f, 40f, 5f),
        Router.Vehicle to LengthRange(20f, 300f, 80f, 10f),
    )

private val Profiles =
    listOf(
        Triple(Router.Pedestrian, Icons.AutoMirrored.Outlined.DirectionsWalk, R.string.mode_walk),
        Triple(Router.Bicycle, Icons.AutoMirrored.Outlined.DirectionsBike, R.string.mode_bike),
        Triple(Router.Vehicle, Icons.Outlined.DirectionsCar, R.string.mode_car),
    )

private val Directions =
    listOf(
        0.0 to R.string.dir_n,
        45.0 to R.string.dir_ne,
        90.0 to R.string.dir_e,
        135.0 to R.string.dir_se,
        180.0 to R.string.dir_s,
        225.0 to R.string.dir_sw,
        270.0 to R.string.dir_w,
        315.0 to R.string.dir_nw,
    )

/** How long and which way: the two wishes a loop starts from. Plans from the current position. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoundTripSheet(onDismiss: () -> Unit, onPlan: (meters: Double, bearing: Double?, router: Router) -> Unit) {
    val context = LocalContext.current
    var router by rememberSaveable { mutableStateOf(Router.Pedestrian) }
    val range = Ranges.getValue(router)
    var km by remember(router) { mutableFloatStateOf(range.start) }
    var bearing by rememberSaveable { mutableStateOf<Double?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Text(stringResource(R.string.round_trip), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.round_trip_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(20.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Profiles.forEachIndexed { i, (value, icon, label) ->
                    SegmentedButton(
                        selected = router == value,
                        onClick = { router = value },
                        shape = SegmentedButtonDefaults.itemShape(i, Profiles.size),
                        icon = {},
                        label = { Icon(icon, stringResource(label), Modifier.size(20.dp)) },
                    )
                }
            }

            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 24.dp)) {
                Text(stringResource(R.string.round_trip_length), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                Text(
                    formatLength(km * 1000.0, context),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val steps = ((range.max - range.min) / range.step).roundToInt() - 1
            Slider(
                value = km,
                onValueChange = { km = it },
                valueRange = range.min..range.max,
                steps = steps,
            )

            Text(
                stringResource(R.string.round_trip_direction),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = bearing == null,
                    onClick = { bearing = null },
                    label = { Text(stringResource(R.string.round_trip_any)) },
                    leadingIcon = { Icon(Icons.Outlined.Casino, null, Modifier.size(18.dp)) },
                    shape = RoundedCornerShape(12.dp),
                )
                Directions.forEach { (value, label) ->
                    FilterChip(
                        selected = bearing == value,
                        onClick = { bearing = value },
                        label = { Text(stringResource(label)) },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onPlan(km * 1000.0, bearing, router) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Outlined.Loop, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.round_trip_plan))
            }
        }
    }
}
