package com.winlauncher.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Wallpaper: the phone's own wallpaper (live ones too) shows through the tiles. */
// System: black or white, following the phone's own dark theme setting
enum class Background { Dark, Light, Photo, Wallpaper, System }

/**
 * Screen refresh rate while Win Launcher is open. Dynamic: the fastest rate while a finger is on
 * the screen and for a moment after (scrolls, swipes, the turnstile), then the phone's own choice,
 * so an LTPO screen can drop low when Start is still. High: always the fastest (costs battery).
 * Auto: never asks, the phone decides.
 */
enum class RefreshMode { Dynamic, High, Auto }

/**
 * The user's own look for one app or built-in tile; null fields keep the default.
 * [icon] is "pack:<icon pack package>/<drawable name>", or "file:<name>" for a picture from the gallery.
 */
data class AppCustom(
    val label: String? = null,
    val icon: String? = null,
    val tileColor: Int? = null,
    val labelColor: Int? = null,
    /** Icon size on the tile, 1 = normal. */
    val iconScale: Float? = null,
    /** False: this tile never flips and shows no message preview. Null = live. */
    val live: Boolean? = null,
    /** False: no unread count on this tile. Null = shown. */
    val badge: Boolean? = null,
    /** How a live tile shows its other side: "flip", "slide" or "peek"; null = as Win Settings > gestures+animations says. */
    val anim: String? = null,
    /** Turns over to show notifications, events or info. Null = as Win Settings > gestures+animations says. */
    val news: Boolean? = null,
    /** Turns over to its name when there is nothing new. Null = as Win Settings > live tiles says. */
    val idle: Boolean? = null,
    /** A gallery picture: false shows it at icon size on the tile colour. Null = it fills the whole tile. */
    val pictureFill: Boolean? = null
) {
    /** The icon is a gallery picture that covers the whole tile. */
    val fillsTile: Boolean get() = icon?.startsWith("file:") == true && pictureFill != false

    val isEmpty: Boolean
        get() = label == null && icon == null && tileColor == null && labelColor == null && iconScale == null && live == null && badge == null && anim == null &&
            news == null && idle == null && pictureFill == null
}

/** A favourite contact on the people tile. [lookup] is the contact's lookup URI. */
data class Person(val lookup: String, val name: String)

