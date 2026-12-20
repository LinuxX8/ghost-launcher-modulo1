package com.ghost.launcher

import android.app.Application
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.theme.ThemeStore
import com.ghost.launcher.versions.GhostPaths
import com.ghost.launcher.versions.ProfileStore

class GhostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Downloads.init(this)
        ThemeStore.init(this)
        GhostPaths.init(this)
        ProfileStore.init(this)
    }
}
