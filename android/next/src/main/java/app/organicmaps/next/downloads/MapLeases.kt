package app.organicmaps.next.downloads

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.content.edit
import java.util.concurrent.TimeUnit

/**
 * Borrowed maps: regions that delete themselves once nobody has looked at them for [LEASE_DAYS] days.
 * Only the expiry is kept here; the map file itself is an ordinary download.
 */
class MapLeases(context: Context) {
    private val store = context.getSharedPreferences("map_leases", Context.MODE_PRIVATE)

    /** Expiry in epoch milliseconds per region id. */
    private val expiries = mutableStateMapOf<String, Long>().apply {
        store.all.forEach { (id, value) -> if (value is Long) put(id, value) }
    }

    fun expiry(id: String): Long? = expiries[id]

    fun isLeased(id: String): Boolean = id in expiries

    /** Starts or renews the lease of [id]. */
    fun lease(id: String, now: Long = System.currentTimeMillis()) {
        val until = now + TimeUnit.DAYS.toMillis(LEASE_DAYS)
        expiries[id] = until
        store.edit { putLong(id, until) }
    }

    /** Looking at a borrowed region again keeps it for another lease period. */
    fun touch(id: String, now: Long = System.currentTimeMillis()) {
        if (isLeased(id)) lease(id, now)
    }

    /** The map stays: it becomes an ordinary download, or it is gone. */
    fun release(id: String) {
        if (expiries.remove(id) != null) store.edit { remove(id) }
    }

    fun expired(now: Long = System.currentTimeMillis()): List<String> = expiries.filterValues {
        it <= now
    }.keys.toList()

    companion object {
        const val LEASE_DAYS = 14L

        /** Whole days left, rounded up, so a lease never reads "0 days" while it still runs. */
        fun daysLeft(expiry: Long, now: Long = System.currentTimeMillis()): Int =
            ((expiry - now + TimeUnit.DAYS.toMillis(1) - 1) / TimeUnit.DAYS.toMillis(1)).toInt().coerceAtLeast(0)
    }
}
