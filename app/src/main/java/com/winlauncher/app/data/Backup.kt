package com.winlauncher.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup and restore of everything the launcher saves: layout, folders, names, colours, icons,
 * hidden apps, people, settings and the weather place. Pictures (Start photo, photos tile) are not
 * included; they stay in the app's own storage.
 *
 * The file holds every saved value with its type, so settings added in later versions are covered
 * without changes here.
 */
object Backup {
    private const val FORMAT = "win-launcher-backup"
    private val FILES = listOf("win_launcher", "win_weather")
    /** Values not worth carrying to another phone. */
    private val SKIP = setOf("cache_json", "cache_place", "fetched_at")

    fun export(context: Context, appVersion: String): String {
        val root = JSONObject().put("format", FORMAT).put("version", 1).put("app", appVersion)
        val files = JSONObject()
        FILES.forEach { name -> files.put(name, dump(context.getSharedPreferences(name, Context.MODE_PRIVATE))) }
        return root.put("files", files).toString(2)
    }

    /** Replaces the saved values with the backup's. False if the text is not a Win Launcher backup. */
    fun restore(context: Context, json: String): Boolean {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (root.optString("format") != FORMAT) return false
        val files = root.optJSONObject("files") ?: return false
        FILES.forEach { name ->
            val values = files.optJSONObject(name) ?: return@forEach
            val ed = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            values.keys().forEach { key ->
                val v = values.optJSONObject(key) ?: return@forEach
                when (v.optString("t")) {
                    "b" -> ed.putBoolean(key, v.optBoolean("v"))
                    "i" -> ed.putInt(key, v.optInt("v"))
                    "l" -> ed.putLong(key, v.optLong("v"))
                    "f" -> ed.putFloat(key, v.optDouble("v").toFloat())
                    "s" -> ed.putString(key, v.optString("v"))
                    "set" -> {
                        val arr = v.optJSONArray("v") ?: JSONArray()
                        ed.putStringSet(key, (0 until arr.length()).map { arr.optString(it) }.toSet())
                    }
                }
            }
            // commit, not apply: the activity restarts right after and must read the new values
            ed.commit()
        }
        return true
    }

    private fun dump(sp: SharedPreferences): JSONObject {
        val o = JSONObject()
        sp.all.forEach { (key, value) ->
            if (key in SKIP) return@forEach
            val entry = when (value) {
                is Boolean -> JSONObject().put("t", "b").put("v", value)
                is Int -> JSONObject().put("t", "i").put("v", value)
                is Long -> JSONObject().put("t", "l").put("v", value)
                is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
                is String -> JSONObject().put("t", "s").put("v", value)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(value.map { it.toString() }))
                else -> null
            }
            if (entry != null) o.put(key, entry)
        }
        return o
    }
}
