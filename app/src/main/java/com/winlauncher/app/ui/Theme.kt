package com.winlauncher.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlauncher.app.R
import com.winlauncher.app.data.Background

/** Selawik: Microsoft's open-licensed (OFL 1.1) stand-in for Segoe UI. */
val Selawik = FontFamily(
    Font(R.font.selawik_light, FontWeight.Light),
    Font(R.font.selawik_semilight, FontWeight(350)),
    Font(R.font.selawik_regular, FontWeight.Normal),
    Font(R.font.selawik_semibold, FontWeight.SemiBold)
)
val SemiLight = FontWeight(350)

@Immutable
data class Palette(
    val bg: Color,
    val fg: Color,
    val muted: Color,
    val outline: Color,
    val accent: Color,
    val dark: Boolean,
    /** The accent for text: lifted toward the text colour only when the accent is too dark (or light) to read on the page. */
    val accentText: Color = readable(accent, bg, fg)
)

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** [c] unchanged when it already reads at 4.5:1 on [bg]; otherwise mixed toward [fg] just enough to. */
fun readable(c: Color, bg: Color, fg: Color): Color {
    if (contrast(c, bg) >= 4.5f) return c
    var t = 0f
    var x = c
    while (t < 1f && contrast(x, bg) < 4.5f) { t += 0.05f; x = lerp(c, fg, t.coerceAtMost(1f)) }
    return x
}

/** The look actually drawn: System turns into Dark or Light by the phone's setting. */
fun Background.resolved(systemDark: Boolean): Background =
    if (this == Background.System) (if (systemDark) Background.Dark else Background.Light) else this

fun paletteOf(background: Background, accent: Int): Palette {
    val dark = background != Background.Light && background != Background.System
    return Palette(
        bg = if (dark) Color.Black else Color.White,
        fg = if (dark) Color.White else Color(0xFF111111),
        muted = if (dark) Color(0xFFA6A6A6) else Color(0xFF595959),
        outline = if (dark) Color(0xFF5A5A5A) else Color(0xFFC4C4C4),
        accent = Color(accent),
        dark = dark
    )
}

val LocalPalette = staticCompositionLocalOf { paletteOf(Background.Dark, 0xFF0050EF.toInt()) }

/** Size of the whole window in px, for the Photo background. */
val LocalScreenSize = compositionLocalOf { IntSize.Zero }

/** Makes (or returns) the view of a widget tile by its widget id; null where widgets are not hosted. */
val LocalWidgetHost = staticCompositionLocalOf<((Int) -> android.view.View?)?> { null }

fun textStyle(size: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontFamily = Selawik, fontSize = size.sp, fontWeight = weight, color = color)

/** Accent colours: the 20 of the classic tile palette, then 20 more. */
val Accents: List<Pair<String, Int>> = listOf(
    "Lime" to 0xFFA4C400, "Green" to 0xFF60A917, "Emerald" to 0xFF008A00, "Teal" to 0xFF00ABA9,
    "Cyan" to 0xFF1BA1E2, "Cobalt" to 0xFF0050EF, "Indigo" to 0xFF6A00FF, "Violet" to 0xFFAA00FF,
    "Pink" to 0xFFF472D0, "Magenta" to 0xFFD80073, "Crimson" to 0xFFA20025, "Red" to 0xFFE51400,
    "Orange" to 0xFFFA6800, "Amber" to 0xFFF0A30A, "Yellow" to 0xFFE3C800, "Brown" to 0xFF825A2C,
    "Olive" to 0xFF6D8764, "Steel" to 0xFF647687, "Mauve" to 0xFF76608A, "Taupe" to 0xFF87794E,
    // More of our own, all dark enough for white text
    "Navy" to 0xFF203A8F, "Royal" to 0xFF2D5BD8, "Sky" to 0xFF2E8FD0, "Ocean" to 0xFF00708A,
    "Aqua" to 0xFF0099A8, "Mint" to 0xFF00A06A, "Jade" to 0xFF0B8457, "Forest" to 0xFF2D6A31,
    "Moss" to 0xFF5C7A1F, "Gold" to 0xFFB8930A, "Mustard" to 0xFFA87C00, "Coral" to 0xFFF0544C,
    "Salmon" to 0xFFD9606A, "Rose" to 0xFFD0115A, "Raspberry" to 0xFFA8005A, "Plum" to 0xFF8E2C7D,
    "Grape" to 0xFF5B2A86, "Lavender" to 0xFF7E62C8, "Slate" to 0xFF4A5A6A, "Graphite" to 0xFF3B3B3B
).map { it.first to it.second.toInt() }

