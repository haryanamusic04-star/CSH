package com.example

import android.app.Application
import com.example.ads.AdManager
import com.example.data.local.PreferencesManager

class CscSevaApp : Application() {

    lateinit var preferencesManager: PreferencesManager
        private set

    lateinit var adManager: AdManager
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(applicationContext)
        adManager = AdManager(applicationContext)
        adManager.initialize()
    }
}
