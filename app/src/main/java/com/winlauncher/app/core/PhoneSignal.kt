package com.winlauncher.app.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/**
 * What Win Launcher's own status bar shows: mobile signal, the network type (4G, 5G...), wi-fi and flight mode.
 * Read only while Win Launcher is on screen: [start] on resume, [stop] on pause. Signal and wi-fi need no
 * permission; the network type needs "Phone state", and is left out without it.
 */
class PhoneSignal(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val tm = app.getSystemService(TelephonyManager::class.java)
    private val cm = app.getSystemService(ConnectivityManager::class.java)
    private val wm = app.getSystemService(WifiManager::class.java)

    /** 0..4, or -1 with no SIM or no service. */
    var bars by mutableIntStateOf(-1)
        private set
    /** "5G", "4G", "3G", "H", "E"... or "" when unknown. */
    var type by mutableStateOf("")
        private set
    /** 0..4 while on wi-fi, else -1. */
    var wifi by mutableIntStateOf(-1)
        private set
    var plane by mutableStateOf(false)
        private set

    private var started = false
    private var signalCallback: Any? = null
    private var displayCallback: Any? = null
    private var listener: PhoneStateListener? = null
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var override = 0

    private val planeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { readPlane(); readType() }
    }

    fun start() {
        if (started) return
        started = true
        readPlane()
        readBars(if (Build.VERSION.SDK_INT >= 28) runCatching { tm?.signalStrength }.getOrNull() else null)
        readType()
        watchSignal()
        watchWifi()
        runCatching {
            ContextCompat.registerReceiver(app, planeReceiver, IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    @Suppress("DEPRECATION")
    fun stop() {
        if (!started) return
        started = false
        if (Build.VERSION.SDK_INT >= 31) {
            (signalCallback as? TelephonyCallback)?.let { runCatching { tm?.unregisterTelephonyCallback(it) } }
            (displayCallback as? TelephonyCallback)?.let { runCatching { tm?.unregisterTelephonyCallback(it) } }
        }
        signalCallback = null
        displayCallback = null
        listener?.let { runCatching { tm?.listen(it, PhoneStateListener.LISTEN_NONE) } }
        listener = null
        netCallback?.let { runCatching { cm?.unregisterNetworkCallback(it) } }
        netCallback = null
        runCatching { app.unregisterReceiver(planeReceiver) }
    }

    private fun hasPhoneState() =
        ContextCompat.checkSelfPermission(app, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun readPlane() {
        plane = Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    }

    private fun readBars(s: SignalStrength?) {
        val ready = runCatching { tm?.simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
        bars = if (!ready || plane) -1 else if (Build.VERSION.SDK_INT >= 23 && s != null) s.level.coerceIn(0, 4) else bars.coerceAtLeast(0)
    }

    @SuppressLint("MissingPermission")
    private fun readType() {
        if (plane || !hasPhoneState()) { type = ""; return }
        val net = runCatching { tm?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
        val fiveG = Build.VERSION.SDK_INT >= 30 && (override == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA ||
            override == 5 /* NR_ADVANCED */ || override == 4 /* NR_NSA_MMWAVE */)
        type = when {
            fiveG || net == TelephonyManager.NETWORK_TYPE_NR -> "5G"
            net == TelephonyManager.NETWORK_TYPE_LTE || net == TelephonyManager.NETWORK_TYPE_IWLAN -> "4G"
            net == TelephonyManager.NETWORK_TYPE_HSPAP -> "H+"
            net == TelephonyManager.NETWORK_TYPE_HSPA || net == TelephonyManager.NETWORK_TYPE_HSDPA ||
                net == TelephonyManager.NETWORK_TYPE_HSUPA -> "H"
            net == TelephonyManager.NETWORK_TYPE_UMTS || net == TelephonyManager.NETWORK_TYPE_TD_SCDMA ||
                net == TelephonyManager.NETWORK_TYPE_EVDO_0 || net == TelephonyManager.NETWORK_TYPE_EVDO_A ||
                net == TelephonyManager.NETWORK_TYPE_EVDO_B || net == TelephonyManager.NETWORK_TYPE_EHRPD -> "3G"
            net == TelephonyManager.NETWORK_TYPE_EDGE -> "E"
            net == TelephonyManager.NETWORK_TYPE_GPRS -> "G"
            else -> ""
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun watchSignal() {
        val t = tm ?: return
        if (Build.VERSION.SDK_INT >= 31) {
            val s = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
                override fun onSignalStrengthsChanged(strength: SignalStrength) { readBars(strength); readType() }
            }
            if (runCatching { t.registerTelephonyCallback(app.mainExecutor, s) }.isSuccess) signalCallback = s
            if (hasPhoneState()) {
                val d = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
                    override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) { override = info.overrideNetworkType; readType() }
                }
                if (runCatching { t.registerTelephonyCallback(app.mainExecutor, d) }.isSuccess) displayCallback = d
            }
        } else {
            val l = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onSignalStrengthsChanged(strength: SignalStrength?) { readBars(strength); readType() }
            }
            if (runCatching { t.listen(l, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS) }.isSuccess) listener = l
        }
    }

    private fun watchWifi() {
        val c = cm ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                wifi = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifiLevel(caps) else -1
                readType()
            }
            override fun onLost(network: Network) { wifi = -1; readType() }
        }
        if (runCatching { c.registerDefaultNetworkCallback(cb, main) }.isSuccess) netCallback = cb
    }

    @Suppress("DEPRECATION")
    private fun wifiLevel(caps: NetworkCapabilities): Int {
        val rssi = if (Build.VERSION.SDK_INT >= 29) caps.signalStrength else runCatching { wm?.connectionInfo?.rssi }.getOrNull() ?: Int.MIN_VALUE
        if (rssi == Int.MIN_VALUE || rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) return 3
        return if (Build.VERSION.SDK_INT >= 30 && wm != null) {
            val max = wm.maxSignalLevel.coerceAtLeast(1)
            (wm.calculateSignalLevel(rssi) * 4 / max).coerceIn(0, 4)
        } else WifiManager.calculateSignalLevel(rssi, 5)
    }
}
