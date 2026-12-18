package com.example.razornav.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.example.razornav.AppModel
import com.example.razornav.AppSettings
import com.example.razornav.ThemeMode

/** Settings screen for Day/Dusk/Night theme, traffic/alerts, and route preferences using ListTemplate. */
class CarSettingsScreen(context: CarContext, private val model: AppModel) : Screen(context) {
    override fun onGetTemplate(): Template {
        val s = AppSettings
        val list = ItemList.Builder()

        val themeName = when (s.theme) {
            ThemeMode.LIGHT -> "Day"
            ThemeMode.DUSK -> "Dusk"
            ThemeMode.DARK -> "Night"
            ThemeMode.SYSTEM -> "System"
            ThemeMode.AUTO -> "Auto"
        }
        list.addItem(
            Row.Builder()
                .setTitle("Map Theme: $themeName")
                .addText("Tap to cycle theme (Day, Dusk, Night)")
                .setOnClickListener {
                    s.theme = when (s.theme) {
                        ThemeMode.LIGHT -> ThemeMode.DUSK
                        ThemeMode.DUSK -> ThemeMode.DARK
                        ThemeMode.DARK -> ThemeMode.AUTO
                        else -> ThemeMode.LIGHT
                    }
                    invalidate()
                }
                .build()
        )

        list.addItem(
            Row.Builder()
                .setTitle("Traffic & Alerts: ${if (s.wazeOn) "On" else "Off"}")
                .addText("Tap to toggle live traffic and road alerts")
                .setOnClickListener {
                    s.waze = !s.waze
                    invalidate()
                }
                .build()
        )

        list.addItem(
            Row.Builder()
                .setTitle("Avoid Tolls: ${if (s.avoidTolls) "Yes" else "No"}")
                .addText("Tap to toggle avoiding toll roads")
                .setOnClickListener {
                    s.avoidTolls = !s.avoidTolls
                    model.reloadRoutes()
                    invalidate()
                }
                .build()
        )

        list.addItem(
            Row.Builder()
                .setTitle("Avoid Highways: ${if (s.avoidHighways) "Yes" else "No"}")
                .addText("Tap to toggle avoiding highways/motorways")
                .setOnClickListener {
                    s.avoidHighways = !s.avoidHighways
                    model.reloadRoutes()
                    invalidate()
                }
                .build()
        )

        @Suppress("DEPRECATION")
        return ListTemplate.Builder()
            .setSingleList(list.build())
            .setTitle("Settings")
            .setHeaderAction(Action.BACK)
            .build()
    }
}
