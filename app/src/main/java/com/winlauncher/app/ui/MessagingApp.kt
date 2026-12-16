package com.winlauncher.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.util.Patterns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.winlauncher.app.core.AppRepository
import com.winlauncher.app.core.PhoneContact
import com.winlauncher.app.core.Sim
import com.winlauncher.app.core.SmsItem
import com.winlauncher.app.core.SmsKind
import com.winlauncher.app.core.SmsRepository
import com.winlauncher.app.core.SmsThread
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.data.Person
import com.winlauncher.app.data.TileSize
import com.winlauncher.app.data.contactKey
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import com.winlauncher.app.core.tr

/** A conversation to show: known by its number; the SMS store's thread is found once a message exists. */
private data class Convo(val address: String, val name: String?, val lookup: String?, val text: String = "")

private val SECTIONS = listOf("all", "unread", "personal", "transactions", "otps", "offers")

/**
 * The launcher's messaging app (the messages app's tile opens it when it is on), laid out as Windows Phone 8.1's:
 * conversations under section pivots, a conversation in speech blocks, and a "to:" page for a new one. It reads the
 * phone's SMS and sends through Android; the phone's own messages app stays the default and keeps the notifications.
 * The SMS store is watched only while this app is open.
 */
@Composable
fun MessagingApp(state: LauncherState, repo: AppRepository, actions: LauncherActions, onClose: () -> Unit) {
    val context = LocalContext.current
    val sms = remember { SmsRepository(context.applicationContext) }
    var changes by remember { mutableIntStateOf(0) }
    DisposableEffect(state.resumeSignal) {
        val stop = sms.watch { changes++ }
        onDispose { stop() }
    }
    val people by produceState<List<PhoneContact>>(emptyList(), state.resumeSignal) { value = repo.phoneContacts() }
    val byNumber = remember(people) {
        HashMap<String, PhoneContact>().apply { people.forEach { c -> c.numbers.forEach { put(SmsRepository.numberKey(it.second), c) } } }
    }
    val threads by produceState<List<SmsThread>?>(null, state.resumeSignal, changes, byNumber) { value = sms.threads(byNumber) }
    var open by remember { mutableStateOf<Convo?>(null) }
    var composing by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    // Asked for from a contact (their card, a contact tile's menu) or a messages notification: straight to that
    // conversation. A notification gives a name or a number; a name is found among the conversations once loaded.
    LaunchedEffect(state.messagesTo, threads) {
        val to = state.messagesTo ?: return@LaunchedEffect
        val key = SmsRepository.numberKey(to)
        val byName = threads?.firstOrNull { it.title.equals(to.trim(), ignoreCase = true) || SmsRepository.numberKey(it.address) == key }
        when {
            byName != null -> { state.messagesTo = null; open = Convo(byName.address, byName.name, byName.lookup) }
            SmsRepository.canReply(to) -> {
                state.messagesTo = null
                val who = byNumber[key]
                open = Convo(to, who?.name, who?.lookup)
            }
            // Not found (yet): wait for the conversations; once they are in, give up and show the list
            threads != null -> state.messagesTo = null
        }
    }
    val canRead = sms.canRead()

    Box(Modifier.fillMaxSize()) {
        MetroPage(
            app = tr("messaging"),
            pivots = SECTIONS,
            onBack = onClose,
            turnstile = state.animations,
            fill = true,
            covered = open != null || composing != null,
            actions = listOf(
                BarAction(Glyphs.plus, tr("new")) { composing = "" },
                BarAction(Glyphs.search, tr("search")) { query = if (query == null) "" else null }
            )
        ) { page ->
            query?.let { q -> SmsSearchBox(q, state.rounded) { query = it } }
            val q = query.orEmpty().trim()
            val list = threads?.filter { t ->
                when (page) {
                    1 -> t.unread > 0
                    2 -> t.kind == SmsKind.Personal
                    3 -> t.kind == SmsKind.Transaction
                    4 -> t.kind == SmsKind.Otp
                    5 -> t.kind == SmsKind.Offer
                    else -> true
                } && (q.isEmpty() || t.title.contains(q, true) || t.address.contains(q) || t.snippet.contains(q, true))
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 12.dp)) {
                when {
                    !canRead -> Column {
                        ActionRow(tr("Allow SMS"), tr("Your conversations show here. Your messages app stays the default and keeps its notifications.")) {
                            sms.allowRestricted()
                            actions.requestPermissions(listOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS))
                        }
                    }
                    list == null -> Unit
                    list.isEmpty() -> BasicText(tr("nothing here"), style = textStyle(22, FontWeight.Light, LocalPalette.current.muted))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(list, key = { it.id }) { t ->
                            ThreadRow(
                                t, state, repo, sms,
                                menuOpen = menuFor == t.id,
                                onOpen = { menuFor = null; open = Convo(t.address, t.name, t.lookup) },
                                onHold = { menuFor = if (menuFor == t.id) null else t.id },
                                onPinTop = { sms.setPinned(t.id, !t.pinned); menuFor = null; changes++ },
                                onPinStart = {
                                    t.lookup?.let { state.pin(contactKey(it, t.title), TileSize.Medium) }
                                    menuFor = null
                                },
                                onCall = { actions.callNumber(t.address); menuFor = null },
                                onContact = {
                                    menuFor = null
                                    if (t.lookup != null) actions.openPerson(Person(t.lookup, t.title)) else actions.startIntent(addContact(t.address))
                                },
                                onCopy = { copy(context, it); menuFor = null }
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
        composing?.let { text ->
            NewMessagePage(state, people, onBack = { composing = null }) { address, name, lookup ->
                composing = null
                open = Convo(address, name, lookup, text)
            }
        }
        open?.let { c ->
            androidx.compose.runtime.key(c.address) {
                ConversationPage(
                    c, threads.orEmpty(), changes, state, repo, sms, actions,
                    onForward = { open = null; composing = it },
                    onBack = { open = null; changes++ }
                )
            }
        }
    }
}

private fun addContact(number: String) =
    Intent(ContactsContract.Intents.Insert.ACTION)
        .setType(ContactsContract.RawContacts.CONTENT_TYPE)
        .putExtra(ContactsContract.Intents.Insert.PHONE, number)

private fun copy(context: Context, text: String) {
    runCatching { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("message", text)) }
}

/** "1:23pm" today, "yesterday", "Wed" this week, else "3 Dec". */
private fun shortWhen(ms: Long, is24: Boolean): String {
    val zone = ZoneId.systemDefault()
    val days = ChronoUnit.DAYS.between(Instant.ofEpochMilli(ms).atZone(zone).toLocalDate(), LocalDate.now(zone))
    return when {
        days <= 0L -> SimpleDateFormat(if (is24) "H:mm" else "h:mma", Locale.getDefault()).format(Date(ms)).lowercase(Locale.getDefault())
        days == 1L -> tr("yesterday")
        days < 7L -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(ms))
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
    }
}

@Composable
private fun SmsSearchBox(q: String, rounded: Boolean, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = q,
        onValueChange = onChange,
        singleLine = true,
        textStyle = textStyle(18, color = p.fg),
        cursorBrush = SolidColor(p.accent),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp).focusRequester(focus),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).border(2.dp, p.muted, shapeOf(rounded, 4)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) BasicText(tr("name, number or words"), style = textStyle(18, color = p.muted))
                    inner()
                }
                Box(Modifier.size(32.dp).plainClick(tr("Close search")) { onChange("") }, contentAlignment = Alignment.Center) {
                    Glyph(Glyphs.close, p.muted, 14.dp)
                }
            }
        }
    )
}

