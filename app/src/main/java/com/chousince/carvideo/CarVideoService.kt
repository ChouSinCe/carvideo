package com.chousince.carvideo

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * Entry point that Android Auto binds to. Declared as a NAVIGATION-category app,
 * because only navigation apps get a raw drawing surface on the car screen,
 * which is what we draw the video onto.
 */
class CarVideoService : CarAppService() {
    // Sideloaded personal app: accept any Android Auto host.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = PlayerScreen(carContext)
    }
}
