package com.example.razornav

import androidx.compose.animation.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.razornav.core.KeyValue
import com.example.razornav.core.LatLng
import com.example.razornav.core.RoadCache
import com.example.razornav.core.WazeCameraStore
import org.maplibre.compose.map.DefaultMapRuntime
import com.example.razornav.ui.*
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.AttributionDefaults
import org.maplibre.compose.overlay.AttributionLinks
import org.maplibre.compose.overlay.attributions
import org.maplibre.compose.map.LocalMapState
import org.maplibre.compose.map.StyleLoadState
import org.maplibre.spatialk.geojson.Position

/** RazorNav's start-up, the same on both phones; each phone's own shell calls [start] first thing. */
object RazorNav {
    /** One model for the app's life, so turning the phone or switching apps keeps everything as it was. */
    val model by lazy { AppModel() }
    private var started = false

    /** Hands the engine its storage and starts the background helpers, once per launch. */
    fun start() {
        if (started) return
        started = true
        KeyValue.store = SavedValues
        RoadCache.defaultFile = cacheDir() + "/roads.json"
        WazeCameraStore.defaultFile = cacheDir() + "/waze-cameras.json"
        runCatching {
            DefaultMapRuntime.configure {
                // Offline maps live with the map's own store: kept where the phone won't clear it.
                runCatching { keepMapStore(this, OfflineMaps.storePath) }
            }
        }
        OfflineMaps.start(model.scope)
        Connectivity.start()
        LocationService.refreshPermission()
        Voice.warmUp()
        WazeWeb.install()
    }

    /** RazorNav is on screen again. */
    fun foreground() {
        visible = true
        LocationService.visible = true
        LocationService.refreshPermission()
        Fmt.h24 = LocalFormat.is24Hour
    }

    /** The one map object, made the first time the phone or a car's screen needs it. */
    fun mapFor(model: AppModel): RazorNavMap = model.razornavMap ?: RazorNavMap(model).also { DemoScript.razornav = it; model.razornavMap = it }

    /** Whether the phone's own screen is showing RazorNav. */
    var visible = false
        private set

    /** A car's screen (Android Auto) has started or stopped showing RazorNav. */
    fun carConnected(on: Boolean) {
        model.onCar = on
        model.glide.carInsets = null
        if (on) { LocationService.visible = true; LocationService.refreshPermission(); LocationService.start() }
        else if (!visible) background()
    }

    /** Out of sight and not driving: GPS off to save the battery (back on when RazorNav is opened again). */
    fun background() {
        visible = false
        // Still on the car's screen: the map there needs the GPS.
        if (model.onCar) return
        LocationService.visible = false
        LocationService.stop()
    }
}

/** The engine's small saved values, kept with the app's settings under "core.". */
object SavedValues : KeyValue {
    private val store by lazy { PrefStore("razornav") }
    override fun getString(key: String): String? = store.getString("core.$key")
    override fun putString(key: String, value: String?) = store.putString("core.$key", value)
}

/** The screens that sit over the map. */
private enum class Over(val page: Boolean = false) { MAP, ROUTE, DRIVE, SAVED(true), SETTINGS(true) }

