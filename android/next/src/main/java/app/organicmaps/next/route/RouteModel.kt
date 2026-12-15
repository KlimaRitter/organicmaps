package app.organicmaps.next.route

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.next.R
import app.organicmaps.next.settings.Prefs
import app.organicmaps.routing.NavigationService
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.location.LocationListener
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.routing.FollowTrackResult
import app.organicmaps.sdk.routing.FollowedTrackInfo
import app.organicmaps.sdk.routing.JunctionInfo
import app.organicmaps.sdk.routing.RouteAltitudeData
import app.organicmaps.sdk.routing.RouteMarkData
import app.organicmaps.sdk.routing.RouteMarkType
import app.organicmaps.sdk.routing.RouteSurfaceStats
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.routing.RoutingInfo
import app.organicmaps.sdk.routing.TransitRouteInfo
import app.organicmaps.sdk.util.Distance
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Why a route could not be built, and the maps that would fix it. */
data class RouteError(val code: Int, val missingMaps: List<String>)

/**
 * The app's single routing host: mirrors RoutingController into Compose state and runs the navigation service
 * while turn-by-turn guidance is active.
 */
class RouteModel(private val context: Context, private val sdk: OrganicMaps, private val prefs: Prefs) :
    RoutingController.Container,
    LocationListener,
    DefaultLifecycleObserver {
    private val controller get() = RoutingController.get()

    var planning by mutableStateOf(false)
        private set
    var navigating by mutableStateOf(false)
        private set
    var building by mutableStateOf(false)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var router by mutableStateOf(Router.Vehicle)
        private set
    var summary by mutableStateOf<RoutingInfo?>(null)
        private set
    var transitSeconds by mutableIntStateOf(0)
        private set

    /** The legs of a public transport route: walks, rides, stops. */
    var transit by mutableStateOf<TransitRouteInfo?>(null)
        private set
    var error by mutableStateOf<RouteError?>(null)
        private set
    var start by mutableStateOf<MapObject?>(null)
        private set
    var end by mutableStateOf<MapObject?>(null)
        private set

    /** Start, stops and destination, in order. */
    var points by mutableStateOf<List<RouteMarkData>>(emptyList())
        private set

    /** Waiting for the user to pick a place on the map or in search as a new stop. */
    var pickingStop by mutableStateOf(false)
        private set

    /** Start, stops and destination are being put in a new order; nothing is rebuilt until it is applied. */
    var reordering by mutableStateOf(false)
        private set

    /** A stop was added while navigating: guidance goes on as soon as the new route is built. */
    private var resumeNavigation = false

    /** Set when the core refused one more stop. */
    var stopLimitReached by mutableStateOf(false)
        private set

    /** The routes the core offers for this plan, when there is more than one to choose from. */
    var variants by mutableStateOf<List<RouteVariant>>(emptyList())
        private set

    /** Elevation along the built route; only walking and cycling routes carry it. */
    var altitude by mutableStateOf<RouteAltitudeData?>(null)
        private set

    /** Route length per surface and way type. */
    var surfaces by mutableStateOf<RouteSurfaceStats?>(null)
        private set

    /** The forecast along a walking or cycling route; null for other routes. */
    var weather by mutableStateOf<RouteWeather?>(null)
        private set

    private val scope = MainScope()
    private var weatherJob: Job? = null

    /** The breakdown shown section by section on the map, if any. */
    var sections by mutableStateOf<SectionKind?>(null)
        private set

    /** The class of [sections] whose stretches are highlighted on the route. */
    var sectionClass by mutableStateOf<Int?>(null)
        private set

    /** Live guidance while navigating. */
    var info by mutableStateOf<RoutingInfo?>(null)
        private set

    /** Maps the route crosses, offered for download or update while planning. */
    val maps = RouteMaps(onAllReady = { if (error != null) retry() })

    /** The loop being planned, so another one can be drawn from the same wishes. */
    var roundTrip by mutableStateOf<RoundTrip?>(null)
        private set
    private var calibrations = 0

    /** The user closed the route into a loop: it ends where it starts, the old destination is a stop. */
    private var closedLoop by mutableStateOf(false)

    /** The route ends where it starts: a generated loop or one closed by the user. */
    val isLoop get() = roundTrip != null || closedLoop

    /** The saved track being followed, or null for an ordinary route. */
    var track by mutableStateOf<FollowedTrackInfo?>(null)
        private set

    /** Navigation runs on simulated positions along the route, for testing guidance at a desk. */
    var demo by mutableStateOf(false)
        private set

    /** Counts built routes the map should zoom out to show whole, above the sheet. */
    var overviewRequest by mutableIntStateOf(0)
        private set
    private var demoPending = false

    /** Current speed in m/s, or a negative value when unknown. */
    var speed by mutableFloatStateOf(-1f)
        private set

    override fun onStart(owner: LifecycleOwner) {
        controller.attach(this)
        controller.restore()
        sdk.locationHelper.addListener(this)
        maps.attach()
        refresh()
        if (controller.isBuilt && surfaces == null) loadDetails()
    }

    override fun onStop(owner: LifecycleOwner) {
        controller.onSaveState(this)
        controller.detach(this)
        sdk.locationHelper.removeListener(this)
        maps.detach()
    }

    /** Plans a route from the current position to [destination]. */
    fun routeTo(destination: MapObject) {
        if (LocationState.getMode() == LocationState.NOT_FOLLOW_NO_POSITION) LocationState.nativeSwitchToNextMode()
        controller.prepare(sdk.locationHelper.myPosition, destination)
        Framework.nativeDeactivatePopup()
        refresh()
    }

    fun selectRouter(value: Router) {
        if (value == router) return
        roundTrip?.let { trip ->
            val range = lengthRange(value)
            val km = (trip.meters / 1000).toFloat().coerceIn(range.min, range.max)
            controller.setRouterType(value)
            replanRoundTrip(trip.copy(meters = km * 1000.0, router = value, scale = 1.0))
            return
        }
        if (track != null) controller.setFollowTrackProfile(value) else controller.setRouterType(value)
        refresh()
    }

    /** Plans a loop on foot from the current position; false while the position is still unknown. */
    fun planRoundTrip(): Boolean {
        val here = sdk.locationHelper.myPosition ?: return false
        controller.prepare(null, null, Router.Pedestrian)
        val km = lengthRange(Router.Pedestrian).start
        calibrations = 0
        applyRoundTrip(here.lat, here.lon, RoundTrip(km * 1000.0, Random.nextDouble(360.0), Router.Pedestrian))
        return true
    }

    /** Another loop of the same length, turned towards a different direction. */
    fun shuffleRoundTrip() {
        val trip = roundTrip ?: return
        val bearing = (trip.bearing + Random.nextDouble(60.0, 150.0)) % 360
        replanRoundTrip(trip.copy(bearing = bearing, scale = 1.0))
    }

    /** The same loop, drawn again for another length. */
    fun resizeRoundTrip(meters: Double) {
        val trip = roundTrip ?: return
        if (meters == trip.meters) return
        replanRoundTrip(trip.copy(meters = meters, scale = 1.0))
    }

    private fun replanRoundTrip(trip: RoundTrip) {
        val home = start ?: return
        calibrations = 0
        applyRoundTrip(home.lat, home.lon, trip)
    }

    /**
     * Ways rarely run as the stops guess, so a loop far off the asked length is drawn once or twice more
     * with its stops moved in or out by the ratio, until it is close enough.
     */
    private fun calibrateRoundTrip(): Boolean {
        val trip = roundTrip ?: return false
        val home = start ?: return false
        val built = summary?.distToTarget?.takeIf { it.isValid }?.let(::toMeters) ?: return false
        if (calibrations >= MAX_CALIBRATIONS || built <= 0.0) return false
        val ratio = trip.meters / built
        if (abs(ratio - 1) < LENGTH_TOLERANCE) return false
        calibrations++
        applyRoundTrip(home.lat, home.lon, trip.copy(scale = (trip.scale * ratio).coerceIn(0.4, 2.5)))
        return true
    }

    private fun applyRoundTrip(lat: Double, lon: Double, trip: RoundTrip) {
        roundTrip = trip
        Framework.nativeRemoveRoutePoints()
        Framework.addRoutePoint(RouteMarkData(null, null, RouteMarkType.Start, 0, true, true, false, lat, lon), false)
        roundTripStops(lat, lon, trip).forEachIndexed { i, (stopLat, stopLon) ->
            val stop = RouteMarkData(null, null, RouteMarkType.Intermediate, i, true, false, false, stopLat, stopLon)
            Framework.addRoutePoint(stop, false)
        }
        val home = context.getString(R.string.round_trip_home)
        Framework.addRoutePoint(RouteMarkData(home, null, RouteMarkType.Finish, 0, true, false, false, lat, lon), false)
        controller.launchPlanning()
        refresh()
    }

    /** Plans along a saved track, from the current position to its nearest end. */
    fun followTrack(trackId: Long): Boolean {
        if (LocationState.getMode() == LocationState.NOT_FOLLOW_NO_POSITION) LocationState.nativeSwitchToNextMode()
        val ok = controller.navigateTrack(trackId) == FollowTrackResult.Ok
        Framework.nativeDeactivatePopup()
        refresh()
        return ok
    }

    fun reverseTrack() {
        controller.reverseFollowedTrack()
        refresh()
    }

    /** Runs the route the other way; a loop keeps its start and visits the stops backwards. */
    fun reverse() {
        if (!isLoop) {
            controller.swapPoints()
            refresh()
            return
        }
        if (points.size < 4) return
        applyOrder(listOf(points.first()) + points.subList(1, points.lastIndex).reversed() + points.last())
    }

    /** Turns the plan into a loop: the destination becomes the last stop and the way leads back to the start. */
    fun closeLoop() {
        val first = points.firstOrNull() ?: return
        if (isLoop || points.size < 2) return
        if (!canAddStop) {
            stopLimitReached = true
            return
        }
        val home = RouteMarkData(
            context.getString(R.string.round_trip_home),
            null,
            RouteMarkType.Finish,
            0,
            true,
            false,
            false,
            first.mLat,
            first.mLon,
        )
        closedLoop = true
        applyOrder(points + home)
        optimizeIfWanted()
    }

    /** Ends the route at its last stop instead of back at the start. */
    fun openLoop() {
        if (!isLoop) return
        roundTrip = null
        closedLoop = false
        if (points.size >= 3) applyOrder(points.dropLast(1))
    }

    val autoStopOrder get() = prefs.autoStopOrder

    fun updateAutoStopOrder(value: Boolean) {
        prefs.updateAutoStopOrder(value)
        optimizeIfWanted()
    }

    /** A generated loop keeps its own order: its stops are placed to span a square. */
    private fun optimizeIfWanted() {
        // While guidance waits for its new route, a second build would only race the first one.
        if (!prefs.autoStopOrder || roundTrip != null || resumeNavigation || points.size < 4) return
        if (controller.optimizeRoutePoints()) controller.launchPlanning()
        refresh()
    }

    fun showSections(kind: SectionKind, classIndex: Int? = null) {
        if (kind != sections) {
            selectSectionClass(null)
            sections = kind
        }
        selectSectionClass(classIndex)
    }

    fun selectSectionClass(classIndex: Int?) {
        val kind = sections ?: return
        if (classIndex == sectionClass) return
        sectionClass = classIndex
        val runs = surfaces?.runs(kind).orEmpty().filter { it.classIndex == classIndex }
        Framework.nativeHighlightRouteSections(runs.flatMap { listOf(it.startM, it.endM) }.toDoubleArray())
    }

    fun closeSections() {
        if (sections == null) return
        selectSectionClass(null)
        sections = null
    }

    fun startNavigation() {
        closeSections()
        controller.start()
        refresh()
    }

    /** Starts navigation and drives the route by itself; needs no location permission. */
    fun startDemo() {
        closeSections()
        demoPending = true
        controller.start()
        refresh()
    }

    private fun beginDemo() {
        demoPending = false
        // Metres per one-second step: a little faster than real life, so a test takes minutes, not an hour. Bikes stay
        // under 20 km/h, where the navigation zoom is fixed.
        val step = when (router) {
            Router.Vehicle -> 16.0
            Router.Bicycle -> 5.0
            Router.Pedestrian -> 3.0
            else -> 8.0
        }
        val points = evenlySpaced(Framework.nativeGetRouteJunctionPoints(1.0) ?: return, step)
        sdk.locationHelper.startNavigationSimulation(points)
        demo = true
    }

    /**
     * Picks points [stepM] apart from a dense polyline. Uneven steps would read as speed jumps, and the speed drives
     * the navigation zoom, so the map would pump in and out.
     */
    private fun evenlySpaced(dense: Array<JunctionInfo>, stepM: Double): Array<JunctionInfo> {
        val result = mutableListOf(dense.first())
        val distance = FloatArray(1)
        var walked = 0.0
        for (i in 1 until dense.size) {
            val a = dense[i - 1]
            val b = dense[i]
            Location.distanceBetween(a.mLat, a.mLon, b.mLat, b.mLon, distance)
            walked += distance[0]
            if (walked >= stepM) {
                result += b
                walked -= stepM
            }
        }
        if (result.last() !== dense.last()) result += dense.last()
        return result.toTypedArray()
    }

    private fun endDemo() {
        demoPending = false
        if (!demo) return
        demo = false
        sdk.locationHelper.stopNavigationSimulation()
    }

    val canAddStop get() = controller.isStopPointAllowed

    fun startStopPick() {
        stopLimitReached = false
        pickingStop = true
    }

    fun cancelStopPick() {
        pickingStop = false
    }

    /** Adds [place] as a stop between the current ones, where it fits best along the way. */
    fun addStop(place: MapObject) {
        pickingStop = false
        Framework.nativeDeactivatePopup()
        resumeNavigation = controller.isNavigating
        controller.addStop(place)
        refresh()
        optimizeIfWanted()
    }

    /** Whether a place tapped on the map can reshape this route; a followed track, transit and the ruler keep their own way. */
    val canReplan get() = (planning || navigating) && track == null && points.size >= 2 &&
        router != Router.Transit && router != Router.Ruler

    /** Time left on the current route, if built. */
    val remainingSeconds get() = (info ?: summary)?.totalTimeInSeconds

    /** Rough effect of each way to put [place] into the route, or null when the route cannot be replanned. */
    fun estimate(place: MapObject): ReplanEstimate? {
        if (!canReplan) return null
        fun RouteMarkData.geo() = GeoPoint(mLat, mLon)
        val route = if (navigating) {
            // The way starts where the traveller is now; stops already reached no longer count.
            val here = sdk.locationHelper.savedLocation?.let { GeoPoint(it.latitude, it.longitude) }
            listOf(here ?: points.first().geo()) + points.drop(1).filterNot { it.mIsPassed }.map { it.geo() }
        } else {
            points.map { it.geo() }
        }
        if (route.size < 2) return null
        val progress = info ?: summary
        val meters = progress?.distToTarget?.takeIf { it.isValid }?.let(::toMeters)
        val pace = if (progress != null && meters != null && meters > 0) {
            progress.totalTimeInSeconds / meters
        } else {
            1 / typicalSpeed(router)
        }
        return estimateReplan(route, GeoPoint(place.lat, place.lon), pace, loop = isLoop, navigating = navigating)
    }

    /** Makes [place] the destination instead of the current one. */
    fun replaceDestination(place: MapObject) = replacePoint(RouteMarkType.Finish, place)

    /** Starts the route at [place] instead of the current start. */
    fun replaceStart(place: MapObject) = replacePoint(RouteMarkType.Start, place)

    private fun replacePoint(type: RouteMarkType, place: MapObject) {
        pickingStop = false
        Framework.nativeDeactivatePopup()
        resumeNavigation = controller.isNavigating
        controller.waitForPoiReplacement(type, 0)
        controller.commitStopPick(place)
        refresh()
    }

    /** Makes [place] the new destination; the old one stays on the way as a stop. */
    fun appendDestination(place: MapObject) {
        pickingStop = false
        Framework.nativeDeactivatePopup()
        closedLoop = false
        resumeNavigation = controller.isNavigating
        controller.waitForPoiPickToAppend()
        controller.commitStopPick(place)
        refresh()
    }

    fun removeStop(point: RouteMarkData) {
        controller.removeStop(point.mPointType, point.mIntermediateIndex)
        refresh()
    }

    fun startReorder() {
        closeSections()
        reordering = true
    }

    fun cancelReorder() {
        reordering = false
    }

    /** Puts the points in [order]: the first starts the route, the last ends it, the rest are stops in between. */
    fun applyOrder(order: List<RouteMarkData>) {
        reordering = false
        if (order.map { it.mLat to it.mLon } == points.map { it.mLat to it.mLon }) return
        order.forEachIndexed { i, point ->
            point.mPointType = when (i) {
                0 -> RouteMarkType.Start
                order.lastIndex -> RouteMarkType.Finish
                else -> RouteMarkType.Intermediate
            }
            point.mIntermediateIndex = if (point.mPointType == RouteMarkType.Intermediate) i - 1 else 0
        }
        Framework.nativeRemoveRoutePoints()
        order.forEach { Framework.addRoutePoint(it, false) }
        controller.launchPlanning()
        refresh()
    }

    /** Applies [order], then lets the core put the stops in the order with the shortest way; returns the result. */
    fun optimizeOrder(order: List<RouteMarkData>): List<RouteMarkData> {
        applyOrder(order)
        reordering = true
        if (controller.optimizeRoutePoints()) controller.launchPlanning()
        refresh()
        return points
    }

    override fun onAddedStop() = refresh()

    override fun onRemovedStop() = refresh()

    override fun onStopPointLimitReached() {
        stopLimitReached = true
    }

    /** Back from navigation to the plan, with the same points, to change them or the way of travel. */
    fun editRoute() {
        endDemo()
        closeSections()
        controller.resetToPlanningStateIfNavigating()
        refresh()
    }

    fun cancel() {
        endDemo()
        closeSections()
        controller.cancel()
        refresh()
    }

    fun retry() {
        error = null
        controller.rebuildLastRoute()
    }

    fun downloadMissingMaps() = maps.download()

    private fun refresh() {
        planning = controller.isPlanning
        track = if (controller.isFollowingTrack) controller.followedTrackInfo else null
        // The core leaves navigation to rebuild with a new stop; to the user guidance just goes on.
        navigating = controller.isNavigating || resumeNavigation
        building = controller.isBuilding
        router = controller.lastRouterType
        start = controller.startPoint
        end = controller.endPoint
        points = if (planning || navigating) Framework.nativeGetRoutePoints().toList() else emptyList()
        if (!planning) {
            if (maps.maps.isNotEmpty()) maps.clear()
            roundTrip = null
            closedLoop = false
            pickingStop = false
            reordering = false
        }
        if (controller.isBuilt) {
            summary = controller.cachedRoutingInfo
            transit = controller.cachedTransitInfo.takeIf { router == Router.Transit }
            transitSeconds = transit?.totalTime ?: 0
        } else {
            summary = null
            transit = null
            transitSeconds = 0
        }
        variants = if (planning && controller.isBuilt) loadVariants() else emptyList()
        if (!planning && !navigating) error = null
        if (!controller.isBuilt) clearDetails()
    }

    private fun loadVariants(): List<RouteVariant> {
        val flat = Framework.nativeGetRouteVariants()
        if (flat.size < 6) return emptyList()
        return List(flat.size / 3) { i ->
            RouteVariant(i, flat[i * 3].roundToInt(), flat[i * 3 + 1], flat[i * 3 + 2] > 0.5)
        }
    }

    /** Makes another offered route the chosen one; the core reports it as built again. */
    fun selectVariant(variant: RouteVariant) {
        if (!variant.active) Framework.nativeSelectRouteVariant(variant.index)
    }

    private fun loadDetails() {
        // A rebuilt route drops the highlight with the old geometry.
        sections = null
        sectionClass = null
        val outdoor = router == Router.Pedestrian || router == Router.Bicycle
        altitude = if (outdoor) Framework.nativeGetRouteAltitudeData() else null
        surfaces = if (outdoor) Framework.nativeGetRouteSurfaceStats() else null
        loadWeather()
    }

    fun enableWeather() {
        prefs.updateRouteWeather(true)
        loadWeather()
    }

    /** Whether the forecast is pinned to the route on the map. */
    val weatherOnMap get() = prefs.weatherOnMap

    fun showWeatherOnMap(value: Boolean) = prefs.updateWeatherOnMap(value)

    fun loadWeather() {
        weatherJob?.cancel()
        val outdoor = router == Router.Pedestrian || router == Router.Bicycle
        val lengthM = surfaces?.runEndMeters?.lastOrNull() ?: altitude?.let { it.getDistance(it.size - 1) }
        val seconds = summary?.totalTimeInSeconds
        if (!outdoor || lengthM == null || seconds == null) {
            weather = null
            return
        }
        if (!prefs.routeWeather) {
            weather = RouteWeather.Off
            return
        }
        weather = RouteWeather.Loading
        weatherJob = scope.launch { weather = loadRouteWeather(lengthM, seconds) }
    }

    private fun clearDetails() {
        weatherJob?.cancel()
        weather = null
        sections = null
        sectionClass = null
        altitude = null
        surfaces = null
    }

    override fun showRoutePlan(show: Boolean) = refresh()

    override fun showNavigation(show: Boolean) {
        refresh()
        if (show) {
            info = Framework.nativeGetRouteFollowingInfo()
            startService()
        }
    }

    override fun onNavigationStarted() {
        refresh()
        if (demoPending) beginDemo()
        startService()
    }

    override fun onNavigationCancelled() {
        if (resumeNavigation) return refresh()
        endDemo()
        info = null
        NavigationService.stopService(context)
        refresh()
    }

    override fun onPlanningCancelled() = refresh()

    override fun onPlanningStarted() = refresh()

    override fun onResetToPlanningState() = refresh()

    override fun updateMenu() = refresh()

    override fun onStartRouteBuilding() {
        error = null
        progress = 0
        refresh()
        building = true
    }

    override fun updateBuildProgress(progress: Int, router: Router) {
        this.progress = progress
        building = controller.isBuilding
    }

    override fun onBuiltRoute() {
        error = null
        refresh()
        if (calibrateRoundTrip()) return
        if (resumeNavigation) {
            resumeNavigation = false
            controller.start()
        } else if (planning) {
            overviewRequest++
        }
        loadDetails()
        maps.loadAlongRoute()
    }

    override fun onCommonBuildError(lastResultCode: Int, lastMissingMaps: Array<String>) {
        resumeNavigation = false
        refresh()
        error = RouteError(lastResultCode, lastMissingMaps.toList())
        maps.show(lastMissingMaps.toList())
    }

    override fun onDrivingOptionsBuildError() {
        resumeNavigation = false
        refresh()
        error = RouteError(-1, emptyList())
    }

    override fun onLocationUpdated(location: Location) {
        speed = if (location.hasSpeed()) location.speed else -1f
        if (controller.isNavigating) info = Framework.nativeGetRouteFollowingInfo()
    }

    @SuppressLint("MissingPermission") // Checked right before.
    private fun startService() {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) NavigationService.startForegroundService(context)
    }
}

/** One of the routes offered for a plan; [index] is the core's. */
private const val MAX_CALIBRATIONS = 2
private const val LENGTH_TOLERANCE = 0.12

/** Metres per second when no route has been built yet to measure the pace on. */
private fun typicalSpeed(router: Router): Double = when (router) {
    Router.Pedestrian -> 1.3
    Router.Bicycle -> 4.5
    else -> 12.0
}

private fun toMeters(distance: Distance): Double = distance.mDistance *
    when (distance.mUnits) {
        Distance.Units.Kilometers -> 1000.0
        Distance.Units.Feet -> 0.3048
        Distance.Units.Miles -> 1609.344
        else -> 1.0
    }

data class RouteVariant(val index: Int, val seconds: Int, val meters: Double, val active: Boolean)
