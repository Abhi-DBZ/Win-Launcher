package com.winlauncher.app.ui

import android.Manifest
import android.content.Intent
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.CallEntry
import com.winlauncher.app.core.PhoneContact
import androidx.compose.foundation.layout.width
import com.winlauncher.app.core.Favourite
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Person
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import com.winlauncher.app.core.tr

/**
 * The launcher's own phone app (the dialer's tile opens it), laid out as Windows Phone 8.1's: history and
 * speed dial pivots, and an app bar with the keypad, contacts and search. The keypad slides up over the page
 * only when asked for. Calls go through the phone's own call screen; nothing here runs once it is closed.
 */
@Composable
fun PhoneApp(state: LauncherState, repo: AppRepository, actions: LauncherActions, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var keypad by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    // Read once per opening (and again after a permission answer): no listener left running
    val calls by produceState<List<CallEntry>?>(null, state.resumeSignal) { value = repo.recentCalls() }
    val favourites by produceState<List<Favourite>?>(null, state.resumeSignal) { value = repo.favourites() }
    val contacts by produceState<List<PhoneContact>?>(null, state.resumeSignal) { value = repo.phoneContacts() }
    val call: (String) -> Unit = { n -> actions.callNumber(n) }
    val openContact: (CallEntry) -> Unit = { c ->
        if (c.lookup != null) actions.openPerson(Person(c.lookup, c.name ?: c.number))
        else actions.startIntent(
            Intent(ContactsContract.Intents.Insert.ACTION)
                .setType(ContactsContract.RawContacts.CONTENT_TYPE)
                .putExtra(ContactsContract.Intents.Insert.PHONE, c.number)
        )
    }
    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = tr("phone"),
            pivots = listOf(tr("history"), tr("speed dial"), tr("contacts")),
            onBack = onClose,
            turnstile = state.animations,
            fill = true,
            actions = listOf(
                BarAction(Glyphs.keypad, tr("keypad")) { keypad = true },
                BarAction(Glyphs.search, tr("search")) { query = if (query == null) "" else null }
            )
        ) { page ->
            query?.let { q -> SearchBox(q, state.rounded) { query = it } }
            val q = query.orEmpty().trim()
            if (page == 0) {
                History(
                    calls?.let { list -> if (q.isEmpty()) list else list.filter { matches(it.name, it.number, q) } },
                    repo.hasCallLogPermission(),
                    onAsk = { actions.requestPermission(Manifest.permission.READ_CALL_LOG) },
                    onCall = { call(it.number) },
                    onContact = openContact
                )
            } else if (page == 2) {
                Contacts(
                    contacts?.let { list -> if (q.isEmpty()) list else list.filter { c -> c.numbers.any { matches(c.name, it.second, q) } } },
                    allowed = repo.hasContactsPermission(),
                    rounded = state.rounded,
                    onAsk = { actions.requestPermission(Manifest.permission.READ_CONTACTS) },
                    onCall = call,
                    onCard = { c -> actions.openPerson(Person(c.lookup, c.name)) }
                )
            } else {
                SpeedDial(
                    favourites?.let { list -> if (q.isEmpty()) list else list.filter { matches(it.name, it.number, q) } },
                    calls.orEmpty(),
                    repo, state.rounded,
                    allowed = repo.hasContactsPermission(),
                    onAsk = { actions.requestPermission(Manifest.permission.READ_CONTACTS) },
                    onOpenContacts = { actions.startIntent(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) },
                    onCall = call
                )
            }
        }
        AnimatedVisibility(
            visible = keypad,
            enter = slideInVertically(tween(220)) { it },
            exit = slideOutVertically(tween(180)) { it }
        ) {
            KeypadSheet(
                typed = typed,
                match = calls.orEmpty().firstOrNull { typed.length >= 3 && digits(it.number).contains(digits(typed)) },
                onType = { typed = it },
                onCall = { call(typed) },
                onClose = { keypad = false }
            )
        }
    }
}

private fun digits(s: String) = s.filter(Char::isDigit)

private fun matches(name: String?, number: String, q: String): Boolean =
    name?.contains(q, ignoreCase = true) == true || (digits(q).isNotEmpty() && digits(number).contains(digits(q)))

/** Same person: the last 9 digits match (so +91 98... and 098... are one number). */
private fun sameNumber(a: String, b: String) = digits(a).takeLast(9) == digits(b).takeLast(9)