/** The whole app: the map, and whichever screen is over it. The same on both phones. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RazorNavScreen(model: AppModel = RazorNav.model) {
    val s = AppSettings
    // On the car's screen (Android Auto): the map is drawn there, so the phone shows a simple card instead.
    if (model.onCar) { OnCarScreen(model); return }
    val razornavMap = remember { RazorNav.mapFor(model) }
    val dark = LocalDark.current

    RazorNavMapEffects(model, razornavMap)
    // Kept on while driving; once arrived the phone goes in a pocket, so the screen may sleep.
    val screenOn = model.nav?.let { !it.arrived } ?: (model.cruise != null)
    LaunchedEffect(screenOn) { keepScreenOn(screenOn) }
    // The iPhone keyboard and clock follow RazorNav's theme, so dark mode gets a dark keyboard.
    val darkLook = LocalDark.current
    LaunchedEffect(darkLook) { matchSystemLook(darkLook) }
    LaunchedEffect(s.wazeOn) { if (!s.wazeOn) WazeWeb.shutDown() }

    val ready = s.welcomed && !s.needsWazeChoice
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        LocationService.refreshPermission()
        if (!LocationService.authorized) LocationService.ask()
    }

    // While the welcome is up, screen readers can't wander into the app underneath it.
    val welcomeUp = !s.welcomed || s.needsWazeChoice
    BoxWithConstraints(Modifier.fillMaxSize().then(if (welcomeUp) Modifier.clearAndSetSemantics { } else Modifier)) {
        model.mapWidthDp = maxWidth.value
        model.mapHeightDp = maxHeight.value
        model.glide.heightDp = maxHeight.value
        RazorNavMapView(model, razornavMap, Modifier.fillMaxSize())
        // Satellite: a soft band at the very top, so the phone's clock and battery stay readable over
        // bright fields. Dark behind white icons, light behind dark ones.
        if (s.satellite && (model.tab == AppTab.MAP || model.nav != null || model.directions != null || model.cruise != null)) {
            val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
            if (top > 0.dp) Box(Modifier.fillMaxWidth().height(top + 18.dp).background(Brush.verticalGradient(
                if (darkLook) listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.3f), Color.Transparent)
                else listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.4f), Color.Transparent))))
        }

        val nav = model.nav
        // Which screen is over the map. Going from one to the next, the island at the bottom glides
        // into its new shape and the other cards slide and fade, so nothing just cuts.
        val over = when {
            nav != null -> Over.DRIVE
            model.directions != null -> Over.ROUTE
            else -> when (model.tab) {
                AppTab.MAP -> Over.MAP
                AppTab.SAVED -> Over.SAVED
                AppTab.SETTINGS -> Over.SETTINGS
            }
        }
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            AnimatedContent(over, Modifier.fillMaxSize(), label = "over", transitionSpec = {
                // The full pages (Saved, Settings) fade over the map; map screens keep until their own cards have gone.
                if (targetState.page || initialState.page) fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                else EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished
            }) { showing ->
                CompositionLocalProvider(LocalIsland provides IslandHost(this@SharedTransitionLayout, this)) {
                    when (showing) {
                        // On its way out the trip may already be gone: then there's nothing left to draw.
                        Over.DRIVE -> model.nav?.let { NavigationOverlay(model, it) }
                        Over.ROUTE -> DirectionsOverlay(model)
                        Over.MAP -> if (OfflineMaps.picking) OfflinePicker(model) else BrowseOverlay(model)
                        Over.SAVED -> SavedPage(model)
                        Over.SETTINGS -> SettingsPage(model)
                    }
                }
            }
        }
        val info = model.wazeInfo
        if (info != null && nav == null && model.tab == AppTab.MAP) {
            WazeInfoToast(model, info)
        }
        val cam = model.liveCam
        if (cam != null && nav == null && model.tab == AppTab.MAP) {
            LiveCamCard(model, cam)
        }
    }

    model.surveillanceInfo?.let { cam ->
        val details = listOfNotNull(cam.operatorName?.let { "Operator: $it" }, cam.manufacturer?.let { "Manufacturer: $it" },
            cam.surveillance?.let { "Watches: $it" }, cam.mount?.let { "Mount: $it" }, cam.direction?.let { "Direction: $it" }).joinToString("\n")
        AlertDialog(onDismissRequest = { model.surveillanceInfo = null },
            confirmButton = { TextButton({ model.surveillanceInfo = null }) { Text("OK") } },
            title = { Text(if (cam.isALPR) "Plate reader" else "Surveillance camera") },
            text = { Text(details.ifEmpty { "Details not mapped in OpenStreetMap." }) })
    }
    if (model.showLayers) LayersSheet(model.wazeLiveCount) { model.showLayers = false }
    if (model.addingStop) StopPicker(model)
    if (model.pickingOrigin) StopPicker(model, origin = true)
    model.picking?.let { PlacePicker(model, it) }
    model.streetView?.let { sv -> StreetViewScreen(sv) { model.streetView = null } }
    if (!s.welcomed || s.needsWazeChoice) {
        if (s.welcomed) WazeIntroScreen() else WelcomeScreen()
    }
    if (DemoScript.step == "icons") DemoIcons()
}

private object MapFixLink {
    var users = 0
    var base: ((Fix) -> Unit)? = null
}

/** What keeps the map up to date wherever it is drawn (the phone, or a car's screen): the location dot, the theme, and a redraw whenever anything it shows changes. */
@Composable
fun RazorNavMapEffects(model: AppModel, razornavMap: RazorNavMap) {
    val s = AppSettings
    val styleMode = LocalMapStyle.current
    // The map's own location dot follows the same fixes the drive uses.
    DisposableEffect(Unit) {
        // Counted, not stacked: when the map moves between the phone and a car's screen, both are here for a moment.
        if (MapFixLink.users++ == 0) {
            val modelUpdate = LocationService.onUpdate
            MapFixLink.base = modelUpdate
            LocationService.onUpdate = { f -> modelUpdate?.invoke(f); razornavMap.pushFix(f) }
            // The compass cone turns with the phone between GPS fixes.
            LocationService.onHeading = { LocationService.last?.let { razornavMap.pushFix(it) } }
        }
        onDispose {
            if (--MapFixLink.users == 0) { LocationService.onUpdate = MapFixLink.base; LocationService.onHeading = null; MapFixLink.base = null }
        }
    }
    LaunchedEffect(styleMode) { razornavMap.applyStyleMode(styleMode) }

    // Redraw the map's layers whenever anything they show changes.
    LaunchedEffect(Unit) {
        snapshotFlow {
            listOf(model.mapTick, model.results, model.selected?.id, model.directions, model.nav, model.openNowOnly, model.rating4Only,
                s.traffic, s.satellite, s.terrain, s.transitLines, s.speedCameras, s.plateCameras, s.wazeOnMap,
                s.home, s.work, s.parking, s.saved, LocationService.authorized, model.tab,
                s.welcomed, s.noGoogle, s.surveillanceCameras,
                s.liveCams, s.liveRoadCams, s.liveWebcams, LiveCamStore.version, model.cruise, model.routeReports, OfflineMaps.cameraVersion)
        }.collect { razornavMap.render() }
    }
}

