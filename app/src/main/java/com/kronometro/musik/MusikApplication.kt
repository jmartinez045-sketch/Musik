package com.kronometro.musik

import android.app.Application
import com.kronometro.musik.di.AppContainer
import com.kronometro.musik.di.DefaultAppContainer

class MusikApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }
}
