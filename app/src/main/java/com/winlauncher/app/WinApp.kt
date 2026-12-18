package com.winlauncher.app

import android.app.Application
import android.content.res.Configuration
import com.winlauncher.app.core.CrashLog
import com.winlauncher.app.core.Lang

/** The app process: sets up the crash log first, before any screen or service runs. */
class WinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this, BuildConfig.VERSION_NAME)
        Lang.apply(this)
        com.winlauncher.app.core.LockScreen.install(this)
    }

    /** The phone's language may have changed: the launcher follows it. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Lang.apply(this)
    }
}