@Composable
private fun SearchBox(q: String, rounded: Boolean, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = q,
        onValueChange = onChange,
        singleLine = true,
        textStyle = textStyle(18, color = p.fg),
        cursorBrush = SolidColor(p.accent),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .focusRequester(focus)
            .semantics { contentDescription = tr("Search calls and people") },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.muted, shapeOf(rounded, 4)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) BasicText(tr("name or number"), style = textStyle(18, color = p.muted))
                    inner()
                }
                Box(Modifier.size(32.dp).plainClick(tr("Close search")) { onChange(""); }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.close, p.muted, 14.dp)
                }
            }
        }
    )
}

// ---------------------------------------------------------------- history

/** A run of calls with the same number, shown once with a count, as Windows Phone does: "Home (3)". */
private data class CallGroup(val newest: CallEntry, val count: Int)

private fun grouped(calls: List<CallEntry>): List<CallGroup> {
    val out = ArrayList<CallGroup>()
    for (c in calls) {
        val last = out.lastOrNull()
        if (last != null && sameNumber(last.newest.number, c.number)) out[out.size - 1] = last.copy(count = last.count + 1)
        else out.add(CallGroup(c, 1))
    }
    return out
}

private fun kindOf(type: Int) = when (type) {
    CallLog.Calls.OUTGOING_TYPE -> tr("Outgoing")
    CallLog.Calls.MISSED_TYPE -> tr("Missed")
    CallLog.Calls.REJECTED_TYPE -> tr("Declined")
    CallLog.Calls.BLOCKED_TYPE -> tr("Blocked")
    CallLog.Calls.VOICEMAIL_TYPE -> tr("Voicemail")
    else -> tr("Incoming")
}

/** "1:23pm" today, "yesterday 1:23pm", "Wed 1:23pm" this week, else "3 Dec". */
private fun whenText(ms: Long, is24: Boolean): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, LocalDate.now(zone))
    val time = SimpleDateFormat(if (is24) "H:mm" else "h:mma", Locale.getDefault()).format(Date(ms)).lowercase(Locale.getDefault())
    return when {
        days <= 0L -> time
        days == 1L -> tr("yesterday {0}", time)
        days < 7L -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(ms)) + " " + time
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
    }
}

