package com.winlauncher.app.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * The launcher's language, the same as the phone's. The English text in the code is the key: assets/lang/<code>.json holds
 * {English: translation} for each language, and anything it lacks stays in English. App names, contacts,
 * messages, notes and song titles belong to the user and are never looked up.
 */
object Lang {
    /** The languages there are words for, besides English. */
    private val HAVE = setOf("es", "pt", "fr", "de", "hi", "ru")

    /** The words of the language in use; empty for English. Compose state, so every screen redraws on a change. */
    internal var words: Map<String, String> by mutableStateOf(emptyMap())
        private set

    /** The language whose words are loaded. */
    private var loaded = "en"

    /**
     * Follows the phone: the first of its languages the launcher knows (English included), or English when there is
     * none. Called at start and whenever the phone's settings change. Dates and numbers follow the phone by themselves.
     */
    fun apply(context: Context) {
        val phone = context.resources.configuration.locales
        val code = (0 until phone.size()).map { phone[it].language }.firstOrNull { it == "en" || it in HAVE } ?: "en"
        if (code == loaded) return
        loaded = code
        words = if (code == "en") emptyMap() else read(context, code)
    }

    private fun read(context: Context, code: String): Map<String, String> = runCatching {
        val o = JSONObject(context.assets.open("lang/$code.json").bufferedReader().use { it.readText() })
        HashMap<String, String>(o.length() * 2).apply { o.keys().forEach { k -> put(k, o.getString(k)) } }
    }.getOrDefault(emptyMap())
}

/**
 * [text] in the launcher's language, with {0}, {1}... replaced by [args]. Spaces around the text are kept.
 * A word with two meanings gets a note after "##", which is never shown: "volume##sound".
 */
fun tr(text: String, vararg args: Any?): String {
    var out = text.substringBefore("##")
    val words = Lang.words
    if (words.isNotEmpty()) {
        val core = text.trim()
        words[core]?.let { w ->
            out = if (core.length == text.length) w else text.substringBefore(core) + w + text.substringAfterLast(core)
        }
    }
    if (args.isEmpty() || '{' !in out) return out
    return buildString(out.length + 16) {
        var i = 0
        while (i < out.length) {
            val c = out[i]
            if (c == '{' && i + 2 < out.length && out[i + 2] == '}' && out[i + 1].isDigit()) {
                val n = out[i + 1] - '0'
                if (n < args.size) { append(args[n]); i += 3; continue }
            }
            append(c)
            i++
        }
    }
}
