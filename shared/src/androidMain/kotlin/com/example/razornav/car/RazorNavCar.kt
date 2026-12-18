package com.example.razornav.car

import android.app.Presentation
import android.content.Intent
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.validation.HostValidator
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.razornav.AppModel
import com.example.razornav.RazorNav
import com.example.razornav.RazorNavMapEffects
import com.example.razornav.RazorNavMapView
import com.example.razornav.RazorNavTheme

/**
 * RazorNav on a car's screen (Android Auto). The car draws its own turn card, buttons and lists from
 * what RazorNav tells it ([CarHomeScreen]); the map behind them is RazorNav's real map, drawn onto the
 * surface the car hands over ([CarMapSurface]). While the car is connected the phone shows a plain
 * card: there is one live map, and it is on the car's screen.
 *
 * RazorNav isn't in Google Play, so Android Auto lists it only with "Unknown sources" switched on in
 * Android Auto's developer settings.
 */
class RazorNavCarService : CarAppService() {
    /**
     * Who may show RazorNav on a car's screen: Android Auto and the car makers' own systems, checked by
     * their signatures (the list that comes with Android's car library). Any other app asking is
     * turned away, so nothing else on the phone can pose as a car to see the map and the trip.
     * A test build on the emulator takes any host, for the desk "car" used to try it.
     */
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        else HostValidator.Builder(applicationContext).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()
    override fun onCreateSession(): Session = RazorNavCarSession()
}

class RazorNavCarSession : Session() {
    private var surface: CarMapSurface? = null

    override fun onCreateScreen(intent: Intent): Screen {
        RazorNav.start()
        val model = RazorNav.model
        val map = CarMapSurface(carContext, model)
        surface = map
        val screen = CarHomeScreen(carContext, model)
        map.homeScreen = screen
        runCatching { carContext.getCarService(AppManager::class.java).setSurfaceCallback(map) }
        RazorNav.carConnected(true)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                surface?.release()
                surface = null
                RazorNav.carConnected(false)
            }
        })
        return screen
    }
}

/** What a Compose screen needs around it when it isn't in an Activity. */
private class SurfaceOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start(view: ComposeView) {
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun stop() {
        if (registry.currentState == Lifecycle.State.DESTROYED) return
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}

/**
 * RazorNav's map on the surface the car gives: the surface becomes a small private display, and the
 * same map the phone shows (same style, route line, cameras, car arrow and driving camera) is put
 * on it. Used by Android Auto, and by nothing else.
 */
class CarMapSurface(private val context: android.content.Context, private val model: AppModel) : SurfaceCallback {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var display: VirtualDisplay? = null
    private var window: Presentation? = null
    private var owner: SurfaceOwner? = null
    private var size = Triple(0, 0, 160)
    private var wakeToken by mutableIntStateOf(0)
    private var stopButtonBounds: androidx.compose.ui.geometry.Rect? = null
    var homeScreen: CarHomeScreen? = null

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val s = container.surface ?: return
        show(s, container.width, container.height, container.dpi)
    }

    override fun onClick(x: Float, y: Float) {
        val bounds = stopButtonBounds
        if (bounds != null &&
            x >= bounds.left - 18f &&
            x <= bounds.right + 18f &&
            y >= bounds.top - 18f &&
            y <= bounds.bottom + 18f
        ) {
            mainHandler.post {
                model.endNavigation()
                homeScreen?.wakeActionStrips()
            }
            return
        }
        wakeToken++
        homeScreen?.wakeActionStrips()
    }

    /** Puts the map on [s]. Also what the on-phone check of this code calls, with a surface of its own. */
    fun show(s: android.view.Surface, width: Int, height: Int, dpi: Int) {
        release()
        if (width <= 0 || height <= 0) return
        size = Triple(width, height, dpi.coerceAtLeast(80))
        runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            val vd = dm.createVirtualDisplay("RazorNav car map", width, height, size.third, s,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
            display = vd
            val p = Presentation(context, vd.display)
            val view = ComposeView(p.context)
            val o = SurfaceOwner()
            owner = o
            o.start(view)
            view.setContent {
                RazorNavTheme {
                    CarMap(
                        model = model,
                        controlsAwakeToken = wakeToken,
                        onStopButtonBoundsChanged = { stopButtonBounds = it }
                    )
                }
            }
            p.setContentView(view)
            p.show()
            window = p
        }.onFailure { release() }
    }

    /** The part of the screen the car's own cards leave clear: the driving camera keeps the car arrow inside it. */
    override fun onVisibleAreaChanged(visibleArea: Rect) {
        val (w, h, dpi) = size
        if (w == 0 || visibleArea.isEmpty) return
        val d = dpi / 160f
        val left = visibleArea.left / d
        val top = visibleArea.top / d
        val right = visibleArea.right / d
        val bottom = visibleArea.bottom / d
        model.carVisibleArea = floatArrayOf(left, top, right, bottom)
        model.glide.carInsets = floatArrayOf(left, top, (w - visibleArea.right) / d, (h - visibleArea.bottom) / d + 24f)
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        val (w, _, dpi) = size
        if (w == 0 || stableArea.isEmpty) return
        val d = dpi / 160f
        model.carStableArea = floatArrayOf(stableArea.left / d, stableArea.top / d, stableArea.right / d, stableArea.bottom / d)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        model.scrollBy(distanceX, distanceY)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        model.scrollBy(-velocityX * 0.05f, -velocityY * 0.05f)
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        model.scaleBy(focusX, focusY, scaleFactor)
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) = release()

    fun release() {
        stopButtonBounds = null
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { window?.dismiss() }
        window = null
        runCatching { owner?.stop() }
        owner = null
        runCatching { display?.release() }
        display = null
    }
}

@Composable
private fun CarMap(
    model: AppModel,
    controlsAwakeToken: Int,
    onStopButtonBoundsChanged: (androidx.compose.ui.geometry.Rect?) -> Unit
) {
    val razornavMap = remember { RazorNav.mapFor(model) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        model.mapWidthDp = maxWidth.value
        model.mapHeightDp = maxHeight.value
        model.glide.heightDp = maxHeight.value
        RazorNavMapEffects(model, razornavMap)
        RazorNavMapView(model, razornavMap, Modifier.fillMaxSize())
        com.example.razornav.ui.CarScreenPuck(model, maxWidth.value)
        CarTurnBannerOverlay(model)
        CarTripBannerOverlay(
            model = model,
            onStopButtonBoundsChanged = onStopButtonBoundsChanged
        )
        CarSpeedHudOverlay(model, maxWidth.value, maxHeight.value, controlsAwakeToken = controlsAwakeToken)
    }
}