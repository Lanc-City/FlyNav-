package com.example.razornav.car

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Distance
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.razornav.AppModel
import com.example.razornav.Fmt
import com.example.razornav.TurnArrow
import com.example.razornav.core.ManeuverType
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** Distances the way RazorNav words them on the phone (yards and miles in Britain), as the car wants them. */
internal object CarDistance {
    fun of(meters: Double): Distance {
        val m = max(meters, 0.0)
        if (Fmt.metric) {
            return when {
                m < 950 -> Distance.create(((m / 10).roundToInt() * 10).toDouble(), Distance.UNIT_METERS)
                m < 9_950 -> Distance.create(m / 1000, Distance.UNIT_KILOMETERS_P1)
                else -> Distance.create(m / 1000, Distance.UNIT_KILOMETERS)
            }
        }
        if (Fmt.yards) {
            val yd = m * 1.09361
            if (yd < 500) return Distance.create(max((yd / 10).roundToInt() * 10, 10).toDouble(), Distance.UNIT_YARDS)
        } else {
            val ft = m * 3.28084
            if (ft < 1000) return Distance.create(max((ft / 50).roundToInt() * 50, 50).toDouble(), Distance.UNIT_FEET)
        }
        val mi = m / 1609.344
        return if (mi < 9.95) Distance.create(mi, Distance.UNIT_MILES_P1) else Distance.create(mi, Distance.UNIT_MILES)
    }

    /** Changes only when the words on screen would, so the car isn't asked to redraw for nothing. */
    fun key(meters: Double): String = Fmt.distance(max(meters, 0.0))
}

internal object CarTurn {
    /** The car's own name for each of RazorNav's turns. Roundabouts go clockwise where you drive on the left. */
    fun maneuver(m: com.example.razornav.core.Maneuver, leftTraffic: Boolean): Maneuver {
        val type = when (m.type) {
            ManeuverType.DEPART -> Maneuver.TYPE_DEPART
            ManeuverType.ARRIVE -> Maneuver.TYPE_DESTINATION
            ManeuverType.STRAIGHT -> Maneuver.TYPE_STRAIGHT
            ManeuverType.TURN_LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
            ManeuverType.TURN_RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
            ManeuverType.SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
            ManeuverType.SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
            ManeuverType.SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
            ManeuverType.SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
            ManeuverType.UTURN -> if (leftTraffic) Maneuver.TYPE_U_TURN_RIGHT else Maneuver.TYPE_U_TURN_LEFT
            ManeuverType.MERGE -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
            ManeuverType.RAMP_LEFT -> Maneuver.TYPE_OFF_RAMP_NORMAL_LEFT
            ManeuverType.RAMP_RIGHT -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
            ManeuverType.FORK_LEFT -> Maneuver.TYPE_FORK_LEFT
            ManeuverType.FORK_RIGHT -> Maneuver.TYPE_FORK_RIGHT
            ManeuverType.KEEP_LEFT -> Maneuver.TYPE_KEEP_LEFT
            ManeuverType.KEEP_RIGHT -> Maneuver.TYPE_KEEP_RIGHT
            ManeuverType.ROUNDABOUT -> when {
                m.exit != null && m.exit!! in 1..19 -> if (leftTraffic) Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CW else Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW
                else -> if (leftTraffic) Maneuver.TYPE_ROUNDABOUT_ENTER_CW else Maneuver.TYPE_ROUNDABOUT_ENTER_CCW
            }
            ManeuverType.UNKNOWN -> Maneuver.TYPE_UNKNOWN
        }
        val b = Maneuver.Builder(type)
        if (type == Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CW || type == Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW) b.setRoundaboutExitNumber(m.exit!!)
        // The same arrow RazorNav draws in its own notification.
        runCatching { b.setIcon(CarIcon.Builder(IconCompat.createWithBitmap(TurnArrow.bitmap(m.type, 128))).build()) }
        return b.build()
    }
}

private fun carIcon(context: CarContext, resId: Int): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(context, resId)).build()

/**
 * The screen the car shows over the map. Stock turn and trip cards are omitted so the custom
 * virtual display overlays render cleanly without duplicate stock cards.
 */
class CarHomeScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    private val scope = MainScope()
    private var guiding = false
    private var wakeCount = 0

    fun wakeActionStrips() {
        Handler(Looper.getMainLooper()).post {
            wakeCount++
            invalidate()
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                runCatching {
                    carContext.getCarService(NavigationManager::class.java).setNavigationManagerCallback(object : NavigationManagerCallback {
                        override fun onStopNavigation() { model.endNavigation() }
                        override fun onAutoDriveEnabled() {}
                    })
                }
                scope.launch { snapshotFlow { key() }.collect { tellCar(); invalidate() } }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                if (guiding) runCatching { carContext.getCarService(NavigationManager::class.java).navigationEnded() }
                runCatching { carContext.getCarService(NavigationManager::class.java).clearNavigationManagerCallback() }
                scope.cancel()
            }
        })
    }

    /** Everything the car's card shows, as text: when it changes, the card is drawn again. */
    private fun key(): String {
        val n = model.nav ?: return "idle|${model.directions != null}|$wakeCount"
        val p = n.progress
        return listOf(n.arrived, n.rerouting, p?.nextIndex, p?.let { CarDistance.key(it.distanceToNext) }, p?.let { (it.remainingSeconds / 60).roundToInt() },
            p?.let { CarDistance.key(it.remainingMeters) }, n.route.id, wakeCount).joinToString("|")
    }

    /** The car is told when guidance starts and stops (it quietens other apps' directions, and can stop ours). */
    private fun tellCar() {
        val on = model.nav?.let { !it.arrived } ?: false
        if (on == guiding) return
        guiding = on
        runCatching {
            val nm = carContext.getCarService(NavigationManager::class.java)
            if (on) nm.navigationStarted() else nm.navigationEnded()
        }
    }

    override fun onGetTemplate(): Template {
        val t = NavigationTemplate.Builder()

        // MapActionStrip with Action.PAN, Zoom In, Zoom Out, and Recenter actions (0 custom titles)
        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_zoom_in))
                .setOnClickListener { model.zoomIn() }
                .build())
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_zoom_out))
                .setOnClickListener { model.zoomOut() }
                .build())
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_recenter))
                .setOnClickListener { model.recenter() }
                .build())
            .build()
        t.setMapActionStrip(mapActionStrip)

        // Top ActionStrip: icon-only actions matching the host's circular action buttons
        val topActionStrip = ActionStrip.Builder()
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_search))
                .setOnClickListener { screenManager.push(CarSearchScreen(carContext, model)) }
                .build())
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_recent_saved))
                .setOnClickListener { screenManager.push(CarRecentSavedScreen(carContext, model)) }
                .build())
            .addAction(Action.Builder()
                .setIcon(carIcon(carContext, com.example.razornav.shared.R.drawable.ic_settings))
                .setOnClickListener { screenManager.push(CarSettingsScreen(carContext, model)) }
                .build())
            .build()

        t.setActionStrip(topActionStrip)
        return t.build()
    }
}