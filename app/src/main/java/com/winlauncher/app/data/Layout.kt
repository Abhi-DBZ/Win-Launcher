package com.winlauncher.app.data

/** Tile sizes in grid blocks (columns x rows). */
enum class TileSize(val w: Int, val h: Int) {
    Small(1, 1), Medium(2, 2), Wide(4, 2), Large(4, 4),
    // More shapes. Saved by name, so the names above must never change.
    Bar(2, 1), Tall(1, 2), Wide3(3, 2), Big(3, 3), Wide43(4, 3),
    // Long bars, a tall 2x3, and the shapes only 5 or 6 tiles per row can hold (narrower grids clamp them)
    Bar3(3, 1), Bar4(4, 1), Tall23(2, 3),
    W5x2(5, 2), W5x3(5, 3), W5x4(5, 4), W5x5(5, 5),
    W6x2(6, 2), W6x3(6, 3), W6x4(6, 4), W6x6(6, 6);

    /** "2×1": columns by rows, as the size picker shows it. */
    val label: String get() = "$w\u00D7$h"

    /**
     * Which of the four classic layouts a tile face uses at this size: one block wide or high is
     * drawn like a small tile, three or more each way like a large one, the rest wide or medium.
     */
    val look: TileSize
        get() = when {
            w == 1 || h == 1 -> Small
            w >= 3 && h >= 3 -> Large
            w > h -> Wide
            else -> Medium
        }

    /** The next size in the picker's order (smallest to largest). */
    fun next(): TileSize = picker[(picker.indexOf(this) + 1) % picker.size]

    companion object {
        /** Every size, smallest first: the order of the size picker in edit mode. */
        val picker: List<TileSize> = listOf(
            Small, Tall, Bar, Bar3, Bar4, Medium, Wide3, Tall23, Wide, Big, Wide43, Large,
            W5x2, W5x3, W5x4, W5x5, W6x2, W6x3, W6x4, W6x6
        )
    }
}

/**
 * One tile on Start. [key] is an app key (see AppItem.key) or a built-in tile:
 * [CLOCK_TILE], [BATTERY_TILE], [WEATHER_TILE].
 */
data class Tile(val id: Long, val key: String, val size: TileSize)

const val CLOCK_TILE = "w:clock"
const val BATTERY_TILE = "w:battery"
const val WEATHER_TILE = "w:weather"
const val STEPS_TILE = "w:steps"
const val STORAGE_TILE = "w:storage"
/** Data Sense: mobile data used this month. */
const val DATA_TILE = "w:data"
const val PHOTOS_TILE = "w:photos"
/** Win Settings > photos: the photos tile opens the launcher's own photos hub. */
const val PHOTOS_BUILTIN = "@builtin"
const val PEOPLE_TILE = "w:people"
/** Opens Win Settings. */
const val SETTINGS_TILE = "w:settings"

/**
 * An app shortcut pinned as a tile (a chat, a new note, a route home...):
 * "s:" + the app's key + "|" + the shortcut id (URL-encoded, so it holds no "|") + "|" + its name.
 */
const val SHORTCUT_PREFIX = "s:"

/** An Android widget as a tile: "g:" + its widget id (from Win Launcher's widget host). */
const val WIDGET_PREFIX = "g:"

fun widgetKey(id: Int): String = WIDGET_PREFIX + id

fun parseWidget(key: String): Int? = if (key.startsWith(WIDGET_PREFIX)) key.substring(WIDGET_PREFIX.length).toIntOrNull() else null

/** One person as a tile: "c:" + their lookup URI (URL-encoded) + "|" + their name. */
const val CONTACT_PREFIX = "c:"

fun contactKey(lookup: String, name: String): String =
    CONTACT_PREFIX + java.net.URLEncoder.encode(lookup, "UTF-8") + "|" + name