/** Their photo, their initials, or for a business sender the first letter of its name on grey. */
@Composable
private fun SenderSquare(address: String, name: String?, lookup: String?, size: Dp, state: LauncherState, repo: AppRepository) {
    if (lookup != null) {
        PersonThumb(lookup, name ?: address, size, state, repo)
        return
    }
    val p = LocalPalette.current
    val business = !SmsRepository.canReply(address)
    val letter = if (business) address.substringAfter('-').firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#" else "#"
    Box(
        Modifier.size(size).clip(shapeOf(state.rounded)).background(if (business) Color(0xFF3A3A3A) else p.accent),
        contentAlignment = Alignment.Center
    ) {
        BasicText(letter, style = textStyle((size.value * 0.38f).toInt(), FontWeight.Light, Color.White))
    }
}

@Composable
private fun ThreadRow(
    t: SmsThread,
    state: LauncherState,
    repo: AppRepository,
    sms: SmsRepository,
    menuOpen: Boolean,
    onOpen: () -> Unit,
    onHold: () -> Unit,
    onPinTop: () -> Unit,
    onPinStart: () -> Unit,
    onCall: () -> Unit,
    onContact: () -> Unit,
    onCopy: (String) -> Unit
) {
    val p = LocalPalette.current
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val unread = t.unread > 0
    val draft = remember(t.address, menuOpen) { sms.draft(t.address) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .pointerInput(t.id) { detectTapGestures(onTap = { onOpen() }, onLongPress = { onHold() }) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SenderSquare(t.address, t.name, t.lookup, 56.dp, state, repo)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        t.title + if (t.unread > 1) " (${t.unread})" else "",
                        style = textStyle(22, if (unread) FontWeight.Normal else FontWeight.Light, p.fg),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.weight(1f))
                    if (t.pinned) {
                        Glyph(Glyphs.pin, p.muted, 13.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    BasicText(shortWhen(t.date, is24), style = textStyle(13, color = if (unread) p.accentText else p.muted))
                }
                val line = when {
                    draft.isNotBlank() -> tr("Draft: {0}", draft)
                    t.failed -> tr("Not sent: {0}", t.snippet)
                    t.fromMe -> tr("You: {0}", t.snippet)
                    else -> t.snippet
                }
                BasicText(
                    line.replace('\n', ' '),
                    style = textStyle(15, color = if (unread || t.failed) p.accentText else p.muted),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        AnimatedVisibility(menuOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(start = 70.dp, bottom = 8.dp)) {
                SmsCodeOf(t.snippet)?.let { code -> SmsMenuItem(tr("copy code {0}", code)) { onCopy(code) } }
                SmsMenuItem(if (t.pinned) tr("unpin from top") else tr("pin to top"), onPinTop)
                if (t.lookup != null && !state.isOnStart(contactKey(t.lookup, t.title))) SmsMenuItem(tr("pin to Start"), onPinStart)
                if (SmsRepository.canReply(t.address)) SmsMenuItem(tr("call"), onCall)
                if (t.lookup != null) SmsMenuItem(tr("contact card"), onContact)
                else if (SmsRepository.canReply(t.address)) SmsMenuItem(tr("add to contacts"), onContact)
            }
        }
    }
}

private fun SmsCodeOf(body: String): String? = SmsRepository.codeIn(body)

@Composable
private fun SmsMenuItem(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    BasicText(text, style = textStyle(17, color = p.fg), modifier = Modifier.fillMaxWidth().plainClick(onClick = onClick).padding(vertical = 9.dp))
}

// ---------------------------------------------------------------- a conversation

@Composable
private fun ConversationPage(
    c: Convo,
    threads: List<SmsThread>,
    changes: Int,
    state: LauncherState,
    repo: AppRepository,
    sms: SmsRepository,
    actions: LauncherActions,
    onForward: (String) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val key = SmsRepository.numberKey(c.address)
    val threadId = threads.firstOrNull { SmsRepository.numberKey(it.address) == key }?.id
    val messages by produceState<List<SmsItem>?>(null, threadId, changes, state.resumeSignal) {
        value = if (threadId == null) emptyList() else sms.messages(threadId)
    }
    // Opened: what came in so far counts as read here
    LaunchedEffect(threadId, messages) {
        val newest = messages?.lastOrNull { !it.fromMe }?.date ?: return@LaunchedEffect
        if (threadId != null) sms.markSeen(threadId, newest)
    }
    var text by remember { mutableStateOf(c.text.ifEmpty { sms.draft(c.address) }) }
    DisposableEffect(Unit) { onDispose { sms.setDraft(c.address, text) } }
    var error by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val sims = remember(state.resumeSignal) { sms.sims() }
    var simAt by remember(sims) { mutableIntStateOf(sims.indexOfFirst { it.subId == sms.defaultSmsSim() }.coerceAtLeast(0)) }
    val sim: Sim? = sims.getOrNull(simAt)
    val canReply = SmsRepository.canReply(c.address)
    val list = rememberLazyListState()
    // Newest at the bottom, in view: rows = messages + one date line per day + the end spacer
    LaunchedEffect(messages?.size) { messages?.let { if (it.isNotEmpty()) list.scrollToItem(rowCount(it) - 1) } }
    val send: () -> Unit = send@{
        val body = text.trim()
        if (body.isEmpty()) return@send
        if (!sms.canSend()) { sms.allowRestricted(); actions.requestPermission(Manifest.permission.SEND_SMS); return@send }
        error = sms.send(c.address, body, sim?.subId ?: -1)
        com.winlauncher.app.core.Haptics.play(com.winlauncher.app.core.Feel.Pop.takeIf { error == null } ?: com.winlauncher.app.core.Feel.Double, com.winlauncher.app.core.HapticArea.Messaging)
        if (error == null) { text = ""; sms.setDraft(c.address, "") }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(context)

    Box(Modifier.fillMaxSize().imePadding()) {
        MetroPage(
            app = c.name ?: c.address,
            pivots = listOf(tr("conversation")),
            onBack = onBack,
            turnstile = state.animations,
            fill = true,
            headers = false,
            enterDelayMs = 135,
            actions = buildList {
                if (canReply) add(BarAction(Glyphs.send, tr("send")) { send() })
                if (canReply) add(BarAction(Glyphs.phone, tr("call")) { actions.callNumber(c.address) })
                add(BarAction(Glyphs.people, if (c.lookup != null) tr("contact") else tr("add contact")) {
                    if (c.lookup != null) actions.openPerson(Person(c.lookup, c.name ?: c.address)) else actions.startIntent(addContact(c.address))
                })
            }
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val msgs = messages
                if (msgs != null && msgs.isEmpty()) {
                    BasicText(
                        if (sms.canRead()) tr("no messages yet") else tr("allow SMS to see this conversation"),
                        style = textStyle(20, FontWeight.Light, p.muted),
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp)
                    )
                }
                if (msgs != null) LazyColumn(Modifier.fillMaxSize(), state = list) {
                    var lastDay: LocalDate? = null
                    msgs.forEach { m ->
                        val day = dayOf(m.date)
                        if (day != lastDay) {
                            val label = dayLabel(day)
                            item(key = "d:${m.id}") {
                                BasicText(label, style = textStyle(13, color = p.muted), modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp).padding(horizontal = 20.dp))
                            }
                            lastDay = day
                        }
                        item(key = m.id) {
                            Bubble(
                                m, is24, sims, menuOpen = menuFor == m.id,
                                onHold = { menuFor = if (menuFor == m.id) null else m.id },
                                onCopy = { copy(context, it); menuFor = null },
                                onForward = { menuFor = null; onForward(m.body) },
                                onRetry = { menuFor = null; error = sms.send(c.address, m.body, m.subId.takeIf { it >= 0 } ?: (sim?.subId ?: -1)) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(10.dp)) }
                }
            }
            error?.let { BasicText(it, style = textStyle(14, color = p.accentText), modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            if (canReply) {
                ComposeBox(text, sim, sims.size > 1, state.rounded, onSim = { if (sims.isNotEmpty()) simAt = (simAt + 1) % sims.size }) { text = it }
            } else {
                BasicText(
                    tr("this sender can't take replies"),
                    style = textStyle(14, color = p.muted),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
    }
}

private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

private fun rowCount(msgs: List<SmsItem>): Int {
    var days = 0
    var last: LocalDate? = null
    msgs.forEach { m -> val d = dayOf(m.date); if (d != last) { days++; last = d } }
    return msgs.size + days + 1
}

private fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when {
        day == today -> tr("today")
        day == today.minusDays(1) -> tr("yesterday")
        ChronoUnit.DAYS.between(day, today) < 7 -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()).lowercase(Locale.getDefault())
        else -> SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
    }
}

/** Links and phone numbers in a message, tappable. */
private fun linked(body: String, ink: Color): AnnotatedString {
    data class Hit(val start: Int, val end: Int, val url: String)
    val hits = ArrayList<Hit>()
    val web = Patterns.WEB_URL.matcher(body)
    while (web.find()) {
        val s = web.group()
        // A bare word with a dot ("a/c.") is no link: want a scheme, "www." or a path
        if (!s.contains("://") && !s.startsWith("www.", true) && !s.contains('/')) continue
        hits.add(Hit(web.start(), web.end(), if (s.contains("://")) s else "https://$s"))
    }
    val phone = Patterns.PHONE.matcher(body)
    while (phone.find()) {
        val s = phone.group()
        if (s.count(Char::isDigit) < 10) continue
        if (hits.any { phone.start() < it.end && phone.end() > it.start }) continue
        hits.add(Hit(phone.start(), phone.end(), "tel:" + s.filter { it.isDigit() || it == '+' }))
    }
    if (hits.isEmpty()) return AnnotatedString(body)
    hits.sortBy { it.start }
    val style = TextLinkStyles(SpanStyle(color = ink, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        var at = 0
        hits.forEach { h ->
            if (h.start < at) return@forEach
            append(body.substring(at, h.start))
            withLink(LinkAnnotation.Url(h.url, style)) { append(body.substring(h.start, h.end)) }
            at = h.end
        }
        append(body.substring(at))
    }
}

/** A Windows Phone speech block: theirs in the accent with its corner at the top left, yours darker with it at the bottom right. */
@Composable
private fun Bubble(
    m: SmsItem,
    is24: Boolean,
    sims: List<Sim>,
    menuOpen: Boolean,
    onHold: () -> Unit,
    onCopy: (String) -> Unit,
    onForward: () -> Unit,
    onRetry: () -> Unit
) {
    val p = LocalPalette.current
    val fill = if (m.fromMe) darker(p.accent) else p.accent
    val time = SimpleDateFormat(if (is24) "H:mm" else "h:mm a", Locale.getDefault()).format(Date(m.date))
    val status = when {
        m.failed -> tr("not sent · hold to send again")
        m.pending -> "sending..."
        else -> null
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp), horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start) {
        if (!m.fromMe) Box(Modifier.size(14.dp).background(fill, CornerTop))
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .background(fill)
                .pointerInput(m.id) { detectTapGestures(onLongPress = { onHold() }) }
                .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 7.dp)
        ) {
            BasicText(linked(m.body, Color.White), style = textStyle(17, color = Color.White))
            Spacer(Modifier.height(4.dp))
            BasicText(status ?: time, style = textStyle(12, color = Color.White.copy(alpha = 0.78f)))
        }
        if (m.fromMe) Box(Modifier.size(14.dp).background(fill, CornerBottom))
        AnimatedVisibility(menuOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            var details by remember { mutableStateOf(false) }
            Column(Modifier.widthIn(max = 300.dp).padding(top = 4.dp)) {
                SmsCodeOf(m.body)?.let { code -> SmsMenuItem(tr("copy code {0}", code)) { onCopy(code) } }
                SmsMenuItem(tr("copy")) { onCopy(m.body) }
                SmsMenuItem(tr("forward"), onForward)
                if (m.failed) SmsMenuItem(tr("send again"), onRetry)
                SmsMenuItem(if (details) tr("details:") else tr("details")) { details = !details }
                if (details) {
                    val full = SimpleDateFormat(if (is24) "d MMM yyyy, H:mm" else "d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(m.date))
                    val simName = sims.firstOrNull { it.subId == m.subId }?.let { "SIM ${it.slot}" + if (it.name.isNotBlank()) " · ${it.name}" else "" }
                    BasicText(
                        listOfNotNull(
                            (if (m.fromMe) tr("to ") else tr("from ")) + m.address,
                            full,
                            simName,
                            when { m.failed -> tr("not sent"); m.pending -> tr("sending"); m.fromMe -> tr("sent"); else -> tr("received") },
                            tr("{0} characters", m.body.length)
                        ).joinToString("\n"),
                        style = textStyle(14, color = p.muted),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        }
    }
}

private val CornerTop = GenericShape { size, _ -> moveTo(0f, 0f); lineTo(0f, size.height); lineTo(size.width, size.height); close() }
private val CornerBottom = GenericShape { size, _ -> moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); close() }

private fun darker(c: Color) = Color(red = c.red * 0.62f, green = c.green * 0.62f, blue = c.blue * 0.62f, alpha = 1f)

/** The typing box, with the SIM it sends from over it and, once something is typed, what is left of the SMS. */
@Composable
private fun ComposeBox(text: String, sim: Sim?, canSwitch: Boolean, rounded: Boolean, onSim: () -> Unit, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val simText = sim?.let { "SIM ${it.slot}" + if (it.name.isNotBlank()) " · ${it.name}" else "" }
            if (simText != null) {
                BasicText(
                    simText + if (canSwitch) "  ⇄" else "",
                    style = textStyle(13, FontWeight.SemiBold, if (canSwitch) p.accentText else p.muted),
                    modifier = if (canSwitch) Modifier.plainClick(tr("Switch SIM"), onSim).padding(vertical = 4.dp) else Modifier
                )
            }
            Spacer(Modifier.weight(1f))
            if (text.isNotEmpty()) {
                val len = runCatching { android.telephony.SmsMessage.calculateLength(text, false) }.getOrNull()
                if (len != null) BasicText(tr("{0} left · {1} SMS", len[2], len[0]), style = textStyle(13, color = p.muted))
            }
        }
        BasicTextField(
            value = text,
            onValueChange = onChange,
            textStyle = textStyle(17, color = Color.Black),
            cursorBrush = SolidColor(p.accent),
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 46.dp).inputBox(rounded, p.dark).padding(horizontal = 10.dp, vertical = 11.dp)
                ) {
                    if (text.isEmpty()) BasicText(tr("type a message"), style = textStyle(17, color = Color(0xFF777777)))
                    inner()
                }
            }
        )
    }
}