/** The map itself: RazorNav's style on MapLibre, with taps, long presses and camera moves handed to [razornavMap]. */
@Composable
fun RazorNavMapView(model: AppModel, razornavMap: RazorNavMap, modifier: Modifier) {
    val density = LocalDensity.current.density
    val styleMode = LocalMapStyle.current
    remember(density) { MapIcons.density = density; 0 }
    LaunchedEffect(styleMode) { razornavMap.buildStyle(styleMode) }
    val initialPos = remember {
        (LocationService.last?.coord ?: model.userLatLng)?.let { Position(it.lng, it.lat) } ?: Position(0.0, 0.0)
    }
    val state = rememberMapState(baseStyle = razornavMap.baseStyle,
        initialCameraPosition = CameraPosition(center = initialPos, zoom = 15.0))
    val scope = rememberCoroutineScope()
    DisposableEffect(state) {
        razornavMap.attach(state, scope)
        // Only if this is still the map in use: the car's screen may have taken over already.
        onDispose { razornavMap.detach(state) }
    }
    // RazorNav's own style has loaded (not the empty one shown while it's fetched): go live.
    LaunchedEffect(state) {
        snapshotFlow { state.style.loadState to state.style.baseStyle }.collect { (load, base) ->
            if (load == StyleLoadState.Ready && razornavMap.isRazorNavStyle(base)) razornavMap.styleLoaded()
        }
    }
    LaunchedEffect(state) {
        state.events.collect { e ->
            when (e) {
                is MapEvent.CameraMoveStarted -> if (state.cameraMoveReason == CameraMoveReason.Gesture) razornavMap.gestureMove()
                is MapEvent.CameraMoved -> razornavMap.cameraMoved()
                is MapEvent.CameraMoveEnded -> razornavMap.cameraIdle()
                else -> {}
            }
        }
    }
    val interactions = remember(razornavMap) {
        MapInteractions {
            callbacks {
                click { onEvent { e -> e.position?.let { razornavMap.tapped(LatLng(it.latitude, it.longitude)) }; ClickResult.Consume } }
                longClick { onEvent { e -> e.position?.let { razornavMap.pressed(LatLng(it.latitude, it.longitude)) }; ClickResult.Consume } }
            }
            camera {
                pan { onStart { razornavMap.gestureStarted(pan = true) } }
                rotate { onStart { razornavMap.gestureStarted(pan = false) } }
            }
        }
    }
    MaplibreMap(modifier, state, interactions = interactions, overlay = {
        Box(Modifier.fillMaxSize().navigationBarsPadding()) {
            MapCredits(Modifier.align(Alignment.BottomStart).padding(start = 8.dp), dock = model.nav == null && model.tab == AppTab.MAP)
        }
        MapCover(visible = !razornavMap.drawn)
    })
}

/**
 * Shown while the map starts, in the map's own land colour with a faint RazorNav, so the first
 * seconds look like the map loading rather than a black screen. (With a big offline download the
 * map engine needs a few seconds to open its store.) It fades away once the map has drawn.
 */
@Composable
private fun MapCover(visible: Boolean) {
    val dark = LocalDark.current
    val styleMode = LocalMapStyle.current
    val coverColor = when (styleMode) {
        MapStyleMode.DAY -> Color(0xFFF8F9FA)
        MapStyleMode.DUSK -> Color(0xFF1E2433)
        MapStyleMode.NIGHT -> Color(0xFF171C26)
    }
    AnimatedVisibility(visible, enter = EnterTransition.None, exit = fadeOut(tween(350))) {
        // The faint RazorNav breathes slowly (a calm fade up and down) so it is clear the map is on its way.
        val breath by rememberInfiniteTransition().animateFloat(0.15f, 0.55f,
            infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse))
        Box(Modifier.fillMaxSize().background(coverColor), contentAlignment = Alignment.Center) {
            RazorNavBadge(Modifier.size(56.dp).alpha(if (dark) breath else breath + 0.15f))
        }
    }
}

/**
 * The map's small "i" with its data credits (OpenStreetMap, Esri...). It starts folded, as the old apps
 * did, so the credits never sit over the tabs at the bottom; a tap opens them, moving the map folds them.
 */
@Composable
private fun MapCredits(modifier: Modifier, dock: Boolean = false) {
    val map = LocalMapState.current ?: return
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(map) {
        snapshotFlow { map.isCameraMoving && map.cameraMoveReason == CameraMoveReason.Gesture }.collect { if (it) open = false }
    }
    val credits by remember(map.style) { derivedStateOf { map.style.attributions() } }
    if (credits.isEmpty()) return
    Row(modifier.padding(bottom = 8.dp).background(if (open) AttributionDefaults.ContainerColor else Color.Transparent, RoundedCornerShape(24.dp))
        .pointerInput(Unit) {}, verticalAlignment = Alignment.CenterVertically) {
        AttributionDefaults.button { open = !open }
        if (open) AttributionLinks(credits, Modifier.padding(end = 16.dp, top = 8.dp, bottom = 8.dp))
    }
}
