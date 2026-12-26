package com.winlauncher.app.core

import android.app.ActivityOptions
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import com.winlauncher.app.R
import com.winlauncher.app.data.BATTERY_TILE
import com.winlauncher.app.data.CLOCK_TILE
import com.winlauncher.app.data.Tile
import com.winlauncher.app.data.TileSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

/** One of an app's shortcuts (long-press actions), from the phone. */
data class AppShortcut(val id: String, val label: String, val app: AppItem)

/** One launchable app. [key] is unique across work profiles. */
data class AppItem(
    val key: String,
    val packageName: String,
    val className: String,
    val label: String,
    val user: UserHandle,
    val isMainUser: Boolean,
    /** When the app was first installed, for the "new" label in the app list. */
    val installedAt: Long = 0L,
    /** The app says it is a game (its category, or the old "is game" flag). */
    val isGame: Boolean = false
)

@Suppress("DEPRECATION")
private fun looksLikeGame(ai: android.content.pm.ApplicationInfo?): Boolean =
    ai != null && (ai.category == android.content.pm.ApplicationInfo.CATEGORY_GAME ||
        (ai.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0)

class AppRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val infos = ConcurrentHashMap<String, LauncherActivityInfo>()
    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps

    /** The camera and files apps ("camera" / "files" by app key) that have no one-colour icon: white tiles draw the launcher's own. */
    @Volatile var plainIcons: Map<String, String> = emptyMap()
        private set

    /** Packages of the phone's clock and calendar apps, for their live tiles. */
    var clockPackage: String? = null
        private set
    var calendarPackage: String? = null
        private set
    /** The phone's default dialer, whose tile opens the launcher's own phone app. */
    var dialerPackage: String? = null
        private set

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = packagesChanged(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = packagesChanged(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = packagesChanged(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = packagesChanged(*packageNames)
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = packagesChanged(*packageNames)
    }

    // Apps installed, updated or removed. The Play Store can update dozens in a row, often while another
    // app is in front: then they are only noted, and read once when Start comes back. On screen, a burst
    // is read once, shortly after its last change.
    private val changed = java.util.Collections.synchronizedSet(HashSet<String>())
    @Volatile private var onScreen = true
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val flushChanges = Runnable {
        val pkgs = synchronized(changed) { changed.toSet().also { changed.clear() } }
        if (pkgs.isNotEmpty()) refresh(pkgs)
    }

    private fun packagesChanged(vararg pkgs: String) {
        changed.addAll(pkgs)
        if (onScreen) {
            mainHandler.removeCallbacks(flushChanges)
            mainHandler.postDelayed(flushChanges, 800L)
        }
    }

    /** Called from the activity's onStart/onStop; coming back catches up on app changes at once. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        if (visible && changed.isNotEmpty()) {
            mainHandler.removeCallbacks(flushChanges)
            mainHandler.post(flushChanges)
        }
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
    }

    /** Reads the app list again. [only]: the packages that changed, whose icons alone are read again. */
    fun refresh(only: Set<String>? = null) {
        scope.launch {
            val myUser = Process.myUserHandle()
            val profiles = runCatching { userManager.userProfiles }.getOrNull().orEmpty().ifEmpty { listOf(myUser) }
            val list = ArrayList<AppItem>(150)
            val seen = HashSet<String>()
            for (profile in profiles) {
                val serial = userManager.getSerialNumberForUser(profile)
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val cn = info.componentName
                    if (cn.packageName == context.packageName) continue
                    val key = "${cn.packageName}/${cn.className}#$serial"
                    if (!seen.add(key)) continue
                    infos[key] = info
                    list.add(
                        AppItem(
                            key = key,
                            packageName = cn.packageName,
                            className = cn.className,
                            label = info.label?.toString()?.trim().orEmpty().ifEmpty { cn.packageName },
                            user = profile,
                            isMainUser = profile == myUser,
                            installedAt = runCatching { info.firstInstallTime }.getOrDefault(0L),
                            isGame = runCatching { looksLikeGame(info.applicationInfo) }.getOrDefault(false)
                        )
                    )
                }
            }
            val collator = Collator.getInstance()
            list.sortWith { a, b -> collator.compare(a.label, b.label) }
            if (only == null) {
                iconCache.clear()
                packs.clear()
            } else {
                // Only icons of the changed apps (or drawn from a changed icon pack) are thrown away
                iconCache.keys.removeAll { k -> only.any { p -> k.contains(p) } }
                only.forEach { packs.forget(it) }
            }
            clockPackage = defaultPackage(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            calendarPackage = defaultPackage(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
            dialerPackage = defaultPackage(Intent(Intent.ACTION_DIAL))
            plainIcons = if (Build.VERSION.SDK_INT < 33) emptyMap() else buildMap {
                val camera = defaultPackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                val filesApp = defaultPackage(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES))
                for (app in list) {
                    val kind = when (app.packageName) { camera -> "camera"; filesApp -> "files"; else -> null } ?: continue
                    val own = runCatching { (infos[app.key]?.getIcon(0) as? AdaptiveIconDrawable)?.monochrome }.getOrNull()
                    if (own == null) put(app.key, kind)
                }
            }
            _apps.value = list
        }
    }

    fun find(key: String): AppItem? = _apps.value.firstOrNull { it.key == key }

    val packs = IconPacks(context)
    // Icons shown in the icon picker: many, small, kept only while recently used
    private val pickerCache = object : LruCache<String, ImageBitmap>(400) {}

    /**
     * The icon to show for [item]. Order: the icon picked for this app ([spec]), then the chosen
     * icon pack ([pack]), then the app's own icon. With [white] the app's Android 13+ monochrome
     * layer is drawn in white, like Windows Phone's tile glyphs; apps without one keep their colours.
     * Icon pack icons are drawn as they are.
     */
    suspend fun icon(item: AppItem, white: Boolean, sizePx: Int = 160, pack: String = "", spec: String? = null): ImageBitmap? {
        val cacheKey = "${item.key}|$white|$sizePx|$pack|$spec"
        iconCache[cacheKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            val packDrawable = spec?.let { specDrawable(it, sizePx) }
                ?: if (pack.isNotBlank()) packs.iconFor(pack, item.packageName, item.className) else null
            val bmp = if (packDrawable != null) {
                runCatching { render(packDrawable, false, sizePx) }.getOrNull()
            } else {
                val info = infos[item.key] ?: return@withContext null
                val drawable = runCatching { info.getIcon(0) }.getOrNull() ?: return@withContext null
                runCatching { render(drawable, white, sizePx) }.getOrNull()
            } ?: return@withContext null
            bmp.asImageBitmap().also { iconCache[cacheKey] = it }
        }
    }

    /** A picked icon on its own, for built-in tiles. */
    suspend fun specIcon(spec: String, sizePx: Int = 160): ImageBitmap? {
        val cacheKey = "spec|$spec|$sizePx"
        iconCache[cacheKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            val d = specDrawable(spec, sizePx) ?: return@withContext null
            runCatching { render(d, false, sizePx) }.getOrNull()?.asImageBitmap()?.also { iconCache[cacheKey] = it }
        }
    }

    /** One icon of a pack, for the picker grid. */
    suspend fun packIcon(pack: String, name: String, sizePx: Int = 112): ImageBitmap? {
        val cacheKey = "$pack/$name|$sizePx"
        pickerCache.get(cacheKey)?.let { return it }
        return withContext(Dispatchers.IO) {
            val d = packs.drawable(pack, name) ?: return@withContext null
            runCatching { render(d, false, sizePx) }.getOrNull()?.asImageBitmap()?.also { pickerCache.put(cacheKey, it) }
        }
    }

    suspend fun installedPacks(): List<IconPackInfo> = withContext(Dispatchers.IO) { packs.installed() }

    /** Every icon name in [pack], with the one the pack gives [item] first. */
    suspend fun packIconNames(pack: String, item: AppItem?): List<String> = withContext(Dispatchers.IO) {
        val all = packs.allIcons(pack)
        val mapped = item?.let { packs.mappedName(pack, it.packageName, it.className) }
        if (mapped != null) listOf(mapped) + all.filter { it != mapped } else all
    }

    private fun specDrawable(spec: String, sizePx: Int): Drawable? {
        // A picture from the gallery, already cut to a square
        if (IconPictures.isPicture(spec)) return IconPictures.bitmap(context, spec, sizePx)?.let { android.graphics.drawable.BitmapDrawable(context.resources, it) }
        val body = spec.removePrefix("pack:").takeIf { spec.startsWith("pack:") } ?: return null
        val pkg = body.substringBefore('/')
        val name = body.substringAfter('/', "")
        if (pkg.isBlank() || name.isBlank()) return null
        return packs.drawable(pkg, name)
    }

    private fun render(drawable: Drawable, white: Boolean, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val mono = if (white && Build.VERSION.SDK_INT >= 33 && drawable is AdaptiveIconDrawable) drawable.monochrome else null
        if (mono != null) {
            // The glyph sits in the middle two thirds of the 108dp layer: draw the layer 1.5x so it fills the bitmap
            val d = mono.mutate()
            d.setTint(Color.WHITE)
            val pad = size / 4
            d.bounds = Rect(-pad, -pad, size + pad, size + pad)
            d.draw(canvas)
        } else {
            drawable.bounds = Rect(0, 0, size, size)
            drawable.draw(canvas)
        }
        return bmp
    }

    /** Only the phone's home app may read and start other apps' shortcuts. */
    fun canUseShortcuts(): Boolean = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)

    /** [app]'s shortcuts, the ones from its manifest first, as its long-press menu would list them. */
    suspend fun shortcuts(app: AppItem): List<AppShortcut> = withContext(Dispatchers.IO) {
        if (!canUseShortcuts()) return@withContext emptyList()
        runCatching {
            val q = LauncherApps.ShortcutQuery()
                .setPackage(app.packageName)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
            launcherApps.getShortcuts(q, app.user).orEmpty()
                .filter { it.isEnabled && (it.activity == null || it.activity?.className == app.className) }
                .sortedWith(compareBy<android.content.pm.ShortcutInfo>({ if (it.isDeclaredInManifest) 0 else 1 }, { it.rank }))
                .map { AppShortcut(it.id, (it.shortLabel ?: it.longLabel ?: it.id).toString(), app) }
        }.getOrDefault(emptyList())
    }

    private fun shortcutInfo(app: AppItem, id: String): android.content.pm.ShortcutInfo? = runCatching {
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setShortcutIds(listOf(id))
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        launcherApps.getShortcuts(q, app.user)?.firstOrNull()
    }.getOrNull()

    /** A shortcut's own icon, or null (not the home app, or the shortcut is gone). */
    suspend fun shortcutIcon(app: AppItem, id: String, sizePx: Int = 160): ImageBitmap? {
        val cacheKey = "sc|${app.key}|$id|$sizePx"
        iconCache[cacheKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            if (!canUseShortcuts()) return@withContext null
            val info = shortcutInfo(app, id) ?: return@withContext null
            val d = runCatching { launcherApps.getShortcutIconDrawable(info, context.resources.displayMetrics.densityDpi) }.getOrNull()
                ?: return@withContext null
            runCatching { render(d, false, sizePx) }.getOrNull()?.asImageBitmap()?.also { iconCache[cacheKey] = it }
        }
    }

    /** Opens a shortcut; false when it is gone or Win Launcher is not the home app. */
    fun startShortcut(app: AppItem, id: String): Boolean = runCatching {
        launcherApps.startShortcut(app.packageName, id, null, launchOptions(), app.user); true
    }.getOrDefault(false)

    /**
     * Keeps a shortcut on a tile working after the app drops it from its own list (a chat that is no
     * longer recent): the phone keeps pinned shortcuts for the home app that pinned them.
     */
    fun keepShortcut(app: AppItem, id: String) {
        scope.launch {
            runCatching {
                val q = LauncherApps.ShortcutQuery().setPackage(app.packageName).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val ids = launcherApps.getShortcuts(q, app.user).orEmpty().map { it.id }.toMutableSet()
                if (ids.add(id)) launcherApps.pinShortcuts(app.packageName, ids.toList(), app.user)
            }
        }
    }

    fun launch(item: AppItem, opts: android.os.Bundle?) {
        launcherApps.startMainActivity(ComponentName(item.packageName, item.className), item.user, null, opts)
    }

    fun launchOptions(): android.os.Bundle =
        ActivityOptions.makeCustomAnimation(context, R.anim.wl_app_enter, R.anim.wl_hold).toBundle()

    fun openAppInfo(item: AppItem) {
        runCatching {
            launcherApps.startAppDetailsActivity(ComponentName(item.packageName, item.className), item.user, null, null)
        }
    }

    fun uninstall(item: AppItem) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Opens a system screen; false when the phone has none for [intent]. */
    private val photoCache = LruCache<String, ImageBitmap>(30)
    private val thumbCache = LruCache<String, ImageBitmap>(150)

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** A favourite contact's photo, or null (no photo, or contacts access not allowed). */
    suspend fun contactPhoto(lookup: String, sizePx: Int = 240, small: Boolean = false): ImageBitmap? = withContext(Dispatchers.IO) {
        val cache = if (small) thumbCache else photoCache
        cache.get(lookup)?.let { return@withContext it }
        if (!hasContactsPermission()) return@withContext null
        runCatching {
            val cr = context.contentResolver
            val uri = ContactsContract.Contacts.lookupContact(cr, Uri.parse(lookup)) ?: return@runCatching null
            // Lists take the small thumbnail: quick to read while scrolling
            ContactsContract.Contacts.openContactPhotoInputStream(cr, uri, !small)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val big = maxOf(bmp.width, bmp.height)
                val out = if (big > sizePx) {
                    val s = sizePx.toFloat() / big
                    Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true)
                } else bmp
                out.asImageBitmap()
            }
        }.getOrNull()?.also { cache.put(lookup, it) }
    }

    fun clearPhotoCache() { photoCache.evictAll(); thumbCache.evictAll() }

    /** Everyone in contacts, A to Z, with or without a number; empty without contacts access. */
    suspend fun allContacts(): List<HubContact> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyList()
        runCatching {
            val out = ArrayList<HubContact>()
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.STARRED),
                null, null, "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val key = c.getString(1) ?: continue
                    val name = c.getString(2)?.trim().orEmpty().ifEmpty { continue }
                    out.add(HubContact(ContactsContract.Contacts.getLookupUri(c.getLong(0), key).toString(), name, c.getInt(3) == 1))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /** The contact's groups (family, work...) with who is in each; the phone's automatic groups left out. */
    suspend fun contactGroups(): List<ContactGroup> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyList()
        runCatching {
            val cr = context.contentResolver
            val titles = LinkedHashMap<Long, String>()
            cr.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE, ContactsContract.Groups.AUTO_ADD, ContactsContract.Groups.FAVORITES, ContactsContract.Groups.DELETED),
                null, null, ContactsContract.Groups.TITLE
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(2) == 1 || c.getInt(3) == 1 || c.getInt(4) == 1) continue
                    val title = c.getString(1)?.trim()?.removePrefix("System Group:")?.trim().orEmpty().ifEmpty { continue }
                    titles[c.getLong(0)] = title
                }
            }
            if (titles.isEmpty()) return@runCatching emptyList<ContactGroup>()
            val members = HashMap<Long, LinkedHashMap<String, com.winlauncher.app.data.Person>>()
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.GroupMembership.GROUP_ROW_ID, ContactsContract.Data.CONTACT_ID,
                    ContactsContract.Data.LOOKUP_KEY, ContactsContract.Data.DISPLAY_NAME_PRIMARY
                ),
                "${ContactsContract.Data.MIMETYPE} = ?", arrayOf(ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
                "${ContactsContract.Data.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val group = c.getLong(0)
                    if (group !in titles) continue
                    val key = c.getString(2) ?: continue
                    val name = c.getString(3)?.trim().orEmpty().ifEmpty { continue }
                    val lookup = ContactsContract.Contacts.getLookupUri(c.getLong(1), key).toString()
                    members.getOrPut(group) { LinkedHashMap() }[lookup] = com.winlauncher.app.data.Person(lookup, name)
                }
            }
            // The same group from two accounts shows once
            titles.entries.groupBy { it.value.lowercase() }.mapNotNull { (_, same) ->
                val people = same.flatMap { members[it.key]?.values.orEmpty() }.distinctBy { it.lookup }
                if (people.isEmpty()) null else ContactGroup(same.first().key, same.first().value, people)
            }
        }.getOrDefault(emptyList())
    }

    /** One contact's numbers, emails, birthday and star, for their contact card; null if gone or not allowed. */
    suspend fun contactDetails(lookup: String): ContactDetails? = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext null
        runCatching {
            val cr = context.contentResolver
            val res = context.resources
            val uri = ContactsContract.Contacts.lookupContact(cr, Uri.parse(lookup)) ?: return@runCatching null
            val id = uri.lastPathSegment ?: return@runCatching null
            var name = ""
            var starred = false
            cr.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.STARRED), null, null, null)?.use { c ->
                if (c.moveToFirst()) { name = c.getString(0)?.trim().orEmpty(); starred = c.getInt(1) == 1 }
            }
            val numbers = ArrayList<Pair<String, String>>()
            val emails = ArrayList<Pair<String, String>>()
            var birthday: String? = null
            cr.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3),
                "${ContactsContract.Data.CONTACT_ID} = ?", arrayOf(id), "${ContactsContract.Data.IS_SUPER_PRIMARY} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val value = c.getString(1)?.trim().orEmpty()
                    if (value.isEmpty()) continue
                    val type = c.getInt(2)
                    val label = c.getString(3)
                    when (c.getString(0)) {
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val tail = value.filter(Char::isDigit).takeLast(9)
                            if (numbers.none { it.second.filter(Char::isDigit).takeLast(9) == tail }) {
                                numbers.add(ContactsContract.CommonDataKinds.Phone.getTypeLabel(res, type, label).toString() to value)
                            }
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                            if (emails.none { it.second.equals(value, ignoreCase = true) }) {
                                emails.add(ContactsContract.CommonDataKinds.Email.getTypeLabel(res, type, label).toString() to value)
                            }
                        ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE ->
                            if (type == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY) birthday = value
                    }
                }
            }
            ContactDetails(lookup, name, numbers, emails, birthday, starred, uri.toString())
        }.getOrNull()
    }

    /** Apps that can show pictures (galleries first asked as such), for the photos tile's choice. */
    fun galleryApps(): List<AppItem> {
        val pm = context.packageManager
        val pkgs = LinkedHashSet<String>()
        listOf(
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media/external/images/media/1"), "image/*")
        ).forEach { intent ->
            runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull()?.forEach { ri -> ri.activityInfo?.packageName?.let(pkgs::add) }
        }
        return _apps.value.filter { it.isMainUser && it.packageName in pkgs }.distinctBy { it.packageName }
    }

    /** The person's main (else first) phone number, or null (none, or no contacts access). */
    suspend fun contactNumber(lookup: String): String? = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext null
        runCatching {
            val cr = context.contentResolver
            val contact = ContactsContract.Contacts.lookupContact(cr, Uri.parse(lookup)) ?: return@runCatching null
            val id = contact.lastPathSegment ?: return@runCatching null
            cr.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(id),
                "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC"
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }

    fun isInstalled(pkg: String): Boolean = _apps.value.any { it.packageName == pkg }

    /**
     * Opens this person's WhatsApp chat itself, not just the app: WhatsApp's own row in the contact when
     * it has one, else its chat link with the number in international form (a local number without the
     * country code only opens WhatsApp's home page). Null if neither WhatsApp is installed.
     */
    suspend fun whatsAppIntent(lookup: String, number: String): Intent? = withContext(Dispatchers.IO) {
        val pkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { isInstalled(it) } ?: return@withContext null
        val mime = if (pkg == "com.whatsapp") "vnd.android.cursor.item/vnd.com.whatsapp.profile" else "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"
        if (hasContactsPermission()) {
            val row = runCatching {
                val cr = context.contentResolver
                val id = ContactsContract.Contacts.lookupContact(cr, Uri.parse(lookup))?.lastPathSegment
                id?.let {
                    cr.query(
                        ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID),
                        "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?", arrayOf(it, mime), null
                    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                }
            }.getOrNull()
            if (row != null) {
                return@withContext Intent(Intent.ACTION_VIEW)
                    .setDataAndType(android.content.ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, row), mime)
                    .setPackage(pkg)
            }
        }
        val digits = internationalDigits(number) ?: return@withContext context.packageManager.getLaunchIntentForPackage(pkg)
        Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$digits")).setPackage(pkg)
    }

    /** [number] as digits with the country code in front (the SIM's or network's country), or null. */
    private fun internationalDigits(number: String): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
        val iso = listOfNotNull(tm?.networkCountryIso, tm?.simCountryIso, java.util.Locale.getDefault().country)
            .firstOrNull { it.isNotBlank() }?.uppercase(java.util.Locale.ROOT)
        val e164 = iso?.let { runCatching { android.telephony.PhoneNumberUtils.formatNumberToE164(number, it) }.getOrNull() }
        val digits = (e164 ?: number).filter { it.isDigit() }
        return digits.takeIf { it.length >= 7 }
    }

    /** Starred contacts with a phone number (24 at most), for the phone app's speed dial; empty without contacts access. */
    suspend fun favourites(): List<Favourite> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyList()
        runCatching {
            val cr = context.contentResolver
            val out = ArrayList<Favourite>()
            cr.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${ContactsContract.Contacts.STARRED} = 1 AND ${ContactsContract.Contacts.HAS_PHONE_NUMBER} = 1", null,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
            )?.use { c ->
                while (c.moveToNext() && out.size < 24) {
                    val id = c.getLong(0)
                    val key = c.getString(1) ?: continue
                    val name = c.getString(2)?.trim().orEmpty().ifEmpty { continue }
                    val number = cr.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(id.toString()),
                        "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC"
                    )?.use { p -> if (p.moveToFirst()) p.getString(0) else null } ?: continue
                    out.add(Favourite(ContactsContract.Contacts.getLookupUri(id, key).toString(), name, number))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /** Everyone in contacts with a phone number, A to Z, each with all their numbers; empty without access. */
    suspend fun phoneContacts(): List<PhoneContact> = withContext(Dispatchers.IO) {
        if (!hasContactsPermission()) return@withContext emptyList()
        runCatching {
            val byId = LinkedHashMap<Long, PhoneContact>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL,
                    ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
                ),
                null, null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC, ${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val key = c.getString(1) ?: continue
                    val number = c.getString(3)?.trim().orEmpty().ifEmpty { continue }
                    val name = c.getString(2)?.trim().orEmpty().ifEmpty { number }
                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, c.getInt(4), c.getString(5)).toString()
                    val now = byId.getOrPut(id) { PhoneContact(ContactsContract.Contacts.getLookupUri(id, key).toString(), name, emptyList()) }
                    // The same number saved twice (with and without the country code) shows once
                    val tail = number.filter(Char::isDigit).takeLast(9)
                    if (now.numbers.none { it.second.filter(Char::isDigit).takeLast(9) == tail }) {
                        byId[id] = now.copy(numbers = now.numbers + (label to number))
                    }
                }
            }
            byId.values.toList()
        }.getOrDefault(emptyList())
    }

    fun hasCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    /** The newest calls (60 at most), for the phone app's history; empty without call-log access. */
    suspend fun recentCalls(): List<CallEntry> = withContext(Dispatchers.IO) {
        if (!hasCallLogPermission()) return@withContext emptyList()
        runCatching {
            val cols = arrayOf(
                android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.CACHED_NAME,
                android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE, android.provider.CallLog.Calls.DURATION,
                android.provider.CallLog.Calls.CACHED_LOOKUP_URI, android.provider.CallLog.Calls.CACHED_NUMBER_TYPE,
                android.provider.CallLog.Calls.CACHED_NUMBER_LABEL
            )
            val out = ArrayList<CallEntry>()
            context.contentResolver.query(
                android.provider.CallLog.Calls.CONTENT_URI, cols, null, null, "${android.provider.CallLog.Calls.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < 150) {
                    val num = c.getString(0)?.trim().orEmpty()
                    if (num.isEmpty()) continue
                    val name = c.getString(1)?.trim()?.ifEmpty { null }
                    // "Mobile", "Work"... only for saved numbers (unsaved ones have no type)
                    val label = if (name == null) null else runCatching {
                        ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, c.getInt(6), c.getString(7)).toString()
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    out.add(CallEntry(num, name, c.getInt(2), c.getLong(3), c.getLong(4), c.getString(5)?.ifEmpty { null }, label))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /** Contacts whose name matches [q] (6 at most), for the app list's search; empty without contacts access. */
    suspend fun searchContacts(q: String): List<com.winlauncher.app.data.Person> = withContext(Dispatchers.IO) {
        if (q.isBlank() || !hasContactsPermission()) return@withContext emptyList()
        runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
            val cols = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val out = ArrayList<com.winlauncher.app.data.Person>()
            context.contentResolver.query(uri, cols, null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)?.use { c ->
                while (c.moveToNext() && out.size < 6) {
                    val id = c.getLong(0)
                    val key = c.getString(1) ?: continue
                    val name = c.getString(2)?.trim().orEmpty().ifEmpty { continue }
                    out.add(com.winlauncher.app.data.Person(ContactsContract.Contacts.getLookupUri(id, key).toString(), name))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun openIntent(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), launchOptions())
        true
    }.getOrDefault(false)

    private fun defaultPackage(intent: Intent): String? {
        val ri = runCatching {
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull() ?: return null
        val pkg = ri.activityInfo?.packageName ?: return null
        // "android" is the chooser: there is no default
        return pkg.takeIf { it != "android" }
    }

    /** First Start layout: the phone's own apps for calls, messages, mail and so on, where found. */
    fun defaultLayout(): List<Tile> {
        val apps = _apps.value.filter { it.isMainUser }
        fun appFor(pkg: String?): AppItem? = pkg?.let { p -> apps.firstOrNull { it.packageName == p } }
        fun cat(category: String) = defaultPackage(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category))

        val wanted: List<Pair<String?, TileSize>> = listOf(
            CLOCK_TILE to TileSize.Wide,
            appFor(defaultPackage(Intent(Intent.ACTION_DIAL)))?.key to TileSize.Medium,
            appFor(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull())?.key to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_EMAIL))?.key to TileSize.Medium,
            appFor(calendarPackage)?.key to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_GALLERY))?.key to TileSize.Medium,
            appFor(defaultPackage(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))?.key to TileSize.Small,
            appFor(defaultPackage(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)))?.key to TileSize.Small,
            appFor(defaultPackage(Intent(Settings.ACTION_SETTINGS)))?.key to TileSize.Small,
            appFor("com.android.vending")?.key to TileSize.Small,
            appFor(cat(Intent.CATEGORY_APP_MUSIC))?.key to TileSize.Medium,
            BATTERY_TILE to TileSize.Medium,
            appFor(cat(Intent.CATEGORY_APP_CONTACTS))?.key to TileSize.Small,
            appFor(cat(Intent.CATEGORY_APP_MAPS))?.key to TileSize.Small,
            appFor(clockPackage)?.key to TileSize.Small
        )
        val keys = LinkedHashMap<String, TileSize>()
        wanted.forEach { (k, s) -> if (k != null && k !in keys) keys[k] = s }
        // Phones that answer few of those still get a full first screen
        if (keys.size < 10) apps.take(12).forEach { if (keys.size < 14 && it.key !in keys) keys[it.key] = TileSize.Small }
        var id = 1L
        return keys.map { (k, s) -> Tile(id++, k, s) }
    }
}

