package com.example.razornav

import android.app.Application

/** Starts once per launch: tells the shared app where it lives, then starts it. */
class RazorNavApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidHost.app = this
        DriveService.notificationIcon = R.drawable.ic_shortcut_car
        RazorNav.start()
    }
}