@Composable
private fun ColumnScope.History(
    calls: List<CallEntry>?,
    allowed: Boolean,
    onAsk: () -> Unit,
    onCall: (CallEntry) -> Unit,
    onContact: (CallEntry) -> Unit
) {
    val p = LocalPalette.current
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val groups = remember(calls) { grouped(calls.orEmpty()) }
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 12.dp)) {
        when {
            !allowed -> ActionRow(tr("Allow call history"), tr("Your recent calls show here. Tap one to call back."), onAsk)
            calls == null -> Unit
            groups.isEmpty() -> BasicText(tr("nothing here"), style = textStyle(22, FontWeight.Light, p.muted))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(groups) { g ->
                    val c = g.newest
                    val missed = c.type == CallLog.Calls.MISSED_TYPE || c.type == CallLog.Calls.REJECTED_TYPE
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).plainClick(tr("Call {0}", c.name ?: c.number)) { onCall(c) }) {
                            BasicText(
                                (c.name ?: c.number) + if (g.count > 1) " (${g.count})" else "",
                                style = textStyle(24, FontWeight.Light, if (missed) p.accentText else p.fg),
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            BasicText(
                                listOfNotNull(kindOf(c.type), c.label, whenText(c.time, is24)).joinToString(", "),
                                style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        // The round person button: the contact card, or add the number to contacts
                        Box(
                            Modifier.size(44.dp).plainClick(if (c.lookup != null) tr("Contact card") else tr("Save to contacts")) { onContact(c) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(32.dp).border(1.5.dp, p.fg, CircleShape), contentAlignment = Alignment.Center) {
                                Glyph(if (c.lookup != null) Glyphs.people else Glyphs.plus, p.fg, 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- contacts

/**
 * Everyone with a phone number, A to Z under letter boxes (the letter stays at the top while its names
 * scroll). A tap calls; someone with more numbers first shows them to pick from. Hold for the contact card.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.Contacts(
    contacts: List<PhoneContact>?,
    allowed: Boolean,
    rounded: Boolean,
    onAsk: () -> Unit,
    onCall: (String) -> Unit,
    onCard: (PhoneContact) -> Unit
) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf<String?>(null) }
    val groups = remember(contacts) {
        contacts.orEmpty().groupBy { c ->
            val ch = c.name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
            if (ch != null && ch in 'A'..'Z') ch.toString() else "#"
        }.toSortedMap(compareBy { if (it == "#") "" else it })
    }
    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 12.dp)) {
        when {
            !allowed -> ActionRow(tr("Allow contacts"), tr("Everyone in your contacts shows here, one tap to call."), onAsk)
            contacts == null -> Unit
            groups.isEmpty() -> BasicText(tr("nothing here"), style = textStyle(22, FontWeight.Light, p.muted))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                groups.forEach { (letter, list) ->
                    stickyHeader(key = "h:$letter") {
                        Box(Modifier.fillMaxWidth().background(p.bg).padding(top = 8.dp, bottom = 4.dp)) {
                            Box(
                                Modifier.size(44.dp).border(2.dp, p.accent, shapeOf(rounded)).padding(start = 7.dp, bottom = 1.dp),
                                contentAlignment = Alignment.BottomStart
                            ) { BasicText(letter.lowercase(), style = textStyle(24, FontWeight.Light, p.fg)) }
                        }
                    }
                    items(list, key = { it.lookup }) { c ->
                        val expanded = open == c.lookup
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(c.lookup, c.numbers.size) {
                                        detectTapGestures(
                                            onTap = {
                                                if (c.numbers.size == 1) onCall(c.numbers[0].second)
                                                else open = if (expanded) null else c.lookup
                                            },
                                            onLongPress = { onCard(c) }
                                        )
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(44.dp).background(p.accent, shapeOf(rounded)), contentAlignment = Alignment.Center) {
                                    BasicText(c.name.take(1).uppercase(), style = textStyle(20, FontWeight.Light, Color.White))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    BasicText(c.name, style = textStyle(22, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BasicText(
                                        if (c.numbers.size == 1) "${c.numbers[0].first.lowercase()}  ${c.numbers[0].second}" else tr("{0} numbers", c.numbers.size),
                                        style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            // More than one number: each one to call, under the name
                            if (expanded) c.numbers.forEach { (label, number) ->
                                Column(
                                    Modifier.fillMaxWidth().plainClick(tr("Call {0} {1}", label, number)) { open = null; onCall(number) }
                                        .padding(start = 56.dp, top = 4.dp, bottom = 6.dp)
                                ) {
                                    BasicText(number, style = textStyle(20, FontWeight.Light, p.accentText), maxLines = 1)
                                    BasicText(label.lowercase(), style = textStyle(13, color = p.muted), maxLines = 1)
                                }
                            }
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

// ---------------------------------------------------------------- speed dial

@Composable
private fun ColumnScope.SpeedDial(
    favourites: List<Favourite>?,
    calls: List<CallEntry>,
    repo: AppRepository,
    rounded: Boolean,
    allowed: Boolean,
    onAsk: () -> Unit,
    onOpenContacts: () -> Unit,
    onCall: (String) -> Unit
) {
    val p = LocalPalette.current
    // People you call most, from the history (those not already starred)
    val frequent = remember(calls, favourites) {
        calls.filter { it.type == CallLog.Calls.OUTGOING_TYPE }
            .groupBy { digits(it.number).takeLast(9) }
            .values.filter { it.size >= 2 }
            .sortedByDescending { it.size }
            .map { it.first() to it.size }
            .filter { (c, _) -> favourites.orEmpty().none { sameNumber(it.number, c.number) } }
            .take(5)
    }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            !allowed -> ActionRow(tr("Allow contacts"), tr("Your starred contacts show here, one tap to call."), onAsk)
            favourites == null -> Unit
            favourites.isEmpty() -> {
                Hint(tr("Star people in your contacts app and they show here: one tap calls them."))
                MetroButton(tr("open contacts"), rounded, onClick = onOpenContacts)
            }
            else -> favourites.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { f -> FavouriteTile(f, repo, rounded) { onCall(f.number) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (frequent.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            GroupLabel(tr("called most"))
            frequent.forEach { (c, n) ->
                Column(Modifier.fillMaxWidth().plainClick(tr("Call {0}", c.name ?: c.number)) { onCall(c.number) }) {
                    BasicText(c.name ?: c.number, style = textStyle(24, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(listOfNotNull(c.label, tr("{0} calls", n)).joinToString(", "), style = textStyle(14, color = p.muted), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun RowScope.FavouriteTile(f: Favourite, repo: AppRepository, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val photo by produceState<ImageBitmap?>(null, f.lookup) { value = repo.contactPhoto(f.lookup) }
    Box(
        Modifier.weight(1f).aspectRatio(1f).background(p.accent, shapeOf(rounded)).plainClick(tr("Call {0}", f.name), onClick)
    ) {
        val pic = photo
        if (pic != null) {
            Image(pic, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
        } else {
            BasicText(
                f.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                style = textStyle(30, FontWeight.Light, Color.White),
                modifier = Modifier.align(Alignment.Center)
            )
        }
        BasicText(
            f.name, style = textStyle(13, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
        )
    }
}

// ---------------------------------------------------------------- keypad

/** The keypad, sliding up over the page; back or the arrow puts it away. */
@Composable
private fun KeypadSheet(typed: String, match: CallEntry?, onType: (String) -> Unit, onCall: () -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    BackHandler(onBack = onClose)
    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.topBar))
        Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).plainClick(tr("Close the keypad"), onClose), contentAlignment = Alignment.Center) {
                Glyph(Glyphs.down, p.fg, 20.dp)
            }
            BasicText(tr("PHONE"), style = textStyle(13, FontWeight.SemiBold, p.fg))
        }
        Keypad(typed, match, onType, onCall)
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun ColumnScope.Keypad(typed: String, match: CallEntry?, onType: (String) -> Unit, onCall: () -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val keyH = min(((maxHeight * 0.66f) - 4.dp * 5) / 5, 80.dp)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)
            ) {
                match?.let { m ->
                    BasicText(
                        m.name ?: m.number,
                        style = textStyle(18, color = p.accentText),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.plainClick(tr("Use {0}", m.name ?: m.number)) { onType(m.number) }
                    )
                }
                val size = when {
                    typed.length <= 11 -> 48
                    typed.length <= 15 -> 38
                    else -> 30
                }
                BasicText(typed.ifEmpty { " " }, style = textStyle(size, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.StartEllipsis)
            }
            Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val add = { k: String -> onType((typed + k).take(30)) }
                PadRow(keyH, listOf("1" to "", "2" to "ABC", "3" to "DEF"), add)
                PadRow(keyH, listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"), add)
                PadRow(keyH, listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"), add)
                PadRow(keyH, listOf("*" to "", "0" to "+", "#" to ""), add)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PadKey("+", "", keyH, tr("Plus, for a country code")) { add("+") }
                    PadKey("", "", keyH, tr("Call"), call = true, onClick = onCall)
                    PadKey("⌫", "", keyH, tr("Delete"), repeat = true) { onType(typed.dropLast(1)) }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PadRow(height: Dp, keys: List<Pair<String, String>>, onPress: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { (digit, letters) -> PadKey(digit, letters, height, digit) { onPress(digit) } }
    }
}

@Composable
private fun RowScope.PadKey(label: String, letters: String, height: Dp, description: String, call: Boolean = false, repeat: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val base = when {
        call -> p.accent
        p.dark -> Color(0xFF2A2A2A)
        else -> Color(0xFFE2E2E2)
    }
    val ink = if (call || pressed || p.dark) Color.White else Color.Black
    Box(
        Modifier
            .weight(1f)
            .height(height)
            .background(if (pressed) p.accent else base)
            .semantics { contentDescription = description }
            .then(
                // Delete keeps going while held; each repeat gets a lighter tick than the touch.
                if (repeat) Modifier.holdRepeat(source) { first ->
                    com.winlauncher.app.core.Haptics.play(
                        if (first) com.winlauncher.app.core.Feel.Click else com.winlauncher.app.core.Feel.Tick,
                        com.winlauncher.app.core.HapticArea.Keys, scale = if (first) KEY_HAPTIC else 0.6f
                    )
                    onClick()
                } else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button) {
                    com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Click, com.winlauncher.app.core.HapticArea.Keys, scale = KEY_HAPTIC)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (call) Glyph(Glyphs.phone, Color.White, 28.dp)
        else Row(verticalAlignment = Alignment.Bottom) {
            BasicText(label, style = textStyle(28, FontWeight.Light, ink))
            if (letters.isNotEmpty()) {
                BasicText(letters, style = textStyle(11, color = ink.copy(alpha = 0.6f)), modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            }
        }
    }
}
