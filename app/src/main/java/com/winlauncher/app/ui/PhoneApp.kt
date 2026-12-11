package com.winlauncher.app.ui

import android.Manifest
import android.provider.CallLog
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.winlauncher.app.data.LauncherState

/**
 * The launcher's own phone app (the dialer's tile opens it): a keypad and the recent calls.
 * Calls go through the phone's own call screen; nothing here runs once the page is closed.
 */
@Composable
fun PhoneApp(state: LauncherState, repo: AppRepository, actions: LauncherActions, onClose: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    // Read once per opening (and again after a permission answer): no listener left running
    val calls by produceState<List<CallEntry>?>(null, state.resumeSignal) { value = repo.recentCalls() }
    MetroPage(app = "phone", pivots = listOf("keypad", "history"), onBack = onClose, turnstile = state.animations, fill = true) { page ->
        if (page == 0) {
            Keypad(
                typed = typed,
                match = calls.orEmpty().firstOrNull { typed.length >= 3 && it.number.filter(Char::isDigit).contains(typed.filter(Char::isDigit)) },
                onType = { typed = it },
                onCall = { actions.callNumber(typed) }
            )
        } else {
            History(calls, repo.hasCallLogPermission(), onAsk = { actions.requestPermission(Manifest.permission.READ_CALL_LOG) }) { actions.callNumber(it.number) }
        }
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
                        style = textStyle(18, color = p.accent),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.plainClick("Use ${m.name ?: m.number}") { onType(m.number) }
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
                    PadKey("+", "", keyH, "Plus, for a country code") { add("+") }
                    PadKey("", "", keyH, "Call", call = true, onClick = onCall)
                    PadKey("⌫", "", keyH, "Delete") { onType(typed.dropLast(1)) }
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
private fun RowScope.PadKey(label: String, letters: String, height: Dp, description: String, call: Boolean = false, onClick: () -> Unit) {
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
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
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

@Composable
private fun ColumnScope.History(calls: List<CallEntry>?, allowed: Boolean, onAsk: () -> Unit, onCall: (CallEntry) -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
        when {
            !allowed -> ActionRow("Allow call history", "Your recent calls show here. Tap one to call back.", onAsk)
            calls == null -> Unit
            calls.isEmpty() -> BasicText("No calls yet", style = textStyle(20, FontWeight.Light, p.muted))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(calls) { c ->
                    val missed = c.type == CallLog.Calls.MISSED_TYPE || c.type == CallLog.Calls.REJECTED_TYPE
                    val kind = when (c.type) {
                        CallLog.Calls.OUTGOING_TYPE -> "outgoing"
                        CallLog.Calls.MISSED_TYPE -> "missed"
                        CallLog.Calls.REJECTED_TYPE -> "declined"
                        CallLog.Calls.BLOCKED_TYPE -> "blocked"
                        CallLog.Calls.VOICEMAIL_TYPE -> "voicemail"
                        else -> "incoming"
                    }
                    val ago = DateUtils.getRelativeTimeSpanString(c.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
                    Column(
                        Modifier.fillMaxWidth().plainClick("Call ${c.name ?: c.number}") { onCall(c) }.padding(vertical = 8.dp)
                    ) {
                        BasicText(c.name ?: c.number, style = textStyle(24, FontWeight.Light, if (missed) p.accent else p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(
                            listOfNotNull(kind, if (c.name != null) c.number else null, ago.toString()).joinToString(" · "),
                            style = textStyle(14, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
