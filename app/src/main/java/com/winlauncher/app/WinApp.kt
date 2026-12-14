package com.winlauncher.app

import android.app.Application
import com.winlauncher.app.core.CrashLog

/** The app process: sets up the crash log first, before any screen or service runs. */
class WinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this, BuildConfig.VERSION_NAME)
    }
}