/** The person on a contact tile, or null for any other key. */
fun parseContact(key: String): Person? {
    if (!key.startsWith(CONTACT_PREFIX)) return null
    val body = key.substring(CONTACT_PREFIX.length)
    val bar = body.indexOf('|')
    if (bar <= 0) return null
    val lookup = runCatching { java.net.URLDecoder.decode(body.substring(0, bar), "UTF-8") }.getOrNull() ?: return null
    return Person(lookup, body.substring(bar + 1).ifBlank { "Contact" })
}

data class ShortcutRef(val appKey: String, val id: String, val label: String)

fun shortcutKey(appKey: String, id: String, label: String): String =
    SHORTCUT_PREFIX + appKey + "|" + java.net.URLEncoder.encode(id, "UTF-8") + "|" + label

fun parseShortcut(key: String): ShortcutRef? {
    if (!key.startsWith(SHORTCUT_PREFIX)) return null
    val body = key.substring(SHORTCUT_PREFIX.length)
    val a = body.indexOf('|')
    if (a <= 0) return null
    val b = body.indexOf('|', a + 1)
    if (b < 0) return null
    val id = runCatching { java.net.URLDecoder.decode(body.substring(a + 1, b), "UTF-8") }.getOrNull() ?: return null
    if (id.isEmpty()) return null
    return ShortcutRef(body.substring(0, a), id, body.substring(b + 1))
}
/** The song playing, with controls; opens the music page. */
const val MUSIC_TILE = "w:music"
/** Notifications grouped by app (the "me" tile). */
const val ME_TILE = "w:me"
/** Flashlight, Wi-Fi, Bluetooth, do not disturb and more. */
const val QUICK_TILE = "w:quick"
/** Quick notes; the newest shows on the tile. */
const val NOTES_TILE = "w:notes"
/** The calculator: standard, scientific and converter. */
const val CALC_TILE = "w:calc"
/** Opens the games hub. */
const val GAMES_TILE = "w:games"

/** Folder tiles have keys "f:<number>"; what is inside is saved separately (Prefs.folders). */
const val FOLDER_PREFIX = "f:"
fun isFolderKey(key: String) = key.startsWith(FOLDER_PREFIX)

/** Where a tile landed on the grid, in blocks. */
data class Placed(val row: Int, val col: Int, val w: Int, val h: Int)

data class Packed(val placed: List<Placed>, val rows: Int)

object TileLayout {
    /**
     * Puts tiles on a grid of [cols] columns in list order. Each tile goes to the first free spot
     * (row by row, left to right), so small tiles fill the gaps that bigger ones leave.
     * A tile wider than the grid is narrowed to fit.
     */
    fun pack(sizes: List<TileSize>, cols: Int, blockedRow: Int = -1): Packed {
        require(cols > 0)
        val occ = ArrayList<BooleanArray>()
        // [blockedRow]: a whole row no tile may use (an open folder or reply box sits there)
        fun cell(r: Int, c: Int): Boolean = r == blockedRow || (r < occ.size && occ[r][c])
        fun fits(r: Int, c: Int, w: Int, h: Int): Boolean {
            if (c + w > cols) return false
            for (y in r until r + h) for (x in c until c + w) if (cell(y, x)) return false
            return true
        }

        val out = ArrayList<Placed>(sizes.size)
        var rows = 0
        for (size in sizes) {
            val w = size.w.coerceAtMost(cols)
            val h = if (size.w > cols) size.h.coerceAtMost(cols) else size.h
            var r = 0
            var c = -1
            while (c < 0) {
                for (x in 0..cols - w) if (fits(r, x, w, h)) { c = x; break }
                if (c < 0) r++
            }
            while (occ.size < r + h) occ.add(BooleanArray(cols))
            for (y in r until r + h) for (x in c until c + w) occ[y][x] = true
            rows = maxOf(rows, r + h)
            out.add(Placed(r, c, w, h))
        }
        return Packed(out, rows)
    }

    /** Index of the tile whose block area contains block point ([row], [col]), or -1. */
    fun indexAt(packed: Packed, row: Float, col: Float): Int =
        packed.placed.indexOfFirst { p ->
            row >= p.row && row < p.row + p.h && col >= p.col && col < p.col + p.w
        }
}
