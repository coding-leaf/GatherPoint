package com.gatherpoint.mvp

import android.app.Application
import com.amap.api.maps.MapsInitializer
import com.gatherpoint.mvp.di.AppContainer

/**
 * Application entry point.
 *
 * CRITICAL HARD REDLINE: Amap privacy compliance APIs MUST be invoked BEFORE any `MapView`
 * is instantiated anywhere in the process.
 */
class GatherPointApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MapsInitializer.updatePrivacyShow(this, true, true)
        MapsInitializer.updatePrivacyAgree(this, true)
        container = AppContainer(this)
    }
}