/** One note of the notes tile. */
data class QuickNote(val id: Long, val text: String, val updated: Long)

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

    /** Refresh rate mode; v0.7.3's "highest refresh rate" switch carries over as High. */
    var refreshMode: RefreshMode
        get() = runCatching { RefreshMode.valueOf(sp.getString("refresh_mode", null) ?: "") }
            .getOrElse { if (sp.getBoolean("high_refresh", false)) RefreshMode.High else RefreshMode.Dynamic }
        set(v) = sp.edit().putString("refresh_mode", v.name).apply()

    /** How live tiles show their other side, for every tile without its own choice: "flip", "slide" or "peek". */
    var tileMotion: String
        get() = sp.getString("tile_motion", null) ?: "flip"
        set(v) = sp.edit().putString("tile_motion", v).apply()

    /** Tiles turn over to show notifications, events or info (each tile's menu can change it for that tile). */
    var newsTiles: Boolean
        get() = sp.getBoolean("news_tiles", true)
        set(v) = sp.edit().putBoolean("news_tiles", v).apply()

    /** Tiles with nothing new still animate: app and contact tiles turn to their name, the people tile swaps faces. */
    var idleTiles: Boolean
        get() = sp.getBoolean("idle_tiles", true)
        set(v) = sp.edit().putBoolean("idle_tiles", v).apply()

    /** The photos hub shows a photo dimmed behind its headers. */
    var photosBackdrop: Boolean
        get() = sp.getBoolean("photos_backdrop", true)
        set(v) = sp.edit().putBoolean("photos_backdrop", v).apply()

    /** A wide photos tile shows five pictures at once, one flipping to the next at a time. */
    /** Photo and Wallpaper looks: the picture moves slower than the tiles when Start scrolls. */
    var parallax: Boolean
        get() = sp.getBoolean("parallax", true)
        set(v) = sp.edit().putBoolean("parallax", v).apply()

    /** Win Launcher's own lock screen in front of the phone's (needs "display over other apps"). Off until turned on. */
    var lockScreen: Boolean
        get() = sp.getBoolean("lock_screen", false)
        set(v) = sp.edit().putBoolean("lock_screen", v).apply()

    /** The lock screen's picture: "start" (the Start photo), "own" (one picked for it) or "accent". */
    var lockPicture: String
        get() = sp.getString("lock_picture", null) ?: "start"
        set(v) = sp.edit().putString("lock_picture", v).apply()

    /** What the lock screen shows besides the time: the song playing, the next event, unread counts. */
    var lockMusic: Boolean
        get() = sp.getBoolean("lock_music", true)
        set(v) = sp.edit().putBoolean("lock_music", v).apply()
    var lockEvent: Boolean
        get() = sp.getBoolean("lock_event", true)
        set(v) = sp.edit().putBoolean("lock_event", v).apply()
    var lockCounts: Boolean
        get() = sp.getBoolean("lock_counts", true)
        set(v) = sp.edit().putBoolean("lock_counts", v).apply()

    /** The weather and today's steps, in one short row under the date (each only when its tile has data). */
    var lockWeather: Boolean
        get() = sp.getBoolean("lock_weather", true)
        set(v) = sp.edit().putBoolean("lock_weather", v).apply()
    var lockSteps: Boolean
        get() = sp.getBoolean("lock_steps", true)
        set(v) = sp.edit().putBoolean("lock_steps", v).apply()

    /** While plugged in: a charging line under the time and a thin bar along the bottom. */
    var lockCharging: Boolean
        get() = sp.getBoolean("lock_charging", true)
        set(v) = sp.edit().putBoolean("lock_charging", v).apply()

    /** The next alarm, when it rings within a day, in the row with the weather and steps. */
    var lockAlarm: Boolean
        get() = sp.getBoolean("lock_alarm", true)
        set(v) = sp.edit().putBoolean("lock_alarm", v).apply()

    /** The unread counts' icons: "white" (line icons, as on Windows Phone) or "apps" (the apps' own icons). */
    var lockIcons: String
        get() = sp.getString("lock_icons", null) ?: "white"
        set(v) = sp.edit().putString("lock_icons", v).apply()

    /** Data Sense: the monthly mobile data limit in MB, 0 for none. */
    var dataLimitMb: Int
        get() = sp.getInt("data_limit_mb", 0)
        set(v) = sp.edit().putInt("data_limit_mb", v).apply()

    /** Data Sense: the day of the month a new period starts, 1 to 28. */
    var dataCycleDay: Int
        get() = sp.getInt("data_cycle_day", 1)
        set(v) = sp.edit().putInt("data_cycle_day", v).apply()

    var photoMosaic: Boolean
        get() = sp.getBoolean("photo_mosaic", true)
        set(v) = sp.edit().putBoolean("photo_mosaic", v).apply()

    /** Slow zoom on the photos tile. Off by default: it redraws the tile on every frame. */
    var photoMotion: Boolean
        get() = sp.getBoolean("photo_motion", false)
        set(v) = sp.edit().putBoolean("photo_motion", v).apply()

    /** Space above the first row of tiles, dp. */
    var topSpace: Int
        get() = sp.getInt("top_space", 28)
        set(v) = sp.edit().putInt("top_space", v).apply()

    /** How much accent colour covers a tile in the Photo and Wallpaper looks, 0 (clear) to 100 (solid). */
    var tileTint: Int
        get() = sp.getInt("tile_tint", 0)
        set(v) = sp.edit().putInt("tile_tint", v).apply()

    /** Gap between tiles, dp. */
    var tileGap: Int
        get() = sp.getInt("tile_gap", 8)
        set(v) = sp.edit().putInt("tile_gap", v).apply()

    var stepGoal: Int
        get() = sp.getInt("step_goal", 8000)
        set(v) = sp.edit().putInt("step_goal", v).apply()

    /** The calendar app's tile opens the agenda page instead of the calendar app. */
    var calendarAgenda: Boolean
        get() = sp.getBoolean("calendar_agenda", true)
        set(v) = sp.edit().putBoolean("calendar_agenda", v).apply()

    /** Unread counts beside the icons on tiles. */
    var unreadCounts: Boolean
        get() = sp.getBoolean("unread_counts", true)
        set(v) = sp.edit().putBoolean("unread_counts", v).apply()

    /** The launcher's own small apps the user turned off (InnerApp names). */
    var offApps: Set<String>
        get() = sp.getStringSet("off_apps", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("off_apps", v.toSet()).apply()

    /** Time zones on the clock app's world page, in the user's order. */
    var worldClocks: List<String>
        get() = (sp.getString("world_clocks", "") ?: "").split(',').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("world_clocks", v.joinToString(",")).apply()

    var notes: List<QuickNote>
        get() = parseNotes(sp.getString("notes", null))
        set(v) = sp.edit().putString("notes", notesJson(v)).apply()

    /** Look for a new version once a day. */
    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    /** The action center's quick tiles in the user's order (ids); empty means the default order. */
    var quickOrder: List<String>
        get() = (sp.getString("quick_order", "") ?: "").split(',').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("quick_order", v.joinToString(",")).apply()

    /** The brightness bar under the quick tiles. */
    var letterSquare: Boolean
        get() = sp.getBoolean("letter_square", true)
        set(v) = sp.edit().putBoolean("letter_square", v).apply()
    var portraitOnly: Boolean
        get() = sp.getBoolean("portrait_only", true)
        set(v) = sp.edit().putBoolean("portrait_only", v).apply()
    /** The haptic areas switched off (HapticArea keys). */
    var hapticsOff: Set<String>
        get() = sp.getStringSet("haptics_off", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("haptics_off", v).apply()
    /** Haptics strength: 0 off, 1 light, 2 normal, 3 strong. */
    var haptics: Int
        get() = sp.getInt("haptics", 2)
        set(v) = sp.edit().putInt("haptics", v).apply()

    /** The launcher's messaging app opens from the messages app's tile (off until turned on: it needs SMS access). */
    var messagesOn: Boolean
        get() = sp.getBoolean("messages_on", false)
        set(v) = sp.edit().putBoolean("messages_on", v).apply()
    var mediaControls: Boolean
        get() = sp.getBoolean("media_controls", true)
        set(v) = sp.edit().putBoolean("media_controls", v).apply()
    var winStatusBar: Boolean
        get() = sp.getBoolean("win_status_bar", false)
        set(v) = sp.edit().putBoolean("win_status_bar", v).apply()
    var brightnessSlider: Boolean
        get() = sp.getBoolean("brightness_slider", true)
        set(v) = sp.edit().putBoolean("brightness_slider", v).apply()

    /** The update pop-up last put away ("<version>:new" or "<version>:install"), so it shows once each. */
    var updateSeen: String
        get() = sp.getString("update_seen", "") ?: ""
        set(v) = sp.edit().putString("update_seen", v).apply()

    /** The Win Settings tile was put on Start once (v0.4.0); after that it is the user's to keep. */
    var settingsTileAdded: Boolean
        get() = sp.getBoolean("settings_tile_added", false)
        set(v) = sp.edit().putBoolean("settings_tile_added", v).apply()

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

    /** Win Launcher's own apps (by tile key, e.g. "w:calc") listed in the app list too. */
    var listedBuiltIns: Set<String>
        get() = sp.getStringSet("listed_builtins", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("listed_builtins", v.toSet()).apply()

    /** Apps (by key) left out of the app list. */
    var hidden: Set<String>
        get() = sp.getStringSet("hidden", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("hidden", v.toSet()).apply()

    /** Recently installed packages already opened from the launcher, so they lose the "new" label. */
    var opened: Set<String>
        get() = sp.getStringSet("opened", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("opened", v.toSet()).apply()

    /** App keys opened lately, newest first (for the recent row in the app list). */
    var recents: List<String>
        get() = sp.getString("recents", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = sp.edit().putString("recents", v.joinToString("\n")).apply()

    /** Apps put in the games hub by hand (app keys). */
    var gamesAdded: Set<String>
        get() = sp.getStringSet("games_added", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("games_added", v.toSet()).apply()

    /** Games taken out of the games hub (app keys). */
    var gamesRemoved: Set<String>
        get() = sp.getStringSet("games_removed", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("games_removed", v.toSet()).apply()

    /** When each app was last opened from the launcher, for the games hub's played list. */
    var lastOpened: Map<String, Long>
        get() = sp.getString("last_opened", null)?.lineSequence()?.mapNotNull { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) null else line.substring(tab + 1).toLongOrNull()?.let { line.substring(0, tab) to it }
        }?.toMap() ?: emptyMap()
        set(v) = sp.edit().putString("last_opened", v.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()

    /** A "games" row at the top of the app list. */
    var gamesInList: Boolean
        get() = sp.getBoolean("games_in_list", true)
        set(v) = sp.edit().putBoolean("games_in_list", v).apply()

    /** The package the photos tile opens; empty = the phone's own gallery. */
    var photosApp: String
        get() = sp.getString("photos_app", null) ?: PHOTOS_BUILTIN
        set(v) = sp.edit().putString("photos_app", v).apply()

    /** Hidden apps need the phone's fingerprint, face or PIN before they show (search, hidden apps page). */
    var lockHidden: Boolean
        get() = sp.getBoolean("lock_hidden", false)
        set(v) = sp.edit().putBoolean("lock_hidden", v).apply()

    /** Album art on the music player page and on the music tile. */
    var musicLibrary: String
        get() = sp.getString("music_library", null) ?: ""
        set(v) = sp.edit().putString("music_library", v).apply()
    var playerArt: Boolean
        get() = sp.getBoolean("player_art", true)
        set(v) = sp.edit().putBoolean("player_art", v).apply()

    var tileArt: Boolean
        get() = sp.getBoolean("tile_art", false)
        set(v) = sp.edit().putBoolean("tile_art", v).apply()

    /** Photo and Wallpaper looks: tiles with their own colour show the picture too (tinted with it). */
    var seeThroughColours: Boolean
        get() = sp.getBoolean("see_through_colours", false)
        set(v) = sp.edit().putBoolean("see_through_colours", v).apply()

    var showRecents: Boolean
        get() = sp.getBoolean("show_recents", true)
        set(v) = sp.edit().putBoolean("show_recents", v).apply()

    /** Folder key -> app keys inside, in order. */
    var folders: Map<String, List<String>>
        get() = parseFolders(sp.getString("folders", null))
        set(v) = sp.edit().putString("folders", foldersJson(v)).apply()

    var people: List<Person>
        get() = parsePeople(sp.getString("people", null))
        set(v) = sp.edit().putString("people", peopleJson(v)).apply()

    /** How double-tap-to-lock locks: "screen" (default), "access" or "admin" (see LockMethod). */
    var lockMethod: String
        get() = sp.getString("lock_method", null) ?: if (sp.getBoolean("double_tap_lock", false)) "admin" else "screen"
        set(v) = sp.edit().putString("lock_method", v).apply()

    /** The phone's own screen timeout while the "screen off" lock has it at its shortest; -1 when nothing to put back. */
    var savedTimeout: Int
        get() = sp.getInt("lock_saved_timeout", -1)
        set(v) = sp.edit().putInt("lock_saved_timeout", v).commit().let { }

    /** Double-tap empty space on Start to lock the phone (needs the device admin switch). */
    var doubleTapLock: Boolean
        get() = sp.getBoolean("double_tap_lock", false)
        set(v) = sp.edit().putBoolean("double_tap_lock", v).apply()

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
                c.iconScale?.let { j.put("iconScale", it.toDouble()) }
                c.live?.let { j.put("live", it) }
                c.badge?.let { j.put("badge", it) }
                c.anim?.let { j.put("anim", it) }
                c.news?.let { j.put("news", it) }
                c.idle?.let { j.put("idle", it) }
                c.pictureFill?.let { j.put("pictureFill", it) }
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
                        labelColor = if (j.has("labelColor")) j.getInt("labelColor") else null,
                        iconScale = if (j.has("iconScale")) j.getDouble("iconScale").toFloat() else null,
                        live = if (j.has("live")) j.getBoolean("live") else null,
                        badge = if (j.has("badge")) j.getBoolean("badge") else null,
                        anim = if (j.has("anim")) j.getString("anim") else null,
                        news = if (j.has("news")) j.getBoolean("news") else null,
                        idle = if (j.has("idle")) j.getBoolean("idle") else null,
                        pictureFill = if (j.has("pictureFill")) j.getBoolean("pictureFill") else null
                    )
                }
            }.getOrDefault(emptyMap())
        }

        fun foldersJson(map: Map<String, List<String>>): String {
            val o = JSONObject()
            map.forEach { (key, keys) -> o.put(key, JSONArray(keys)) }
            return o.toString()
        }

        fun parseFolders(json: String?): Map<String, List<String>> {
            if (json.isNullOrBlank()) return emptyMap()
            return runCatching {
                val o = JSONObject(json)
                o.keys().asSequence().associateWith { key ->
                    val arr = o.getJSONArray(key)
                    (0 until arr.length()).map { arr.getString(it) }
                }
            }.getOrDefault(emptyMap())
        }

        fun peopleJson(list: List<Person>): String {
            val arr = JSONArray()
            list.forEach { arr.put(JSONObject().put("lookup", it.lookup).put("name", it.name)) }
            return arr.toString()
        }

        fun parsePeople(json: String?): List<Person> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val lookup = o.optString("lookup")
                    if (lookup.isBlank()) null else Person(lookup, o.optString("name"))
                }
            }.getOrDefault(emptyList())
        }

        fun notesJson(list: List<QuickNote>): String {
            val arr = JSONArray()
            list.forEach { arr.put(JSONObject().put("id", it.id).put("text", it.text).put("updated", it.updated)) }
            return arr.toString()
        }

        fun parseNotes(json: String?): List<QuickNote> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val text = o.optString("text")
                    if (text.isBlank()) null else QuickNote(o.optLong("id", i.toLong() + 1), text, o.optLong("updated"))
                }
            }.getOrDefault(emptyList())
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
