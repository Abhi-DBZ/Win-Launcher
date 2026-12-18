package com.winlauncher.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.winlauncher.app.core.Calc
import com.winlauncher.app.core.MINUS
import com.winlauncher.app.core.Units
import com.winlauncher.app.data.LauncherState
import com.winlauncher.app.core.tr

/** The sum being typed, shared by the standard and scientific pivots. */
private class CalcModel {
    var expr by mutableStateOf("")
    /** After "=": the sum just worked out (or why it could not be), shown small above the answer. */
    var done by mutableStateOf("")
    var degrees by mutableStateOf(true)

    /** The answer so far, in grey, once the sum has an operation in it. */
    val preview: String
        get() {
            val s = expr
            if (s.length < 2 || s.drop(1).none { it in "+$MINUS×÷^%!(√sctlπe" }) return ""
            return Calc.tryEval(s, degrees)?.let { Calc.format(it) }?.let { "= $it" } ?: ""
        }

    fun press(key: String) {
        val s = expr
        when (key) {
            "C" -> { expr = ""; done = "" }
            "back" -> {
                val f = FUNCTIONS.firstOrNull { s.endsWith(it) }
                expr = s.dropLast(f?.length ?: 1)
                done = ""
            }
            "=" -> {
                if (s.isEmpty()) return
                val v = Calc.tryEval(s, degrees)
                val text = v?.let { Calc.format(it) }
                when {
                    v == null -> done = tr("Not a valid sum")
                    text == null -> { done = tr("Can’t divide by zero"); expr = "" }
                    else -> { done = "$s ="; expr = text }
                }
            }
            "deg" -> degrees = !degrees
            "±" -> {
                expr = if (s.startsWith("$MINUS(") && s.endsWith(")")) s.substring(2, s.length - 1)
                else if (s.isEmpty()) MINUS.toString() else "$MINUS($s)"
                done = ""
            }
            else -> {
                // A number right after "=" starts a new sum; an operation carries on from the answer
                val startsNew = done.isNotEmpty() && (key[0].isDigit() || key[0] in ".(πe√" || key in setOf("sin", "cos", "tan", "ln", "log"))
                val add = when (key) {
                    "x²" -> "^2"
                    "xʸ" -> "^"
                    "1/x" -> "^(${MINUS}1)"
                    "sin", "cos", "tan", "ln", "log" -> "$key("
                    "√" -> "√("
                    else -> key
                }
                expr = (if (startsNew) "" else s) + add
                done = ""
            }
        }
    }

    companion object {
        val FUNCTIONS = listOf("sin(", "cos(", "tan(", "ln(", "log(", "√(")
    }
}

/** The converter's choices and the number being typed. */
private class ConvModel {
    var kind by mutableIntStateOf(0)
    var from by mutableIntStateOf(2)
    var to by mutableIntStateOf(5)
    var value by mutableStateOf("1")
    /** The full-screen list open: "kind", "from" or "to". */
    var picking by mutableStateOf<String?>(null)

    val result: String
        get() {
            val n = value.replace(MINUS, '-').toDoubleOrNull() ?: 0.0
            return Calc.format(Units.convert(kind, from, to, n)) ?: ""
        }

    fun press(key: String) {
        val v = value
        when (key) {
            "back" -> value = if (v.length > 1 && v != "${MINUS}0") v.dropLast(1).let { if (it == MINUS.toString()) "0" else it } else "0"
            "C" -> value = "0"
            "±" -> value = if (v.startsWith(MINUS)) v.drop(1) else if (v == "0") v else "$MINUS$v"
            "swap" -> { val f = from; from = to; to = f }
            "." -> if ('.' !in v) value = "$v."
            else -> if (v.count { it.isDigit() } < 15) value = if (v == "0") key else if (v == "${MINUS}0") "$MINUS$key" else v + key
        }
    }
}

/**
 * The calculator small app: standard, scientific and converter pivots, Windows Phone style. Keys
 * light up in the accent colour while pressed.
 */
