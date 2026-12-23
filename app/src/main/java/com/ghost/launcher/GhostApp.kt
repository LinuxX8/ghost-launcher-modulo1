package com.ghost.launcher

import android.app.Application

class GhostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GhostUi.init(this)
    }
}