/** One call in the phone's call log: [type] is a CallLog.Calls type (incoming, outgoing, missed...). */
data class CallEntry(
    val number: String,
    val name: String?,
    val type: Int,
    val time: Long,
    val seconds: Long,
    /** The saved contact's lookup URI, or null for a number not in contacts. */
    val lookup: String? = null,
    /** The number's kind in the contact ("Mobile", "Work"...), or null. */
    val label: String? = null
)

/** A contact in the people hub. */
data class HubContact(val lookup: String, val name: String, val starred: Boolean) {
    val person get() = com.winlauncher.app.data.Person(lookup, name)
}

/** A contacts group (family, work...) and the people in it, A to Z. */
data class ContactGroup(val id: Long, val title: String, val members: List<com.winlauncher.app.data.Person>)

/** What a contact card shows: [numbers] and [emails] are (label, value), the main one first. */
data class ContactDetails(
    val lookup: String,
    val name: String,
    val numbers: List<Pair<String, String>>,
    val emails: List<Pair<String, String>>,
    /** As saved: "1990-05-14", or "--05-14" without a year. */
    val birthday: String?,
    val starred: Boolean,
    /** The contact's content URI, for "edit" and "open in contacts". */
    val uri: String
)

/** A contact on the phone app's contacts page: [numbers] are (label, number), the main one first. */
data class PhoneContact(val lookup: String, val name: String, val numbers: List<Pair<String, String>>)

/** A starred contact on the phone app's speed dial. */
data class Favourite(val lookup: String, val name: String, val number: String)
