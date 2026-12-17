package com.winlauncher.app.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The few feels the launcher uses, all short. */
enum class Feel {
    /** A tiny tap: a step, passing something (a tile settling into a new place). */
    Tick,
    /** A firm tap: a button, picking something, dropping a tile. */
    Click,
    /** A heavy tap: a long press (edit mode), lifting a tile. */
    Thud,
    /** A rising tap: something good happened. */
    Pop,
    /** Two quick taps: not allowed. */
    Double
}

/** Where a haptic tap comes from; each can be switched off on its own (Win Settings > haptics). */
enum class HapticArea(val key: String, val title: String, val sub: String) {
    Start("start", "Start", "Tapping a tile, holding it to edit, moving, dropping, resizing and unpinning, pulling down for the action center, double-tap to lock."),
    Apps("apps", "App list and letters", "Holding an app for its menu, opening the letter grid and picking a letter (also in People)."),
    Pages("pages", "Swiping between sections", "A click as a page turns to its next section."),
    Settings("settings", "Win Settings and buttons", "Switches, choices, drop-down lists, the colour picker and buttons on the launcher's pages."),
    Keys("keys", "Phone and calculator keys", "A tick on each key of the dialer and the calculator."),
    Messaging("messaging", "Messaging", "A rising tap when a message is sent, two quick taps if it fails."),
    Clock("clock", "Clock", "Timer steps, start, pause and stop, stopwatch laps."),
    Music("music", "Music", "Play, pause, next and previous, in the music app and on the music tile."),
    Photos("photos", "Photos and video", "Holding a photo to select, favourites, zoom limits, dragging the video bar, the photo editor."),
    Warnings("warnings", "Warnings", "Two quick taps when something can't be done.")
}

/**
 * Haptics for the whole launcher. On phones with a good motor (OnePlus 12 and similar) it plays Android's
 * fine vibration primitives, scaled to the strength chosen in Win Settings; elsewhere it falls back to
 * short one-shot pulses. Off = nothing at all. Each feel lasts 10-40 ms, so it costs no battery to speak of.
 */
object Haptics {
    /** 0 off, 1 light, 2 normal, 3 strong (Win Settings > gestures+animations > haptics). */
    @Volatile var level: Int = 2

    /** The areas switched off ([HapticArea.key]). */
    @Volatile var off: Set<String> = emptySet()

    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        }.getOrNull()
    }

    /** Plays [feel] for [area] (null: always, as long as haptics are on, e.g. a sample in the settings), [scale] times as strong. */
    fun play(feel: Feel, area: HapticArea?, scale: Float = 1f) {
        if (level <= 0) return
        if (area != null && area.key in off) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val strength = when (level) { 1 -> 0.45f; 2 -> 0.75f; else -> 1f } * scale
        runCatching { v.vibrate(effect(v, feel, strength)) }
    }

    private fun effect(v: Vibrator, feel: Feel, s: Float): VibrationEffect {
        if (Build.VERSION.SDK_INT >= 30) primitives(v, feel, s)?.let { return it }
        // Older phones or no primitives: short pulses, stronger for the heavier feels
        fun pulse(ms: Long, amp: Float) = VibrationEffect.createOneShot(ms, (255 * amp * s).toInt().coerceIn(1, 255))
        return when (feel) {
            Feel.Tick -> pulse(10, 0.5f)
            Feel.Click -> pulse(18, 0.8f)
            Feel.Thud -> pulse(30, 1f)
            Feel.Pop -> VibrationEffect.createWaveform(longArrayOf(0, 12, 30, 18), intArrayOf(0, (120 * s).toInt().coerceIn(1, 255), 0, (230 * s).toInt().coerceIn(1, 255)), -1)
            Feel.Double -> VibrationEffect.createWaveform(longArrayOf(0, 16, 70, 16), intArrayOf(0, (200 * s).toInt().coerceIn(1, 255), 0, (200 * s).toInt().coerceIn(1, 255)), -1)
        }
    }

    @androidx.annotation.RequiresApi(30)
    private fun primitives(v: Vibrator, feel: Feel, s: Float): VibrationEffect? {
        val c = VibrationEffect.startComposition()
        val used = ArrayList<Int>()
        fun add(id: Int, scale: Float, delayMs: Int = 0) {
            c.addPrimitive(id, (scale * s).coerceIn(0f, 1f), delayMs)
            used += id
        }
        val thud = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else VibrationEffect.Composition.PRIMITIVE_CLICK
        when (feel) {
            Feel.Tick -> add(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f)
            Feel.Click -> add(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f)
            Feel.Thud -> add(thud, 1f)
            Feel.Pop -> {
                add(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.5f)
                add(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 10)
            }
            Feel.Double -> {
                add(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f)
                add(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f, 70)
            }
        }
        if (!v.areAllPrimitivesSupported(*used.toIntArray())) {
            // A phone without THUD still gets a full-strength click for it
            if (feel == Feel.Thud && thud != VibrationEffect.Composition.PRIMITIVE_CLICK &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) return VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, s).compose()
            return null
        }
        return c.compose()
    }
}
