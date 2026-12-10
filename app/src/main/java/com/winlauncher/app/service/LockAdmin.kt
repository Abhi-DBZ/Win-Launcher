package com.winlauncher.app.service

import android.app.admin.DeviceAdminReceiver

/**
 * Device admin used for one thing: locking the screen when Start is double-tapped. Turned on and
 * off in Win Settings; it must be off before Android lets the app be uninstalled.
 */
class LockAdmin : DeviceAdminReceiver()
