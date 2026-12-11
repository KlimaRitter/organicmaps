package app.organicmaps.next.ui

import android.content.Context
import android.text.format.DateFormat
import app.organicmaps.next.R
import app.organicmaps.sdk.settings.UnitLocale
import java.util.Date
import kotlin.math.roundToInt

/** "8 min", "1 h 5 min". */
fun formatDuration(context: Context, seconds: Int): String {
    val minutes = ((seconds + 59) / 60).coerceAtLeast(1)
    return if (minutes < 60) {
        context.getString(R.string.duration_min, minutes)
    } else {
        context.getString(R.string.duration_h_min, minutes / 60, minutes % 60)
    }
}

/** Local clock time [seconds] from now, e.g. "14:32" or "2:32 PM". */
fun formatArrival(context: Context, seconds: Int): String =
    DateFormat.getTimeFormat(context).format(Date(System.currentTimeMillis() + seconds * 1000L))

/** Speed in the user's units, without the unit. */
fun speedValue(metersPerSecond: Double): Int = if (UnitLocale.getUnits() == UnitLocale.UNITS_FOOT) {
    (metersPerSecond * 2.23694).roundToInt()
} else {
    (metersPerSecond * 3.6).roundToInt()
}

fun speedUnit(context: Context): String =
    context.getString(if (UnitLocale.getUnits() == UnitLocale.UNITS_FOOT) R.string.unit_mph else R.string.unit_kmh)
