package com.winlauncher.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class Background { Dark, Light, Photo }

/** Saved settings and the Start layout. Written only when something changes. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("win_launcher", Context.MODE_PRIVATE)

    var accent: Int
        get() = sp.getInt("accent", DEFAULT_ACCENT)
        set(v) = sp.edit().putInt("accent", v).apply()

    var background: Background
        get() = runCatching { Background.valueOf(sp.getString("background", null) ?: "") }.getOrDefault(Background.Dark)
        set(v) = sp.edit().putString("background", v.name).apply()

    var columns: Int
        get() = sp.getInt("columns", 4)
        set(v) = sp.edit().putInt("columns", v).apply()

    var rounded: Boolean
        get() = sp.getBoolean("rounded", false)
        set(v) = sp.edit().putBoolean("rounded", v).apply()

    var liveTiles: Boolean
        get() = sp.getBoolean("live_tiles", true)
        set(v) = sp.edit().putBoolean("live_tiles", v).apply()

    var animations: Boolean
        get() = sp.getBoolean("animations", true)
        set(v) = sp.edit().putBoolean("animations", v).apply()

    var whiteIcons: Boolean
        get() = sp.getBoolean("white_icons", true)
        set(v) = sp.edit().putBoolean("white_icons", v).apply()

    val seeded: Boolean get() = sp.contains("tiles")

    var tiles: List<Tile>
        get() = parseTiles(sp.getString("tiles", null))
        set(v) = sp.edit().putString("tiles", tilesJson(v)).apply()

    companion object {
        const val DEFAULT_ACCENT = 0xFF0050EF.toInt()

        fun tilesJson(tiles: List<Tile>): String {
            val arr = JSONArray()
            tiles.forEach { t ->
                arr.put(JSONObject().put("id", t.id).put("key", t.key).put("size", t.size.name))
            }
            return arr.toString()
        }

        fun parseTiles(json: String?): List<Tile> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val size = runCatching { TileSize.valueOf(o.optString("size")) }.getOrDefault(TileSize.Medium)
                    val key = o.optString("key")
                    if (key.isBlank()) null else Tile(o.optLong("id", i.toLong() + 1), key, size)
                }
            }.getOrDefault(emptyList())
        }
    }
}