@Composable
fun CalculatorApp(state: LauncherState, onClose: () -> Unit) {
    val calc = remember { CalcModel() }
    val conv = remember { ConvModel() }
    Box(Modifier.fillMaxSize()) {
        MetroPage(app = tr("calculator"), pivots = listOf(tr("standard"), tr("scientific"), tr("converter")), onBack = onClose, turnstile = state.animations, fill = true) { page ->
            when (page) {
                0 -> CalcPad(calc, scientific = false)
                1 -> CalcPad(calc, scientific = true)
                else -> ConverterPad(conv, state.rounded)
            }
        }
        // Choosing what to convert, or a unit: a list page of its own, as Windows Phone list pickers do
        conv.picking?.let { what ->
            val kind = Units.kinds[conv.kind]
            val names = if (what == "kind") Units.kinds.map { tr(it.name) } else kind.units.map { tr(it.name) }
            val chosen = when (what) { "kind" -> conv.kind; "from" -> conv.from; else -> conv.to }
            MetroPage(app = tr("calculator"), pivots = listOf(if (what == "kind") tr("convert") else tr("units")), onBack = { conv.picking = null }, turnstile = state.animations) {
                val p = LocalPalette.current
                names.forEachIndexed { i, name ->
                    BasicText(
                        name,
                        style = textStyle(26, FontWeight.Light, if (i == chosen) p.accentText else p.fg),
                        modifier = Modifier.fillMaxWidth().plainClick(name) {
                            when (what) {
                                "kind" -> if (i != conv.kind) {
                                    conv.kind = i; conv.from = 0; conv.to = if (Units.kinds[i].units.size > 1) 1 else 0
                                }
                                "from" -> conv.from = i
                                else -> conv.to = i
                            }
                            conv.picking = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CalcPad(m: CalcModel, scientific: Boolean) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // Keys share about 60% of the page; the answer gets the rest
        val rows = if (scientific) 5 + 3 * 0.75f else 5f
        val keyH = min(((maxHeight * 0.62f) - 4.dp * 8) / rows, if (scientific) 66.dp else 84.dp)
        val fnH = keyH * 0.75f
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                horizontalAlignment = Alignment.End
            ) {
                val small = m.done.ifEmpty { m.preview }
                BasicText(small, style = textStyle(20, color = p.muted).copy(textAlign = TextAlign.End), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val big = m.expr.ifEmpty { "0" }
                val size = when {
                    big.length <= 9 -> 64
                    big.length <= 13 -> 48
                    big.length <= 18 -> 36
                    else -> 28
                }
                BasicText(big, style = textStyle(size, FontWeight.Light, p.fg).copy(textAlign = TextAlign.End), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (scientific) {
                    val deg = if (m.degrees) "deg" else "rad"
                    KeyRow(fnH, listOf(
                        K(deg, if (m.degrees) tr("Angles in degrees, tap for radians") else tr("Angles in radians, tap for degrees"), KeyKind.Fn, "deg"),
                        K("sin", tr("Sine"), KeyKind.Fn), K("cos", tr("Cosine"), KeyKind.Fn), K("tan", tr("Tangent"), KeyKind.Fn), K("π", tr("Pi"), KeyKind.Fn)
                    ), m::press)
                    KeyRow(fnH, listOf(
                        K("ln", tr("Natural log"), KeyKind.Fn), K("log", tr("Log base 10"), KeyKind.Fn), K("√", tr("Square root"), KeyKind.Fn),
                        K("x²", tr("Squared"), KeyKind.Fn), K("xʸ", tr("To the power of"), KeyKind.Fn)
                    ), m::press)
                    KeyRow(fnH, listOf(
                        K("(", tr("Open bracket"), KeyKind.Fn), K(")", tr("Close bracket"), KeyKind.Fn), K("1/x", tr("One over"), KeyKind.Fn),
                        K("!", tr("Factorial"), KeyKind.Fn), K("e", "e", KeyKind.Fn)
                    ), m::press)
                }
                KeyRow(keyH, listOf(K("C", tr("Clear the sum"), KeyKind.Op), K("⌫", tr("Delete"), KeyKind.Op, "back"), K("%", tr("Percent"), KeyKind.Op), K("÷", tr("Divide"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("7"), K("8"), K("9"), K("×", tr("Times"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("4"), K("5"), K("6"), K(MINUS.toString(), tr("Minus"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("1"), K("2"), K("3"), K("+", tr("Plus"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("±", tr("Plus or minus"), KeyKind.Op), K("0"), K(".", tr("Point")), K("=", tr("Equals"), KeyKind.Equals)), m::press)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ColumnScope.ConverterPad(m: ConvModel, rounded: Boolean) {
    val p = LocalPalette.current
    val kind = Units.kinds[m.kind]
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val keyH = min(((maxHeight * 0.45f) - 4.dp * 3) / 4, 72.dp)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ListPicker(tr(kind.name), tr("What to convert: {0}", tr(kind.name)), rounded) { m.picking = "kind" }
                Spacer(Modifier.height(8.dp))
                BasicText(tr("from"), style = textStyle(14, color = p.muted))
                BasicText(m.value, style = textStyle(if (m.value.length <= 10) 44 else 32, FontWeight.Light, p.accentText), maxLines = 1, overflow = TextOverflow.Ellipsis)
                ListPicker(tr(kind.units[m.from].name), tr("From unit: {0}", tr(kind.units[m.from].name)), rounded) { m.picking = "from" }
                Spacer(Modifier.height(10.dp))
                BasicText(tr("to"), style = textStyle(14, color = p.muted))
                val out = m.result
                BasicText(out, style = textStyle(if (out.length <= 10) 44 else 32, FontWeight.Light, p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                ListPicker(tr(kind.units[m.to].name), tr("To unit: {0}", tr(kind.units[m.to].name)), rounded) { m.picking = "to" }
            }
            Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyRow(keyH, listOf(K("7"), K("8"), K("9"), K("⌫", tr("Delete"), KeyKind.Op, "back")), m::press)
                KeyRow(keyH, listOf(K("4"), K("5"), K("6"), K("C", tr("Clear the sum"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("1"), K("2"), K("3"), K("±", tr("Plus or minus"), KeyKind.Op)), m::press)
                KeyRow(keyH, listOf(K("0", span = 2f), K(".", tr("Point")), K("⇅", tr("Swap the units"), KeyKind.Equals, "swap")), m::press)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** A Windows Phone list picker: the choice in an outlined box with a little arrow; tap for the list. */
@Composable
private fun ListPicker(text: String, description: String, rounded: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .border(2.dp, p.muted, shapeOf(rounded, 4))
            .plainClick(description, onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(text, style = textStyle(18, color = p.fg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Glyph(Glyphs.down, p.fg, 16.dp)
    }
}

private enum class KeyKind { Num, Op, Fn, Equals }

/** How strong a key press feels, on top of the user's level for phone and calculator keys. */
internal const val KEY_HAPTIC = 1.3f

/** One key: what it shows, what TalkBack says, its look, what it sends (if not its label) and its width. */
private data class K(val label: String, val description: String = label, val kind: KeyKind = KeyKind.Num, val send: String = label, val span: Float = 1f)

@Composable
private fun KeyRow(height: Dp, keys: List<K>, onPress: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { k ->
            // Delete keeps going while held; each repeat gets a lighter tick than the touch.
            Key(k, height, repeat = k.send == "back") { first ->
                com.winlauncher.app.core.Haptics.play(
                    if (first) com.winlauncher.app.core.Feel.Click else com.winlauncher.app.core.Feel.Tick,
                    com.winlauncher.app.core.HapticArea.Keys, scale = if (first) KEY_HAPTIC else 0.6f
                )
                onPress(k.send)
            }
        }
    }
}

@Composable
private fun RowScope.Key(k: K, height: Dp, repeat: Boolean = false, onClick: (first: Boolean) -> Unit) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val base = when (k.kind) {
        KeyKind.Equals -> p.accent
        KeyKind.Num -> if (p.dark) Color(0xFF2A2A2A) else Color(0xFFE2E2E2)
        else -> if (p.dark) Color(0xFF171717) else Color(0xFFCCCCCC)
    }
    val ink = if (k.kind == KeyKind.Equals || pressed || p.dark) Color.White else Color.Black
    Box(
        Modifier
            .weight(k.span)
            .height(height)
            .background(if (pressed) p.accent else base)
            .semantics { contentDescription = k.description }
            .then(
                if (repeat) Modifier.holdRepeat(source, onClick)
                else Modifier.clickable(interactionSource = source, indication = null, role = Role.Button) { onClick(true) }
            ),
        contentAlignment = Alignment.Center
    ) {
        val size = when (k.kind) { KeyKind.Num -> 28; KeyKind.Fn -> 17; else -> 24 }
        BasicText(k.label, style = textStyle(size, if (k.kind == KeyKind.Num) FontWeight.Light else FontWeight.Normal, ink))
    }
}
