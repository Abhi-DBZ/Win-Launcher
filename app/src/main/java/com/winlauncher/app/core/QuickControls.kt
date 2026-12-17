package com.winlauncher.app.core

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The action center's quick tiles. The flashlight is switched here directly (no permission needed), and rotation
 * and brightness once "modify system settings" is allowed; the rest can only be read, and open Android's panels.
 */
class QuickControls(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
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

    /** Goes up whenever a state the tiles show changes, so the open page reads them again. */
    var changes by mutableIntStateOf(0)
        private set

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) torchOn = enabled
        }
    }
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) { changes++ }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { changes++ }
    }
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { main.post { changes++ } }
        override fun onLost(n: Network) { main.post { changes++ } }
    }
    private var watching = false

    /**
     * Follows the flashlight and every switch the tiles show, only while the action center is open: settings
     * observers and system broadcasts, which cost nothing until something changes.
     */
    fun start() {
        runCatching { camera?.registerTorchCallback(torchCallback, main) }
        if (watching) return
        watching = true
        val cr = app.contentResolver
        listOf("bluetooth_on", "mobile_data", "wifi_on", "airplane_mode_on", "zen_mode", "low_power").forEach { key ->
            runCatching { cr.registerContentObserver(Settings.Global.getUriFor(key), false, observer) }
        }
        listOf(Settings.System.ACCELEROMETER_ROTATION, Settings.System.SCREEN_BRIGHTNESS, Settings.System.SCREEN_BRIGHTNESS_MODE).forEach { key ->
            runCatching { cr.registerContentObserver(Settings.System.getUriFor(key), false, observer) }
        }
        runCatching { cr.registerContentObserver(Settings.Secure.getUriFor("location_mode"), false, observer) }
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        runCatching { ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED) }
        runCatching { app.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(network) }
    }

    fun stop() {
        runCatching { camera?.unregisterTorchCallback(torchCallback) }
        if (!watching) return
        watching = false
        runCatching { app.contentResolver.unregisterContentObserver(observer) }
        runCatching { app.unregisterReceiver(receiver) }
        runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(network) }
    }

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

    /** "Modify system settings" is allowed: rotation and brightness can then be switched from here. */
    fun canWrite(): Boolean = runCatching { Settings.System.canWrite(app) }.getOrDefault(false)

    /** Android's page where the user allows "modify system settings" for Win Launcher. */
    fun writeAccessIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun setAutoRotate(on: Boolean): Boolean = canWrite() && runCatching {
        Settings.System.putInt(app.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
    }.getOrDefault(false)

    /**
     * Screen brightness as the slider's position, 0..1. The slider is curved (position squared) like Android's
     * own, so the dim end gets as much room as the bright end. Null when unknown.
     */
    fun brightness(): Float? = runCatching {
        sqrt((Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f).coerceIn(0f, 1f))
    }.getOrNull()

    fun autoBrightnessOn(): Boolean = runCatching {
        Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)

    /** Sets the brightness from a slider position (0..1); moving the slider turns automatic brightness off. */
    fun setBrightness(position: Float): Boolean = canWrite() && runCatching {
        val cr = app.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val p = position.coerceIn(0f, 1f)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (p * p * 255f).roundToInt().coerceIn(1, 255))
    }.getOrDefault(false)

    fun setAutoBrightness(on: Boolean): Boolean = canWrite() && runCatching {
        Settings.System.putInt(
            app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
    }.getOrDefault(false)

    companion object {
        /** Every quick tile, by id, in the default order: the first eight show, the rest are under expand. */
        val ALL = listOf("torch", "wifi", "bluetooth", "rotation", "data", "plane", "location", "settings", "dnd", "saver", "brightness", "volume", "statusbar")
        val NAMES = mapOf(
            "torch" to "flashlight", "wifi" to "wi-fi", "bluetooth" to "bluetooth", "rotation" to "rotation",
            "data" to "mobile data", "plane" to "flight mode", "location" to "location", "settings" to "all settings",
            "dnd" to "quiet hours", "saver" to "battery saver", "brightness" to "brightness", "volume" to "volume##sound",
            "statusbar" to "status bar"
        )
        const val SHOWN = 8

        /** The saved order with unknown ids dropped and any tile it lacks added at the end. */
        fun order(saved: List<String>): List<String> = saved.filter { it in ALL }.distinct().let { s -> s + ALL.filter { it !in s } }
    }
}
