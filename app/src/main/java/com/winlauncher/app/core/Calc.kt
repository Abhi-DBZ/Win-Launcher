package com.winlauncher.app.core

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** The minus sign the calculator shows (and reads); a plain hyphen is read too. */
const val MINUS = '−'

/**
 * The calculator's arithmetic: reads a sum as the keys write it (+ − × ÷, ^, %, !, brackets,
 * sin cos tan ln log √, π and e; "2π" means 2 × π) and formats answers.
 */
object Calc {
    private val functions = listOf("sin(", "cos(", "tan(", "ln(", "log(", "√(")

    /** The value of [sum]; angles in degrees when [degrees]. Throws IllegalArgumentException when it is not a sum. */
    fun eval(sum: String, degrees: Boolean = true): Double = Parser(sum, degrees).run()

    /** The value, or null when [sum] is not complete yet. */
    fun tryEval(sum: String, degrees: Boolean = true): Double? =
        runCatching { eval(sum, degrees) }.getOrNull()?.takeIf { !it.isNaN() }

    /**
     * Up to 12 significant digits; very large and very small numbers as "1.5×10^15". Not a number
     * (0 ÷ 0) and infinity (1 ÷ 0) give null.
     */
    fun format(v: Double): String? {
        if (v.isNaN() || v.isInfinite()) return null
        val a = abs(v)
        if (a < 1e-12) return "0"
        val sign = if (v < 0) MINUS.toString() else ""
        if (a >= 1e12 || a < 1e-6) {
            var exp = floor(log10(a)).toInt()
            var mant = a / 10.0.pow(exp)
            if (mant >= 9.9999995) { mant /= 10; exp += 1 }
            val m = BigDecimal(mant).round(MathContext(7)).stripTrailingZeros().toPlainString()
            val e = if (exp < 0) "$MINUS${-exp}" else exp.toString()
            return "$sign$m×10^$e"
        }
        return sign + BigDecimal(a).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    private class Parser(raw: String, private val degrees: Boolean) {
        private val s = raw.replace('-', MINUS).replace('*', '×').replace('/', '÷').replace(" ", "")
        private var i = 0

        fun run(): Double {
            require(s.isNotEmpty()) { "empty" }
            val v = expr()
            require(i == s.length) { "unexpected ${s[i]}" }
            return v
        }

        private fun at(c: Char) = i < s.length && s[i] == c

        private fun startsValue(): Boolean =
            i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == '(' || s[i] == 'π' || s[i] == 'e' || s[i] == '√' ||
                functions.any { s.startsWith(it, i) })

        private fun expr(): Double {
            var v = term()
            while (at('+') || at(MINUS)) {
                val plus = s[i++] == '+'
                val r = term()
                v = if (plus) v + r else v - r
            }
            return v
        }

        private fun term(): Double {
            var v = unary()
            while (true) {
                when {
                    at('×') -> { i++; v *= unary() }
                    at('÷') -> { i++; v /= unary() }
                    // 2π, 3(4+1), 2sin(30): side by side means times
                    startsValue() -> v *= unary()
                    else -> return v
                }
            }
        }

        private fun unary(): Double {
            if (at(MINUS)) { i++; return -unary() }
            if (at('+')) { i++; return unary() }
            return power()
        }

        private fun power(): Double {
            val v = postfix()
            if (at('^')) { i++; return v.pow(unary()) }
            return v
        }

        private fun postfix(): Double {
            var v = primary()
            while (at('!') || at('%')) {
                v = if (s[i++] == '!') factorial(v) else v / 100.0
            }
            return v
        }

        private fun primary(): Double {
            require(i < s.length) { "ends too soon" }
            if (at('(')) {
                i++
                val v = expr()
                if (at(')')) i++ // an unclosed bracket closes at the end
                return v
            }
            if (at('π')) { i++; return PI }
            if (at('e')) { i++; return kotlin.math.E }
            functions.firstOrNull { s.startsWith(it, i) }?.let { f ->
                i += f.length
                val a = expr()
                if (at(')')) i++
                val r = if (degrees) a * PI / 180.0 else a
                return when (f) {
                    "sin(" -> clean(kotlin.math.sin(r))
                    "cos(" -> clean(kotlin.math.cos(r))
                    "tan(" -> kotlin.math.tan(r).let { if (degrees && abs((a % 180.0 + 180.0) % 180.0 - 90.0) < 1e-9) Double.NaN else clean(it) }
                    "ln(" -> ln(a)
                    "log(" -> log10(a)
                    else -> sqrt(a)
                }
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            val num = s.substring(start, i)
            require(num.isNotEmpty() && num != "." && num.count { it == '.' } <= 1) { "not a number at $start" }
            return num.toDouble()
        }

        /** sin(180) is 1.2e-16 in floating point: show it as 0. */
        private fun clean(v: Double) = if (abs(v) < 1e-12) 0.0 else v

        private fun factorial(n: Double): Double {
            if (n < 0 || n > 170 || n != floor(n)) return Double.NaN
            var r = 1.0
            for (k in 2..n.toInt()) r *= k
            return r
        }
    }
}

/** One unit: its name and how many of the kind's base unit it is. */
data class UnitDef(val name: String, val factor: Double)

/** One kind of thing to convert, and its units. */
data class UnitKind(val name: String, val units: List<UnitDef>)

/** The converter: lengths, weights, temperature and more. Offline only, so no currency. */
object Units {
    private fun kind(name: String, vararg units: Pair<String, Double>) = UnitKind(name, units.map { UnitDef(it.first, it.second) })

