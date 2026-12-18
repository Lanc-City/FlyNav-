package com.example.razornav.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ForegroundCarColorSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.toColorInt
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.razornav.AppModel
import com.example.razornav.AppSettings
import com.example.razornav.Category
import com.example.razornav.Fmt
import com.example.razornav.core.Place
import com.example.razornav.core.PlaceSearch
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Full-color Waze-style icons drawn onto bitmaps so Android Auto preserves their colors. */
private object SearchRowIcons {
    private const val SIZE = 128

    private fun makeIcon(draw: (Canvas) -> Unit): CarIcon {
        val bitmap = createBitmap(SIZE, SIZE)
        draw(Canvas(bitmap))
        return CarIcon.Builder(IconCompat.createWithBitmap(bitmap)).build()
    }

    private fun strokePaint(width: Float = 6f, color: Int = Color.WHITE): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    fun categories(): CarIcon = makeIcon { c ->
        val gap = 8f
        val r = 18f
        val quads = listOf(
            RectF(16f, 16f, 64f - gap / 2f, 64f - gap / 2f) to "#B388FF".toColorInt(),
            RectF(64f + gap / 2f, 16f, 112f, 64f - gap / 2f) to "#4FC3F7".toColorInt(),
            RectF(16f, 64f + gap / 2f, 64f - gap / 2f, 112f) to "#81C784".toColorInt(),
            RectF(64f + gap / 2f, 64f + gap / 2f, 112f, 112f) to "#FFD54F".toColorInt()
        )
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val outline = strokePaint(7f)
        quads.forEach { (rect, color) ->
            fill.color = color
            c.drawRoundRect(rect, r, r, fill)
            c.drawRoundRect(rect, r, r, outline)
        }
    }

