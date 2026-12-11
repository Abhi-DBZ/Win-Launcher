package com.winlauncher.app.core

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap

data class IconPackInfo(val packageName: String, val label: String)

private class ParsedPack(
    val packageName: String,
    val resources: Resources,
    /** "package/activity" -> drawable name */
    val byComponent: Map<String, String>,
    /** package -> drawable name, for activities the pack does not list one by one */
    val byPackage: Map<String, String>,
    val allDrawables: List<String>
)

/**
 * Reads icon packs made for ADW, Nova, Lawnchair and similar launchers: their appfilter.xml says
 * which drawable belongs to which app, and drawable.xml lists every icon for the picker.
 */
class IconPacks(private val context: Context) {
    private val pm = context.packageManager
    private val parsed = ConcurrentHashMap<String, ParsedPack>()

    fun installed(): List<IconPackInfo> {
        val found = LinkedHashMap<String, IconPackInfo>()
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.anddoes.launcher.THEME",
            "ch.deletescape.lawnchair.ICONPACK",
            "com.gau.go.launcherex.theme",
            "com.fede.launcher.THEME_ICONPACK"
        )
        for (action in actions) {
            val list = runCatching { pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
            for (ri in list) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || pkg in found) continue
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                }.getOrDefault(pkg).ifBlank { pkg }
                found[pkg] = IconPackInfo(pkg, label)
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    /** The pack's icon for one app, or null when the pack does not cover it. */
    fun iconFor(packPackage: String, packageName: String, className: String): Drawable? {
        val pack = pack(packPackage) ?: return null
        val name = pack.byComponent["$packageName/$className"] ?: pack.byPackage[packageName] ?: return null
        return drawable(pack, name)
    }

    /** Name of the drawable the pack gives this app, to put first in the picker. */
    fun mappedName(packPackage: String, packageName: String, className: String): String? {
        val pack = pack(packPackage) ?: return null
        return pack.byComponent["$packageName/$className"] ?: pack.byPackage[packageName]
    }

    fun drawable(packPackage: String, name: String): Drawable? = pack(packPackage)?.let { drawable(it, name) }

    /** Every icon in the pack, for picking one by hand. */
    fun allIcons(packPackage: String): List<String> = pack(packPackage)?.allDrawables.orEmpty()

    fun clear() = parsed.clear()

    /** Drops one pack's parsed list (it was updated or removed). */
    fun forget(pkg: String) { parsed.remove(pkg) }

    private fun pack(pkg: String): ParsedPack? {
        if (pkg.isBlank()) return null
        parsed[pkg]?.let { return it }
        return parse(pkg)?.also { parsed[pkg] = it }
    }

    @SuppressLint("DiscouragedApi")
    private fun drawable(pack: ParsedPack, name: String): Drawable? {
        val res = pack.resources
        val id = res.getIdentifier(name, "drawable", pack.packageName).takeIf { it != 0 }
            ?: res.getIdentifier(name, "mipmap", pack.packageName)
        if (id == 0) return null
        return runCatching { res.getDrawable(id, null) }.getOrNull()
    }

    @SuppressLint("DiscouragedApi")
    private fun parse(pkg: String): ParsedPack? {
        val res = runCatching { pm.getResourcesForApplication(pkg) }.getOrNull() ?: return null
        val byComp = HashMap<String, String>()
        val byPkg = HashMap<String, String>()
        val all = LinkedHashSet<String>()

        fun read(name: String, handle: (XmlPullParser) -> Unit) {
            val id = res.getIdentifier(name, "xml", pkg)
            runCatching {
                if (id != 0) handle(res.getXml(id))
                else res.assets.open("$name.xml").use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    handle(parser)
                }
            }
        }

        read("drawable") { parser ->
            eachItem(parser) { p -> p.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let { all.add(it) } }
        }
        read("appfilter") { parser ->
            eachItem(parser) { p ->
                val drawable = p.getAttributeValue(null, "drawable").orEmpty()
                val comp = p.getAttributeValue(null, "component").orEmpty()
                if (drawable.isBlank()) return@eachItem
                all.add(drawable)
                if (comp.startsWith("ComponentInfo{") && comp.endsWith("}")) {
                    val inner = comp.removePrefix("ComponentInfo{").removeSuffix("}")
                    // Some packs write ".Activity" relative to the package
                    val pkgName = inner.substringBefore('/')
                    val cls = inner.substringAfter('/', "").let { if (it.startsWith(".")) pkgName + it else it }
                    byComp["$pkgName/$cls"] = drawable
                    if (pkgName.isNotBlank()) byPkg.putIfAbsent(pkgName, drawable)
                }
            }
        }
        return ParsedPack(pkg, res, byComp, byPkg, all.filter { it.isNotBlank() }.sortedBy { it.lowercase() })
    }

    private fun eachItem(parser: XmlPullParser, onItem: (XmlPullParser) -> Unit) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") onItem(parser)
            event = parser.next()
        }
    }
}
