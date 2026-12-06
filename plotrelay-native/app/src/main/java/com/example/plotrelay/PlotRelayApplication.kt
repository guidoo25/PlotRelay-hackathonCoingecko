package com.example.plotrelay

import android.app.Application
import app.rive.runtime.kotlin.core.Rive

class PlotRelayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Rive.init(this)
    }
}
