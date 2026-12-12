package app.organicmaps.next.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.location.SensorListener
import app.organicmaps.sdk.location.TrackRecorder
import app.organicmaps.sdk.routing.RoutingController

/**
 * Owns the position mode for the screen: forwards compass data to the map, keeps location updates in step with
 * the mode and asks for permission when the user wants their position.
 */
class LocationUi(private val context: Context, private val sdk: OrganicMaps) :
    DefaultLifecycleObserver,
    LocationState.ModeChangeListener,
    SensorListener {
    var mode by mutableIntStateOf(LocationState.NOT_FOLLOW_NO_POSITION)
        private set

    /** Set by the UI to launch the system permission dialog. */
    var requestPermission: () -> Unit = {}

    private val hasPermission: Boolean
        get() =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    override fun onStart(owner: LifecycleOwner) {
        LocationState.nativeSetListener(this)
        sdk.sensorHelper.addListener(this)
        if (Map.isEngineCreated()) mode = LocationState.getMode()
        if (hasPermission) sdk.locationHelper.resumeLocationInForeground()
    }

    override fun onStop(owner: LifecycleOwner) {
        LocationState.nativeRemoveListener()
        sdk.sensorHelper.removeListener(this)
        // Guidance and track recording keep the position coming in the background.
        if (!RoutingController.get().isNavigating && !TrackRecorder.nativeIsTrackRecordingEnabled()) {
            sdk.locationHelper.stop()
        }
    }

    // Permission is checked just above restartWithNewMode().
    @SuppressLint("MissingPermission")
    override fun onMyPositionModeChanged(newMode: Int) {
        mode = newMode
        val helper = sdk.locationHelper
        if (newMode == LocationState.NOT_FOLLOW_NO_POSITION) {
            if (helper.isActive) helper.stop()
            return
        }
        if (!hasPermission) {
            LocationState.nativeOnLocationError(LocationState.ERROR_DENIED)
            return
        }
        helper.restartWithNewMode()
    }

    override fun onCompassUpdated(north: Double) {
        Map.onCompassUpdated(north, false)
    }

    /** The position button: ask for permission first, then step through the follow modes. */
    fun onPositionButton() {
        if (!hasPermission) {
            requestPermission()
            return
        }
        if (Map.isEngineCreated()) LocationState.nativeSwitchToNextMode()
    }

    fun onPermissionResult(granted: Boolean) {
        if (!granted) return
        if (Map.isEngineCreated() && LocationState.getMode() == LocationState.NOT_FOLLOW_NO_POSITION) {
            LocationState.nativeSwitchToNextMode()
        } else {
            sdk.locationHelper.resumeLocationInForeground()
        }
    }
}
