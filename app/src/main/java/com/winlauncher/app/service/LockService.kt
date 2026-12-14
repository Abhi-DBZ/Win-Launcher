package com.winlauncher.app.service

import android.accessibilityservice.AccessibilityService
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.winlauncher.app.data.LockMethod

/**
 * The "accessibility" way of double-tap-to-lock: an accessibility service that only ever presses Android's own
 * lock-screen action (Android 9 and later). It reads no screen content and gets no events.
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: LockService? = null

        /** Locks the phone at once; false when the service is not running. */
        fun lockNow(): Boolean {
            if (Build.VERSION.SDK_INT < 28) return false
            return instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
        }

        fun isOn(context: Context): Boolean {
            val me = ComponentName(context, LockService::class.java).flattenToString()
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return on.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}

/** Whether the phone allows the chosen way of double-tap-to-lock. */
object ScreenLock {
    fun ready(context: Context, method: LockMethod): Boolean = when (method) {
        LockMethod.Screen -> Settings.System.canWrite(context)
        LockMethod.Access -> Build.VERSION.SDK_INT >= 28 && LockService.isOn(context)
        LockMethod.Admin -> runCatching {
            context.getSystemService(DevicePolicyManager::class.java).isAdminActive(ComponentName(context, LockAdmin::class.java))
        }.getOrDefault(false)
    }
}
