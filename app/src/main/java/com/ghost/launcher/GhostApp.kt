package com.ghost.launcher

import android.app.Application
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.theme.ThemeStore

class GhostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Downloads.init(this)
        ThemeStore.init(this)
    }
}
