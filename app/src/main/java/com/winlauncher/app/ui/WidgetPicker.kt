package com.winlauncher.app.ui

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import android.widget.RemoteViews
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.winlauncher.app.data.LauncherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import com.winlauncher.app.core.tr

/** One widget an app offers: its name, the room it asks for (in Start blocks) and what it says about itself. */
private class WidgetChoice(val info: AppWidgetProviderInfo, val label: String, val w: Int, val h: Int, val about: String?)

/** All the widgets of one app, under one row. */
private class WidgetGroup(val key: String, val label: String, val icon: ImageBitmap?, val widgets: List<WidgetChoice>)

/**
 * Hold an empty spot on Start > add a widget, or Win Settings > applications > widget: every app's widgets, grouped under the app (one row per app, however many
 * widgets it has). Tap an app to unfold its widgets, each with a preview of how it looks; tap one to put it on
 * Start. The phone's own list is still one tap away in the app bar.
 */
@Composable
fun WidgetPicker(state: LauncherState, actions: LauncherActions, onClose: () -> Unit) {
    val context = LocalContext.current
    val groups by produceState<List<WidgetGroup>?>(null) { value = withContext(Dispatchers.IO) { loadWidgetGroups(context) } }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val q = query.trim().lowercase(Locale.getDefault())
    val shown = remember(groups, q) {
        groups.orEmpty().mapNotNull { g ->
            if (q.isEmpty() || g.label.lowercase(Locale.getDefault()).contains(q)) g
            else g.widgets.filter { it.label.lowercase(Locale.getDefault()).contains(q) }
                .takeIf { it.isNotEmpty() }?.let { WidgetGroup(g.key, g.label, g.icon, it) }
        }
    }
    MetroPage(
        app = tr("add to start"),
        pivots = listOf(tr("widgets")),
        onBack = onClose,
        turnstile = state.animations,
        fill = true,
        actions = listOf(BarAction(Glyphs.open, tr("phone's list")) { onClose(); actions.pickWidgetSystem() })
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 20.dp)) { SearchBox(query, tr("Search widgets"), state.rounded) { query = it } }
            Spacer(Modifier.height(8.dp))
            when {
                groups == null -> Box(Modifier.padding(horizontal = 20.dp)) { MetroLoading(tr("Reading your widgets...")) }
                shown.isEmpty() -> Box(Modifier.padding(horizontal = 20.dp)) {
                    Hint(if (q.isEmpty()) tr("No app on this phone offers a widget.") else tr("No widget matches that search."))
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 16.dp, bottom = 16.dp)) {
                    items(shown, key = { it.key }) { g ->
                        // While searching, every app found shows its widgets
                        val unfolded = q.isNotEmpty() || open == g.key
                        Column {
                            AppHeader(g, unfolded, state.rounded) { open = if (open == g.key) null else g.key }
                            AnimatedVisibility(unfolded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                Column(Modifier.padding(start = 62.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    g.widgets.forEach { w ->
                                        WidgetCard(w, state.rounded) {
                                            onClose()
                                            actions.addWidget(w.info.provider, w.info.profile)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHeader(g: WidgetGroup, unfolded: Boolean, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().plainClick(g.label, onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(shapeOf(rounded)), contentAlignment = Alignment.Center) {
            g.icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } ?: Glyph(Glyphs.toggles, p.fg, 26.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(g.label, style = textStyle(20, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                if (g.widgets.size == 1) tr("1 widget") else tr("{0} widgets", g.widgets.size),
                style = textStyle(13, color = if (unfolded) p.accentText else p.muted)
            )
        }
        Glyph(if (unfolded) Glyphs.up else Glyphs.down, p.muted, 18.dp)
    }
}

/** One widget: its preview (the live preview layout where the app has one, else its preview picture), name and size. */
@Composable
private fun WidgetCard(w: WidgetChoice, rounded: Boolean, onPick: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, w.info.provider) {
        if (hasLayoutPreview(w.info)) return@produceState
        value = withContext(Dispatchers.IO) { previewPicture(context, w.info) }
    }
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // As wide as the room allows, in the widget's own shape (not taller than about a third of the screen)
            val h = (maxWidth * w.h / w.w.coerceAtLeast(1)).coerceIn(72.dp, 220.dp)
            Box(
                Modifier.fillMaxWidth().height(h).clip(shapeOf(rounded)).background(p.fg.copy(alpha = 0.07f)).padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (hasLayoutPreview(w.info)) {
                    AndroidView(
                        factory = { ctx ->
                            runCatching {
                                AppWidgetHostView(ctx).apply {
                                    setAppWidget(0, w.info)
                                    updateAppWidget(RemoteViews(w.info.provider.packageName, w.info.previewLayout))
                                }
                            }.getOrElse { android.widget.FrameLayout(ctx) }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                }
                // Taps go to the card, never into the preview
                Box(Modifier.fillMaxSize().plainClick(tr("Add {0}", w.label), onPick))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(w.label, style = textStyle(16, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            BasicText("${w.w} x ${w.h}", style = textStyle(13, color = p.accentText))
        }
        w.about?.let { BasicText(it, style = textStyle(13, color = p.muted), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

private fun hasLayoutPreview(info: AppWidgetProviderInfo): Boolean = Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0

/** Every widget on the phone (and in a work profile), grouped by app, apps A to Z. */
private fun loadWidgetGroups(context: Context): List<WidgetGroup> {
    val wm = AppWidgetManager.getInstance(context)
    val pm = context.packageManager
    val profiles: List<UserHandle> = runCatching { context.getSystemService(UserManager::class.java).userProfiles }.getOrNull()
        ?: listOf(android.os.Process.myUserHandle())
    val all = profiles.flatMap { u -> runCatching { wm.getInstalledProvidersForProfile(u) }.getOrNull().orEmpty() }
    val density = context.resources.displayMetrics.density
    val collator = Collator.getInstance()
    return all.groupBy { it.provider.packageName + "|" + it.profile.hashCode() }.map { (key, list) ->
        val pkg = list.first().provider.packageName
        val appLabel = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        val icon = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()?.let { drawableBitmap(it, 128) }?.asImageBitmap()
        val widgets = list.map { info ->
            val (w, h) = blocksOf(info, density)
            val about = if (Build.VERSION.SDK_INT >= 31) runCatching { info.loadDescription(context)?.toString() }.getOrNull() else null
            WidgetChoice(info, runCatching { info.loadLabel(pm) }.getOrNull() ?: appLabel, w, h, about?.takeIf { it.isNotBlank() })
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
        WidgetGroup(key, appLabel, icon, widgets)
    }.sortedWith { a, b -> collator.compare(a.label, b.label) }
}

/** The room a widget asks for, in Start blocks (about 70 dp each), as the tile it becomes is sized. */
private fun blocksOf(info: AppWidgetProviderInfo, density: Float): Pair<Int, Int> {
    if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) return info.targetCellWidth to info.targetCellHeight
    val w = (info.minWidth / density / 70f).toInt() + 1
    val h = (info.minHeight / density / 70f).toInt() + 1
    return w.coerceIn(1, 4) to h.coerceIn(1, 4)
}

/** The widget's preview picture, else its icon, at most about 600 px. */
private fun previewPicture(context: Context, info: AppWidgetProviderInfo): ImageBitmap? {
    val dpi = context.resources.displayMetrics.densityDpi
    val d = runCatching { info.loadPreviewImage(context, dpi) }.getOrNull()
        ?: runCatching { info.loadIcon(context, dpi) }.getOrNull()
        ?: return null
    return runCatching { drawableBitmap(d, 600).asImageBitmap() }.getOrNull()
}

private fun drawableBitmap(d: Drawable, maxPx: Int): Bitmap {
    val iw = d.intrinsicWidth.takeIf { it > 0 } ?: maxPx
    val ih = d.intrinsicHeight.takeIf { it > 0 } ?: maxPx
    val scale = minOf(1f, maxPx.toFloat() / maxOf(iw, ih))
    val w = (iw * scale).toInt().coerceAtLeast(1)
    val h = (ih * scale).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    d.setBounds(0, 0, w, h)
    d.draw(Canvas(bmp))
    return bmp
}
