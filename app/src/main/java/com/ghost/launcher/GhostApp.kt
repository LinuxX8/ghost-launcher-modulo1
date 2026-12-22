package com.ghost.launcher

import android.app.Application
import com.ghost.launcher.auth.AccountStore
import com.ghost.launcher.core.GLog
import com.ghost.launcher.core.RecentActivity
import com.ghost.launcher.core.Settings
import com.ghost.launcher.downloads.Downloads
import com.ghost.launcher.premium.Premium
import com.ghost.launcher.skin.SkinStore
import com.ghost.launcher.theme.ThemeStore
import com.ghost.launcher.versions.ProfileStore

class GhostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GLog.init(this)
        Settings.init(this)
        Downloads.init(this)
        ThemeStore.init(this)
        ProfileStore.init(this)
        RecentActivity.init(this)
        Premium.init(this)
        AccountStore.init(this)
        SkinStore.init(this)
    }
}
