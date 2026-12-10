package com.winlauncher.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class Background { Dark, Light, Photo }

/**
 * The user's own look for one app or built-in tile; null fields keep the default.
 * [icon] is "pack:<icon pack package>/<drawable name>".
 */
data class AppCustom(
    val label: String? = null,
    val icon: String? = null,
    val tileColor: Int? = null,
    val labelColor: Int? = null
) {
    val isEmpty: Boolean get() = label == null && icon == null && tileColor == null && labelColor == null
}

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

    /** Slow zoom on the photos tile. Off by default: it redraws the tile on every frame. */
    var photoMotion: Boolean
        get() = sp.getBoolean("photo_motion", false)
        set(v) = sp.edit().putBoolean("photo_motion", v).apply()

    /** Package of the chosen icon pack, "" for none. */
    var iconPack: String
        get() = sp.getString("icon_pack", "") ?: ""
        set(v) = sp.edit().putString("icon_pack", v).apply()

    var customs: Map<String, AppCustom>
        get() = parseCustoms(sp.getString("customs", null))
        set(v) = sp.edit().putString("customs", customsJson(v)).apply()

    val seeded: Boolean get() = sp.contains("tiles")

    /** False until the first-run guide is done. Installs from before the guide count as done. */
    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", seeded)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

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

        fun customsJson(map: Map<String, AppCustom>): String {
            val o = JSONObject()
            map.forEach { (key, c) ->
                if (c.isEmpty) return@forEach
                val j = JSONObject()
                c.label?.let { j.put("label", it) }
                c.icon?.let { j.put("icon", it) }
                c.tileColor?.let { j.put("tileColor", it) }
                c.labelColor?.let { j.put("labelColor", it) }
                o.put(key, j)
            }
            return o.toString()
        }

        fun parseCustoms(json: String?): Map<String, AppCustom> {
            if (json.isNullOrBlank()) return emptyMap()
            return runCatching {
                val o = JSONObject(json)
                o.keys().asSequence().associateWith { key ->
                    val j = o.getJSONObject(key)
                    AppCustom(
                        label = if (j.has("label")) j.getString("label") else null,
                        icon = if (j.has("icon")) j.getString("icon") else null,
                        tileColor = if (j.has("tileColor")) j.getInt("tileColor") else null,
                        labelColor = if (j.has("labelColor")) j.getInt("labelColor") else null
                    )
                }
            }.getOrDefault(emptyMap())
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
