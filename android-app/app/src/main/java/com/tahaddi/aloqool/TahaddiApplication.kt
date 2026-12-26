package com.tahaddi.aloqool

import android.app.Application
import com.tahaddi.aloqool.service.GlobalGameHealthEngine

/**
 * Custom Application entry point installing the GLOBAL GAME HEALTH ENGINE at process startup
 * before any Activity, Compose tree, or game engine initializes.
 */
class TahaddiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        GlobalGameHealthEngine.install(this)
    }
}