// ---------------------------------------------------------------- a new message

@Composable
private fun NewMessagePage(state: LauncherState, people: List<PhoneContact>, onBack: () -> Unit, onPick: (String, String?, String?) -> Unit) {
    val p = LocalPalette.current
    var to by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val q = to.trim()
    val digits = q.filter(Char::isDigit)
    val isNumber = q.isNotEmpty() && q.all { it.isDigit() || it == '+' || it == ' ' || it == '-' } && digits.length >= 3
    val matches = remember(q, people) {
        if (q.isEmpty()) emptyList()
        else people.flatMap { c -> c.numbers.map { n -> Triple(c, n.first, n.second) } }.filter { (c, _, number) ->
            c.name.contains(q, true) || (digits.length >= 3 && number.filter(Char::isDigit).contains(digits))
        }.take(40)
    }
    Box(Modifier.fillMaxSize().imePadding()) {
        MetroPage(
            app = tr("new message"),
            pivots = listOf(tr("new message")),
            onBack = onBack,
            turnstile = state.animations,
            fill = true,
            headers = false,
            enterDelayMs = 135
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(tr("to:"), style = textStyle(20, FontWeight.Light, p.fg))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = to,
                    onValueChange = { to = it },
                    singleLine = true,
                    textStyle = textStyle(17, color = Color.Black),
                    cursorBrush = SolidColor(p.accent),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().height(44.dp).inputBox(state.rounded, p.dark).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                            if (to.isEmpty()) BasicText(tr("name or number"), style = textStyle(17, color = Color(0xFF777777)))
                            inner()
                        }
                    }
                )
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (isNumber) item {
                    PickRow(null, q, tr("send to this number"), state) { onPick(q, null, null) }
                }
                items(matches, key = { (c, _, n) -> c.lookup + n }) { (c, label, number) ->
                    PickRow(c, c.name, listOf(label.ifBlank { tr("mobile") }, number).joinToString(" · "), state) { onPick(number, c.name, c.lookup) }
                }
                if (q.isEmpty()) item {
                    BasicText(tr("type a name or a number"), style = textStyle(18, FontWeight.Light, p.muted), modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun PickRow(c: PhoneContact?, title: String, sub: String, state: LauncherState, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().plainClick(title, onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(shapeOf(state.rounded)).background(p.accent), contentAlignment = Alignment.Center) {
            BasicText(if (c != null) initialsOf(c.name) else "#", style = textStyle(18, FontWeight.Light, Color.White))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            BasicText(title, style = textStyle(20, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(sub, style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
