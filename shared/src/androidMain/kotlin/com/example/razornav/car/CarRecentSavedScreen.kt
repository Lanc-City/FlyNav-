package com.example.razornav.car

import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarLocation
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.Metadata
import androidx.car.app.model.Place
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.PlaceListNavigationTemplate
import com.example.razornav.AppModel
import com.example.razornav.AppSettings
import com.example.razornav.core.Place as AppPlace

/** "Recent / Saved": Home, Work, then saved and recent places using PlaceListNavigationTemplate with DistanceSpan and Metadata. */
class CarRecentSavedScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    override fun onGetTemplate(): Template {
        val s = AppSettings
        val list = ItemList.Builder()
        var n = 0
        val userLoc = model.userLatLng

        fun add(p: AppPlace, title: String = p.name) {
            if (n >= 6) return
            n++
            val row = Row.Builder().setTitle(title.ifBlank { "Place" }).setOnClickListener {
                model.driveTo(p)
                screenManager.popToRoot()
            }

            val distanceMeters = userLoc?.distanceTo(p.location) ?: 0.0
            val carDistance = CarDistance.of(distanceMeters)
            val addressText = (if (title == p.name) p.address else p.name)?.takeIf { it.isNotBlank() } ?: "Place"
            val spannable = SpannableString("· $addressText").apply {
                setSpan(DistanceSpan.create(carDistance), 0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            }
            row.addText(spannable)

            val carPlace = Place.Builder(CarLocation.create(p.location.lat, p.location.lng)).build()
            val metadata = Metadata.Builder().setPlace(carPlace).build()
            row.setMetadata(metadata)

            list.addItem(row.build())
        }

        s.home?.let { add(it, "Home") }
        s.work?.let { add(it, "Work") }
        val seen = HashSet<String>()
        (s.saved + s.recentPlaces).forEach { if (seen.add(it.id)) add(it) }
        if (n == 0) list.setNoItemsMessage("No saved or recent places yet.")
        @Suppress("DEPRECATION")
        return PlaceListNavigationTemplate.Builder()
            .setItemList(list.build())
            .setTitle("Recent / Saved")
            .setHeaderAction(Action.BACK)
            .build()
    }
}
