package com.musadabwe.formatfactory

import android.app.Application

class FormatFactoryApp : Application() {

    override fun onCreate() {
        super.onCreate()
        INSTANCE = this
    }

    companion object {
        lateinit var INSTANCE: FormatFactoryApp
            private set
    }
}