    val kinds: List<UnitKind> = listOf(
        kind("length", "millimetres" to 0.001, "centimetres" to 0.01, "metres" to 1.0, "kilometres" to 1000.0,
            "inches" to 0.0254, "feet" to 0.3048, "yards" to 0.9144, "miles" to 1609.344, "nautical miles" to 1852.0),
        kind("weight", "milligrams" to 0.001, "grams" to 1.0, "kilograms" to 1000.0, "tonnes" to 1e6,
            "ounces" to 28.349523125, "pounds" to 453.59237, "stones" to 6350.29318),
        // Not by factor: see convert
        kind("temperature", "Celsius" to 0.0, "Fahrenheit" to 0.0, "Kelvin" to 0.0),
        kind("area", "square metres" to 1.0, "square kilometres" to 1e6, "hectares" to 1e4, "acres" to 4046.8564224,
            "square feet" to 0.09290304, "square yards" to 0.83612736, "square miles" to 2589988.110336),
        kind("volume", "millilitres" to 0.001, "litres" to 1.0, "cubic metres" to 1000.0, "teaspoons (US)" to 0.00492892159375,
            "tablespoons (US)" to 0.01478676478125, "cups (US)" to 0.2365882365, "pints (US)" to 0.473176473,
            "gallons (US)" to 3.785411784, "gallons (UK)" to 4.54609),
        kind("speed", "metres per second" to 1.0, "kilometres per hour" to 1 / 3.6, "miles per hour" to 0.44704,
            "knots" to 1852.0 / 3600.0, "feet per second" to 0.3048),
        kind("time", "seconds" to 1.0, "minutes" to 60.0, "hours" to 3600.0, "days" to 86400.0, "weeks" to 604800.0,
            "years" to 31536000.0),
        kind("data", "bits" to 0.125, "bytes" to 1.0, "kilobytes" to 1024.0, "megabytes" to 1048576.0,
            "gigabytes" to 1073741824.0, "terabytes" to 1099511627776.0),
        kind("energy", "joules" to 1.0, "kilojoules" to 1000.0, "calories" to 4.184, "kilocalories" to 4184.0,
            "watt hours" to 3600.0, "kilowatt hours" to 3600000.0),
        kind("angle", "degrees" to PI / 180.0, "radians" to 1.0, "gradians" to PI / 200.0)
    )

    /** [value] in unit [from] of kind [kind], as unit [to]. */
    fun convert(kind: Int, from: Int, to: Int, value: Double): Double {
        val k = kinds[kind]
        if (k.name == "temperature") {
            val c = when (from) { 0 -> value; 1 -> (value - 32) * 5 / 9; else -> value - 273.15 }
            return when (to) { 0 -> c; 1 -> c * 9 / 5 + 32; else -> c + 273.15 }
        }
        return value * k.units[from].factor / k.units[to].factor
    }
}
