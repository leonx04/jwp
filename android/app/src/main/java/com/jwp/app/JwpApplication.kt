package com.jwp.app

import android.app.Application
import com.jwp.app.core.di.AppContainer

class JwpApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
