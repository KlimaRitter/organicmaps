package app.organicmaps.next.route

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.organicmaps.next.R
import kotlin.math.roundToInt

/** Length of the loop, tuned right on the planned route: letting go of the slider draws the loop anew. */
@Composable
fun RoundTripLength(trip: RoundTrip, onResize: (meters: Double) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val range = lengthRange(trip.router)
    var km by remember(trip.meters, trip.router) {
        mutableFloatStateOf((trip.meters / 1000).toFloat().coerceIn(range.min, range.max))
    }
    val description = stringResource(R.string.round_trip_length)
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.round_trip_from_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                formatLength(km * 1000.0, context),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = km,
            onValueChange = { km = it },
            onValueChangeFinished = { onResize(km * 1000.0) },
            valueRange = range.min..range.max,
            steps = ((range.max - range.min) / range.step).roundToInt() - 1,
            modifier = Modifier.semantics { contentDescription = description },
        )
        Row {
            Text(
                formatLength(range.min * 1000.0, context),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                formatLength(range.max * 1000.0, context),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
