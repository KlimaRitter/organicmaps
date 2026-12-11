package app.organicmaps.next.place

import app.organicmaps.sdk.editor.OpeningHours
import java.text.DateFormatSymbols
import java.util.Calendar

/** One line of opening hours, e.g. "Mon–Fri" to "09:00—18:00". */
data class HoursRow(val days: String, val hours: String, val isToday: Boolean)

/** Parses OSM opening_hours into readable rows; null when the format isn't understood. */
fun parseOpeningHours(raw: String, allDay: String, closed: String, everyDay: String): List<HoursRow>? {
    if (raw.isBlank()) return null
    val timetables = OpeningHours.nativeTimetablesFromString(raw) ?: return null
    if (timetables.isEmpty()) return null
    // Weekdays follow java.util.Calendar: Sunday is 1.
    val names = DateFormatSymbols.getInstance().shortWeekdays
    val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    val firstDay = Calendar.getInstance().firstDayOfWeek
    fun order(day: Int) = (day - firstDay + 7) % 7

    return timetables.map { table ->
        val days = table.weekdays.sortedBy(::order)
        val shifts = if (table.isFullday) allDay else table.formatOpenShifts(", ").ifEmpty { closed }
        HoursRow(if (days.size == 7) everyDay else formatDays(days, names, ::order), shifts, today in days)
    }
}

/** Collapses consecutive days into ranges: Mon–Fri, Sun. */
private fun formatDays(days: List<Int>, names: Array<String>, order: (Int) -> Int): String {
    val ranges = mutableListOf<List<Int>>()
    for (day in days) {
        val last = ranges.lastOrNull()
        if (last != null && order(day) == order(last.last()) + 1) {
            ranges[ranges.size - 1] = last + day
        } else {
            ranges.add(listOf(day))
        }
    }
    return ranges.joinToString(", ") { range ->
        if (range.size >=
            3
        ) {
            "${names[range.first()]}–${names[range.last()]}"
        } else {
            range.joinToString(", ") { names[it] }
        }
    }
}