    fun home(): CarIcon = makeIcon { c ->
        val wall = RectF(34f, 58f, 94f, 106f)
        c.drawRoundRect(wall, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FFCCBC".toColorInt() })
        c.drawRoundRect(wall, 10f, 10f, strokePaint(7f))

        val roof = Path().apply {
            moveTo(64f, 20f)
            lineTo(112f, 60f)
            lineTo(98f, 60f)
            lineTo(64f, 32f)
            lineTo(30f, 60f)
            lineTo(16f, 60f)
            close()
        }
        c.drawPath(roof, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FF7043".toColorInt() })
        c.drawPath(roof, strokePaint(7f))

        c.drawRoundRect(
            RectF(54f, 74f, 74f, 106f),
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#3E2723".toColorInt() }
        )
    }

    fun recent(): CarIcon = makeIcon { c ->
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#FF8A65".toColorInt()
            style = Paint.Style.STROKE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawCircle(64f, 64f, 40f, ring)
        c.drawCircle(64f, 64f, 33f, strokePaint(7f))
        c.drawLine(64f, 42f, 64f, 64f, strokePaint(7f))
        c.drawLine(64f, 64f, 80f, 74f, strokePaint(7f))
    }

    fun pin(): CarIcon = makeIcon { c ->
        val pinPath = Path().apply {
            moveTo(64f, 114f)
            cubicTo(30f, 80f, 28f, 58f, 28f, 48f)
            arcTo(RectF(28f, 14f, 100f, 86f), 180f, 180f, false)
            cubicTo(100f, 58f, 98f, 80f, 64f, 114f)
            close()
        }
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FF5252".toColorInt() })
        c.drawPath(pinPath, strokePaint(6f))
        c.drawCircle(64f, 50f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(64f, 50f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#D32F2F".toColorInt() })
    }

    fun forCategory(label: String): CarIcon = when (label.lowercase()) {
        "gas", "fuel" -> makeIcon { c ->
            val body = RectF(32f, 24f, 84f, 104f)
            c.drawRoundRect(body, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#26A69A".toColorInt() })
            c.drawRoundRect(body, 12f, 12f, strokePaint(7f))
            c.drawRoundRect(
                RectF(42f, 36f, 74f, 56f),
                6f,
                6f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            )
            c.drawLine(84f, 44f, 98f, 58f, strokePaint(7f, "#26A69A".toColorInt()))
            c.drawLine(98f, 58f, 98f, 92f, strokePaint(7f, "#26A69A".toColorInt()))
        }
        "food", "restaurants" -> makeIcon { c ->
            val p = strokePaint(8f, "#FF7043".toColorInt())
            c.drawLine(44f, 26f, 44f, 102f, p)
            c.drawLine(32f, 26f, 32f, 52f, p)
            c.drawLine(56f, 26f, 56f, 52f, p)
            c.drawOval(RectF(74f, 26f, 100f, 64f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#42A5F5".toColorInt() })
            c.drawLine(87f, 64f, 87f, 102f, strokePaint(8f, "#42A5F5".toColorInt()))
        }
        "parking" -> makeIcon { c ->
            val badge = RectF(24f, 20f, 104f, 108f)
            c.drawRoundRect(badge, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#29B6F6".toColorInt() })
            c.drawRoundRect(badge, 24f, 24f, strokePaint(7f))
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 54f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            c.drawText("P", 64f, 82f, text)
        }
        "coffee" -> makeIcon { c ->
            val cup = RectF(30f, 44f, 90f, 98f)
            c.drawRoundRect(cup, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#8D6E63".toColorInt() })
            c.drawRoundRect(cup, 14f, 14f, strokePaint(7f))
            c.drawArc(RectF(82f, 52f, 106f, 84f), -90f, 180f, false, strokePaint(7f, "#FFAB91".toColorInt()))
            c.drawLine(46f, 20f, 46f, 34f, strokePaint(6f, "#FFCC80".toColorInt()))
            c.drawLine(66f, 18f, 66f, 34f, strokePaint(6f, "#FFCC80".toColorInt()))
        }
        "shopping" -> makeIcon { c ->
            val bag = RectF(26f, 42f, 102f, 106f)
            c.drawRoundRect(bag, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#EC407A".toColorInt() })
            c.drawRoundRect(bag, 14f, 14f, strokePaint(7f))
            c.drawArc(RectF(44f, 20f, 84f, 58f), 180f, 180f, false, strokePaint(7f, "#F8BBD0".toColorInt()))
        }
        "pharmacies", "pharmacy" -> makeIcon { c ->
            val pill = RectF(24f, 42f, 104f, 86f)
            c.drawRoundRect(pill, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            c.drawRoundRect(
                RectF(64f, 42f, 104f, 86f),
                22f,
                22f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#EF5350".toColorInt() }
            )
            c.drawRoundRect(pill, 22f, 22f, strokePaint(7f))
        }
        "crisis" -> makeIcon { c ->
            val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#FFA726".toColorInt() }
            c.drawCircle(64f, 64f, 42f, circle)
            c.drawCircle(64f, 64f, 42f, strokePaint(7f))
            val bang = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#111827".toColorInt()
                textSize = 54f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            c.drawText("!", 64f, 83f, bang)
        }
        else -> pin()
    }
}

private fun greenDistanceSubtitle(address: String?, distanceMeters: Double?): CharSequence? {
    val dist = distanceMeters?.let { Fmt.distance(it) }
    val parts = listOfNotNull(address?.takeIf { it.isNotBlank() }, dist)
    if (parts.isEmpty()) return null
    val full = parts.joinToString(" · ")
    if (dist == null) return full
    val span = SpannableString(full)
    val start = full.lastIndexOf(dist)
    if (start >= 0) {
        span.setSpan(
            ForegroundCarColorSpan.create(CarColor.GREEN),
            start,
            start + dist.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    return span
}

private fun formatPreviewDuration(seconds: Double): String {
    val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    if (minutes < 60) return "$minutes min"
    val hours = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) "$hours hr" else "$hours hr $rem min"
}

private fun formatEtaTime(durationSeconds: Double): String {
    val etaMillis = System.currentTimeMillis() + (durationSeconds * 1000.0).toLong()
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(etaMillis))
}

fun launchCarRoutePreview(
    screenManager: androidx.car.app.ScreenManager,
    carContext: CarContext,
    model: AppModel,
    place: Place
) {
    model.closeDirections()
    model.openDirections(place)
    screenManager.push(CarRoutePreviewScreen(carContext, model))
}

/**
 * Route preview screen on Android Auto using [NavigationTemplate].
 */
private class CarRoutePreviewScreen(
    context: CarContext,
    private val model: AppModel
) : Screen(context) {

    private val scope = MainScope()

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                scope.launch {
                    snapshotFlow {
                        val d = model.directions
                        listOf(
                            d?.destination?.id,
                            d?.current?.size,
                            d?.selected,
                            d?.loading?.contains(d.mode),
                            d?.errors?.get(d.mode)
                        ).joinToString("|")
                    }.collect { invalidate() }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                model.closeDirections()
                scope.cancel()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val d = model.directions
        val routes = d?.current.orEmpty()
        val selectedIndex = if (routes.isNotEmpty()) {
            (d?.selected ?: 0).coerceIn(0, routes.lastIndex)
        } else {
            0
        }
        val activeRoute = routes.getOrNull(selectedIndex)

        val actionStripBuilder = ActionStrip.Builder()
        if (routes.size > 1) {
            val nextIndex = (selectedIndex + 1) % routes.size
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Route ${nextIndex + 1}")
                    .setOnClickListener {
                        model.selectRoute(nextIndex)
                        model.frameRoute()
                        invalidate()
                    }
                    .build()
            )
        }
        if (activeRoute != null) {
            val eta = formatEtaTime(activeRoute.durationSeconds)
            val dist = Fmt.distance(activeRoute.distanceMeters)
            val dur = formatPreviewDuration(activeRoute.durationSeconds)
            val summaryLine = "$dur · $eta · $dist"
            if (summaryLine.isNotEmpty()) {
                actionStripBuilder.addAction(
                    Action.Builder()
                        .setTitle("Start")
                        .setOnClickListener {
                            model.startNavigation()
                            screenManager.popToRoot()
                        }
                        .build()
                )
            }
        } else {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Back")
                    .setOnClickListener {
                        model.closeDirections()
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.PAN)
                    .build()
            )
            .build()
    }
}

/** Menu list screen showing nearby places for a selected category with distance in green. */
class CarCategoryPlacesScreen(
    context: CarContext,
    private val model: AppModel,
    private val categoryLabel: String,
    private val query: String
) : Screen(context) {
    private val scope = MainScope()
    private var job: Job? = null
    private var places: List<Place> = emptyList()
    private var loading = true

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                loadPlaces()
            }

            override fun onDestroy(owner: LifecycleOwner) {
                job?.cancel()
                scope.cancel()
            }
        })
    }

    private fun loadPlaces() {
        job?.cancel()
        loading = true
        invalidate()
        job = scope.launch {
            val center = model.userLatLng ?: model.viewport.first
            val found = runCatching {
                PlaceSearch.search(query, center, null, !AppSettings.noGoogle).places
            }.getOrDefault(emptyList())
            places = found
                .map { place ->
                    place.copy(distanceMeters = model.userLatLng?.distanceTo(place.location))
                }
                .sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
                .take(6)
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        @Suppress("DEPRECATION")
        val builder = ListTemplate.Builder()
            .setTitle(categoryLabel)
            .setHeaderAction(Action.BACK)
            .setLoading(loading)

        if (!loading) {
            val list = ItemList.Builder()
            places.forEach { place ->
                val row = Row.Builder()
                    .setTitle(place.name.ifBlank { categoryLabel })
                    .setImage(SearchRowIcons.pin())
                    .setOnClickListener {
                        launchCarRoutePreview(screenManager, carContext, model, place)
                    }
                greenDistanceSubtitle(place.address, place.distanceMeters)?.let { row.addText(it) }
                list.addItem(row.build())
            }
            if (places.isEmpty()) {
                list.setNoItemsMessage("No $categoryLabel spots found nearby.")
            }
            builder.setSingleList(list.build())
        }

        return builder.build()
    }
}

/** Menu list screen for Categories (`Gas`, `Food`, `Parking`, `Coffee`, `Shopping`, `Pharmacies`, `Crisis`). */
class CarCategoriesScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        Category.all.take(8).forEach { category ->
            val row = Row.Builder()
                .setTitle(category.label)
                .setImage(SearchRowIcons.forCategory(category.label))
                .setOnClickListener {
                    screenManager.push(
                        CarCategoryPlacesScreen(
                            context = carContext,
                            model = model,
                            categoryLabel = category.label,
                            query = category.query
                        )
                    )
                }
                .build()
            list.addItem(row)
        }
        @Suppress("DEPRECATION")
        return ListTemplate.Builder()
            .setSingleList(list.build())
            .setTitle("Categories")
            .setHeaderAction(Action.BACK)
            .build()
    }
}

/** Dedicated Recent destinations screen with clock icons on each row. */
class CarRecentScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        val recent = AppSettings.recentPlaces
        recent.forEach { place ->
            val row = Row.Builder()
                .setTitle(place.name.ifBlank { "Recent place" })
                .setImage(SearchRowIcons.recent())
                .setOnClickListener {
                    launchCarRoutePreview(screenManager, carContext, model, place)
                }
            greenDistanceSubtitle(
                place.address,
                place.distanceMeters ?: model.userLatLng?.distanceTo(place.location)
            )?.let { row.addText(it) }
            list.addItem(row.build())
        }
        if (recent.isEmpty()) {
            list.setNoItemsMessage("No recent places yet.")
        }
        @Suppress("DEPRECATION")
        return ListTemplate.Builder()
            .setSingleList(list.build())
            .setTitle("Recent")
            .setHeaderAction(Action.BACK)
            .build()
    }
}

/** Search screen with blank search hint, Categories, optional Home shortcut when saved, and Recent. */
class CarSearchScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    private val scope = MainScope()
    private var job: Job? = null
    private var results: List<Place> = emptyList()
    private var loading = false
    private var currentQuery = ""
    private var asked = ""

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                job?.cancel()
                scope.cancel()
            }
        })
    }

    private fun openRoutePreview(place: Place) {
        job?.cancel()
        loading = false
        launchCarRoutePreview(screenManager, carContext, model, place)
    }

    private fun runSearch(text: String, debounce: Duration) {
        currentQuery = text
        val q = text.trim()
        job?.cancel()
        if (q.length < 2) {
            results = emptyList()
            loading = false
            asked = q
            invalidate()
            return
        }
        job = scope.launch {
            delay(debounce)
            loading = true
            asked = q
            invalidate()
            val center = model.userLatLng ?: model.viewport.first
            val found = runCatching {
                PlaceSearch.search(q, center, null, !AppSettings.noGoogle).places
            }.getOrDefault(emptyList())
            results = found.take(6).map { place ->
                place.copy(distanceMeters = model.userLatLng?.distanceTo(place.location))
            }
            loading = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) = runSearch(searchText, 700.milliseconds)
            override fun onSearchSubmitted(searchText: String) = runSearch(searchText, Duration.ZERO)
        })
            .setHeaderAction(Action.BACK)
            .setShowKeyboardByDefault(false)
            .setSearchHint("")

        if (loading) {
            builder.setLoading(true)
            return builder.build()
        }

        val list = ItemList.Builder()
        val trimmed = currentQuery.trim()

        if (trimmed.length < 2) {
            // 1. Categories
            list.addItem(
                Row.Builder()
                    .setTitle("Categories")
                    .setImage(SearchRowIcons.categories())
                    .setOnClickListener { screenManager.push(CarCategoriesScreen(carContext, model)) }
                    .build()
            )

            // 2. Home shortcut only when a Home address is saved
            val homePlace = AppSettings.home
            if (homePlace != null) {
                list.addItem(
                    Row.Builder()
                        .setTitle("Home")
                        .apply {
                            greenDistanceSubtitle(
                                homePlace.address ?: homePlace.name,
                                model.userLatLng?.distanceTo(homePlace.location)
                            )?.let { addText(it) }
                        }
                        .setImage(SearchRowIcons.home())
                        .setOnClickListener {
                            openRoutePreview(homePlace)
                        }
                        .build()
                )
            }

            // 3. Recent
            list.addItem(
                Row.Builder()
                    .setTitle("Recent")
                    .setImage(SearchRowIcons.recent())
                    .setOnClickListener { screenManager.push(CarRecentScreen(carContext, model)) }
                    .build()
            )
        } else {
            results.forEach { place ->
                val isHome = AppSettings.home?.id == place.id
                val icon = if (isHome) SearchRowIcons.home() else SearchRowIcons.pin()
                val row = Row.Builder()
                    .setTitle(if (isHome) "Home" else place.name.ifBlank { "Place" })
                    .setImage(icon)
                    .setOnClickListener {
                        openRoutePreview(place)
                    }
                greenDistanceSubtitle(place.address, place.distanceMeters)?.let { row.addText(it) }
                list.addItem(row.build())
            }
            if (results.isEmpty()) {
                list.setNoItemsMessage("Nothing found for \"$asked\"")
            }
        }

        builder.setItemList(list.build())
        return builder.build()
    }
}