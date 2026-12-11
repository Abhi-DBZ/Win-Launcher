package com.winlauncher.app.core

import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The quick settings page. The flashlight is switched here directly (no permission needed);
 * the rest can only be read, and their switches open Android's own panels.
 */
class QuickControls(context: Context) {
    private val app = context.applicationContext
    private val camera = app.getSystemService(CameraManager::class.java)
    private val torchId: String? = runCatching {
        val ids = camera?.cameraIdList.orEmpty()
        fun flash(id: String) = camera!!.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        ids.firstOrNull { flash(it) && camera!!.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
            ?: ids.firstOrNull { flash(it) }
    }.getOrNull()

    val hasTorch get() = torchId != null
    var torchOn by mutableStateOf(false)
        private set

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) torchOn = enabled
        }
    }

    /** Follows the flashlight while the page is open (it reports the current state at once). */
    fun start() { runCatching { camera?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper())) } }

    fun stop() { runCatching { camera?.unregisterTorchCallback(torchCallback) } }

    /** False when the flashlight could not be switched (no flash, or the camera is in use). */
    fun toggleTorch(): Boolean {
        val id = torchId ?: return false
        return runCatching { camera?.setTorchMode(id, !torchOn); true }.getOrDefault(false)
    }

    fun wifiOn(): Boolean? = runCatching { app.getSystemService(WifiManager::class.java)?.isWifiEnabled }.getOrNull()

    /** Read from the global setting, which needs no Bluetooth permission. */
    fun bluetoothOn(): Boolean? = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.BLUETOOTH_ON) != 0 }.getOrNull()

    /** On when the phone is using mobile data now, else from the data switch's setting (null when unknown). */
    fun mobileDataOn(): Boolean? {
        val cellular = runCatching {
            val cm = app.getSystemService(ConnectivityManager::class.java)
            cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        }.getOrDefault(false)
        if (cellular) return true
        return runCatching { Settings.Global.getInt(app.contentResolver, "mobile_data") == 1 }.getOrNull()
    }

    fun doNotDisturbOn(): Boolean = runCatching {
        (app.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) >
            NotificationManager.INTERRUPTION_FILTER_ALL
    }.getOrDefault(false)

    fun airplaneOn(): Boolean = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }.getOrDefault(false)

    fun locationOn(): Boolean? = if (Build.VERSION.SDK_INT >= 28) {
        runCatching { app.getSystemService(LocationManager::class.java)?.isLocationEnabled }.getOrNull()
    } else null

    fun batterySaverOn(): Boolean = runCatching { app.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true }.getOrDefault(false)

    fun autoRotateOn(): Boolean = runCatching { Settings.System.getInt(app.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1 }.getOrDefault(false)

    /** Screen brightness as a share of the maximum, or null when unknown. */
    fun brightness(): Float? = runCatching { Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrNull()
}