/** Thin line icons drawn from SVG path data, so the look stays the same on every phone. */
object Glyphs {
    private fun line(d: String, stroke: Float = 1.6f) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(d),
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = stroke,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()

    val arrowCircle = line("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M8 12h8 M13 8l4 4-4 4", 1.3f)
    val back = line("M15 5l-7 7 7 7", 1.8f)
    val search = line("M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M16 16l5 5", 1.8f)
    val palette = line("M12 3a9 9 0 1 0 0 18c1.1 0 2-.9 2-2 0-1.2-1-1.8 0-3h3a4 4 0 0 0 4-4c0-5-4-9-9-9z M7.5 11h.01 M10 7h.01 M14.5 7h.01")
    val close = line("M6 6l12 12 M18 6 6 18", 2.2f)
    val resize = line("M4 14v6h6 M20 10V4h-6 M4 20l7-7 M20 4l-7 7", 2.2f)
    val clock = line("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M12 7v5l3 2")
    val battery = line("M3 8h15v8H3z M21 11v2 M6 11v2 M9 11v2")
    val bolt = line("M13 3 5 14h6l-1 7 8-11h-6z")
    val pencil = line("M4 20h4L19 9l-4-4L4 16z M13.5 6.5l4 4", 2f)
    val sun = line("M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0 M12 2v2 M12 20v2 M4.9 4.9l1.4 1.4 M17.7 17.7l1.4 1.4 M2 12h2 M20 12h2 M4.9 19.1l1.4-1.4 M17.7 6.3l1.4-1.4")
    val cloud = line("M7 18a4 4 0 0 1-.5-8A5.5 5.5 0 0 1 17 9.5a4.25 4.25 0 0 1 0 8.5z")
    val rain = line("M7 15a4 4 0 0 1-.5-8A5.5 5.5 0 0 1 17 6.5a4.25 4.25 0 0 1 0 8.5z M8 18l-1 3 M12 18l-1 3 M16 18l-1 3")
    val steps = line("M8 3c-2 0-3 3-3 6s1 4 3 4 3-1 3-4-1-6-3-6z M16 9c-2 0-3 3-3 6s1 4 3 4 3-1 3-4-1-6-3-6z")
    val photo = line("M3 5h18v14H3z M3 16l5-5 4 4 3-3 6 6 M15 9h.01")
    val storage = line("M4 6a8 3 0 1 0 16 0a8 3 0 1 0-16 0 M4 6v12a8 3 0 0 0 16 0V6 M4 12a8 3 0 0 0 16 0")
    val folder = line("M3 6h6l2 2h10v11H3z")
    val people = line("M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7 M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6 M16 4.5a3 3 0 0 1 0 6 M18 14c2.2 0.6 3.5 2.6 3.5 5")
    val lock = line("M6 11h12v9H6z M8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    /** A cog with eight square teeth, like the Windows Phone settings icon. */
    val gear = line("M19.37 10.16 L22.07 10.40 L22.07 13.60 L19.37 13.84 L18.51 15.91 L20.25 18.00 L18.00 20.25 L15.91 18.51 L13.84 19.37 L13.60 22.07 L10.40 22.07 L10.16 19.37 L8.09 18.51 L6.00 20.25 L3.75 18.00 L5.49 15.91 L4.63 13.84 L1.93 13.60 L1.93 10.40 L4.63 10.16 L5.49 8.09 L3.75 6.00 L6.00 3.75 L8.09 5.49 L10.16 4.63 L10.40 1.93 L13.60 1.93 L13.84 4.63 L15.91 5.49 L18.00 3.75 L20.25 6.00 L18.51 8.09Z M8.4 12a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0-7.2 0", 1.6f)
    val refresh = line("M20 11a8 8 0 1 0-2.3 5.7 M20 4v7h-7", 1.8f)
    val plus = line("M12 5v14 M5 12h14", 1.8f)
    val calendar = line("M4 6h16v14H4z M4 10h16 M8 3v4 M16 3v4")
    val open = line("M14 4h6v6 M20 4l-9 9 M18 14v6H4V6h6", 1.8f)
    val download = line("M12 4v11 M7 10l5 5 5-5 M5 20h14", 1.8f)
    val moon = line("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val goal = line("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M7 12a5 5 0 1 0 10 0a5 5 0 1 0-10 0 M11 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0")
    val left = line("M15 5l-7 7 7 7", 1.8f)
    val play = line("M8 5v14l11-7z", 1.8f)
    val pause = line("M8 5v14 M16 5v14", 2.4f)
    val next = line("M6 5v14l9-7z M18 5v14", 1.8f)
    val prev = line("M18 5v14l-9-7z M6 5v14", 1.8f)
    /** A slim microphone: capsule, cradle and stand. */
    val mic = line("M9.5 5.5a2.5 2.5 0 0 1 5 0v6a2.5 2.5 0 0 1-5 0z M6 11.5a6 6 0 0 0 12 0 M12 17.5v3.5", 1.5f)
    /** A ticked box over an empty one: select several. */
    val select = line("M3.5 3.5h10v10h-10z M6 8.5l2.2 2.2 3.6-4 M13.5 10.5h7v10h-10v-7", 1.5f)
    val right = line("M9 5l7 7-7 7", 1.8f)
    val music = line("M9 18V5l11-2v13 M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M14 16a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val bell = line("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4z M10 20a2 2 0 0 0 4 0")
    val note = line("M5 3h10l4 4v14H5z M15 3v4h4 M8 11h8 M8 15h8 M8 19h5")
    val toggles = line("M4 7h4 M12 7h8 M4 17h10 M18 17h2 M8 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0 M14 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    val torch = line("M7 3h10v4l-2 4v10H9V11L7 7z M7 7h10 M12 13v3")
    val wifi = line("M2 9a15 15 0 0 1 20 0 M5 12.5a10 10 0 0 1 14 0 M8.5 16a5 5 0 0 1 7 0 M12 19.5h.01", 1.8f)
    val bluetooth = line("M7 7l10 10-5 4V3l5 4L7 17")
    val plane = line("M12 2c1 0 1.5 1 1.5 2v5l8 5v2l-8-2.5V18l2.5 2v1.5L12 20.5l-3.5 1V20l2.5-2v-4.5L3 16v-2l8-5V4c0-1 .5-2 1-2z")
    val location = line("M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11z M9.5 10a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0")
    val rotate = line("M4 12a8 8 0 0 1 14-5.3 M18 3v4h-4 M20 12a8 8 0 0 1-14 5.3 M6 21v-4h4")
    val volume = line("M4 9h4l5-4v14l-5-4H4z M16 9a4 4 0 0 1 0 6 M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val statusBar = line("M6 2h12v20H6z M6 6.5h12 M8.5 4.3h2 M14 4.3h1.5")
    val signal = line("M5 19v-3 M10 19v-7 M15 19V9 M20 19V5", 2f)
    val globe = line("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0 M3 12h18 M12 3c2.5 2.5 3.8 5.5 3.8 9s-1.3 6.5-3.8 9 M12 3c-2.5 2.5-3.8 5.5-3.8 9s1.3 6.5 3.8 9")
    val timer = line("M7 3h10 M7 21h10 M8 3c0 5 8 5 8 9s-8 4-8 9 M16 3c0 5-8 5-8 9s8 4 8 9")
    val stopwatch = line("M5 13a7 7 0 1 0 14 0a7 7 0 1 0-14 0 M12 13V9.5 M10 2h4 M12 2v4 M18 6l1.5-1.5")
    val trash = line("M4 7h16 M10 11v6 M14 11v6 M6 7l1 13h10l1-13 M9 7V4h6v3")
    /** A game controller: d-pad on the left, two buttons on the right. */
    val gamepad = line("M7.5 7h9a4.5 4.5 0 0 1 4.4 3.6l1 5a2.7 2.7 0 0 1-4.8 2.1L15 15H9l-2.1 2.7a2.7 2.7 0 0 1-4.8-2.1l1-5A4.5 4.5 0 0 1 7.5 7z M7.5 9.5v3.5 M5.75 11.25h3.5 M15.5 10.5h.01 M17.5 12.5h.01", 1.6f)
    val pin = line("M9 3h6l-1 6 3 3H7l3-3z M12 12v9")
    val check = line("M5 12.5l4.5 4.5L19 7.5", 2.2f)
    val chip = line("M7 7h10v10H7z M10 3v4 M14 3v4 M10 17v4 M14 17v4 M3 10h4 M3 14h4 M17 10h4 M17 14h4")
    /** Solid shapes, for the media buttons inside Windows Phone rings. */
    private fun solid(d: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
    ).addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White)).build()
    val playSolid = solid("M7 4.5l13 7.5-13 7.5z")
    val pauseSolid = solid("M6 5h4v14H6z M14 5h4v14h-4z")
    val nextSolid = solid("M16.5 5H19v14h-2.5z M5 5l10 7-10 7z")
    val prevSolid = solid("M5 5h2.5v14H5z M19 5L9 12l10 7z")
    val calculator = line("M6 3h12v18H6z M9 7h6 M9 11h.01 M12 11h.01 M15 11h.01 M9 14.5h.01 M12 14.5h.01 M15 14.5h.01 M9 18h.01 M12 18h.01 M15 18h.01")
    val down = line("M6 9l6 6 6-6", 1.8f)
    val keypad = line("M6 5h.01 M12 5h.01 M18 5h.01 M6 10h.01 M12 10h.01 M18 10h.01 M6 15h.01 M12 15h.01 M18 15h.01 M12 20h.01", 2.8f)
    val phone = line("M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z", 1.6f)
    val swap = line("M7 4v16 M3 8l4-4 4 4 M17 20V4 M13 16l4 4 4-4", 1.8f)
    val reply = line("M9 14L4 9l5-5 M4 9h10a6 6 0 0 1 6 6v3", 2.2f)
    val send = line("M4 12l16-8-6 16-3-7z M11 13l9-9", 1.8f)
    val widget = line("M4 4h7v7H4z M13 4h7v7h-7z M4 13h7v7H4z M16.5 13.5v7 M13 17h7")
    val up = line("M6 15l6-6 6 6", 1.8f)
    val heart = line("M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z", 1.8f)
    val heartSolid = solid("M12 20.5s-7.5-4.7-7.5-10.5a4.3 4.3 0 0 1 7.5-2.9 4.3 4.3 0 0 1 7.5 2.9c0 5.8-7.5 10.5-7.5 10.5z")
    val share = line("M12 3v12 M7 8l5-5 5 5 M5 13v7h14v-7", 1.8f)
    val camera = line("M3 8h4l2-3h6l2 3h4v11H3z M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0", 1.6f)
    val message = line("M4 5h16v11H10l-6 4z", 1.8f)
    val mail = line("M3 6h18v12H3z M3 6l9 7 9-7", 1.6f)
    val chat = line("M12 3.5a8.5 8.5 0 0 0-7.4 12.7L3.5 20.5l4.4-1.1A8.5 8.5 0 1 0 12 3.5z M9 9.5c0 3 2.5 5.5 5.5 5.5l1-1.5-2-1-1 .8a4 4 0 0 1-2-2l.8-1-1-2z", 1.5f)
}

@Composable
fun Glyph(icon: ImageVector, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Image(
        imageVector = icon,
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier.size(size)
    )
}
