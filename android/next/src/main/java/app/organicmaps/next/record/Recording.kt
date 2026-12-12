package app.organicmaps.next.record

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.bookmarks.data.TrackStatistics
import app.organicmaps.sdk.location.TrackRecorder
import app.organicmaps.sdk.routing.RouteAltitudeData

/** Live statistics of the track being recorded. */
data class RecordingStats(val meters: Double, val seconds: Double, val ascent: Int, val descent: Int)

/**
 * The track recording shared by the map and the notification. The core keeps the points; this only mirrors whether
 * it runs and its statistics.
 */
object Recording : TrackRecorder.TrackRecordingUpdateHandler {
    private val main = Handler(Looper.getMainLooper())

    var active by mutableStateOf(false)
        private set
    var stats by mutableStateOf(RecordingStats(0.0, 0.0, 0, 0))
        private set

    /** When [stats] last arrived, so the clock can keep ticking between positions. */
    var statsAt by mutableLongStateOf(0L)
        private set
    var startedAt by mutableLongStateOf(0L)
        private set

    /** Picks up a recording the core restored, or that went on while the UI was away. */
    fun sync(context: Context) {
        val running = TrackRecorder.nativeIsTrackRecordingEnabled()
        if (running && !active) {
            startedAt = SystemClock.elapsedRealtime()
            listen()
            ContextCompat.startForegroundService(context, RecordingService.intent(context))
        }
        active = running
    }

    /** The caller holds a location permission. */
    @SuppressLint("MissingPermission")
    fun start(context: Context, sdk: OrganicMaps) {
        if (active) return
        stats = RecordingStats(0.0, 0.0, 0, 0)
        startedAt = SystemClock.elapsedRealtime()
        statsAt = startedAt
        TrackRecorder.nativeStartTrackRecording()
        listen()
        sdk.locationHelper.restartWithNewMode()
        ContextCompat.startForegroundService(context, RecordingService.intent(context))
        active = true
    }

    /** Saves the track; a blank [name] lets the core name it after the date. Returns false when nothing was recorded. */
    fun save(context: Context, name: String): Boolean {
        val saved = TrackRecorder.nativeSaveTrackRecordingWithName(name.trim())
        finish(context)
        return saved
    }

    fun discard(context: Context) {
        TrackRecorder.nativeDiscardTrackRecording()
        finish(context)
    }

    /** The elevation of the recorded points so far, in the shape the route profile draws. */
    fun altitudes(): RouteAltitudeData? {
        val points = TrackRecorder.nativeGetElevationInfo()?.points ?: return null
        if (points.size < 2) return null
        val s = stats
        return RouteAltitudeData(
            DoubleArray(points.size) { points[it].distance },
            IntArray(points.size) { points[it].altitude },
            s.ascent,
            s.descent,
            0.0,
            -1,
        )
    }

    private fun finish(context: Context) {
        active = false
        context.stopService(RecordingService.intent(context))
    }

    private fun listen() = TrackRecorder.nativeSetTrackRecordingStatsListener(this)

    override fun onTrackRecordingUpdate(trackStatistics: TrackStatistics) {
        val next = RecordingStats(
            trackStatistics.length,
            trackStatistics.duration,
            trackStatistics.ascent.toInt(),
            trackStatistics.descent.toInt(),
        )
        main.post {
            stats = next
            statsAt = SystemClock.elapsedRealtime()
            RecordingService.refresh()
        }
    }

    /** Seconds since the first point, ticking on between positions. */
    fun elapsedSeconds(now: Long): Long {
        val s = stats
        return if (s.seconds > 0) {
            s.seconds.toLong() + (now - statsAt) / 1000
        } else {
            (now - startedAt) / 1000
        }
    }
}
