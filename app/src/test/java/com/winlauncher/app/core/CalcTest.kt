package com.winlauncher.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private fun v(sum: String, degrees: Boolean = true) = Calc.eval(sum, degrees)
    private fun near(expected: Double, actual: Double) = assertEquals(expected, actual, 1e-9)

    @Test
    fun orderOfOperations() {
        near(14.0, v("2+3×4"))
        near(20.0, v("(2+3)×4"))
        near(2.5, v("10÷4"))
        near(512.0, v("2^3^2"))
        near(-4.0, v("${MINUS}2^2"))
        near(1.0, v("5${MINUS}4"))
        near(-1.0, v("2-3"))
    }

    @Test
    fun percentFactorialAndConstants() {
        near(0.5, v("50%"))
        near(120.0, v("5!"))
        near(2 * Math.PI, v("2π"))
        near(Math.E, v("e"))
        near(4.0, v("√(16)"))
        near(25.0, v("5^2"))
        near(0.25, v("4^(${MINUS}1)"))
    }

    @Test
    fun functionsUseDegreesOrRadians() {
        near(0.5, v("sin(30)"))
        near(0.0, v("sin(180)"))
        near(1.0, v("tan(45)"))
        near(0.0, v("sin(π)", degrees = false))
        near(2.0, v("log(100)"))
        near(1.0, v("ln(e)"))
        assertTrue(v("tan(90)").isNaN())
    }

    @Test
    fun sideBySideMeansTimesAndOpenBracketsClose() {
        near(15.0, v("3(4+1)"))
        near(1.0, v("2sin(30)"))
        near(5.0, v("(2+3"))
    }

    @Test
    fun badSumsAreRejected() {
        assertNull(Calc.tryEval(""))
        assertNull(Calc.tryEval("2+"))
        assertNull(Calc.tryEval("1..2"))
        assertNull(Calc.tryEval("×3"))
        assertNull(Calc.tryEval("0÷0"))
    }

    @Test
    fun formatting() {
        assertEquals("0.3", Calc.format(v("0.1+0.2")))
        assertEquals("14", Calc.format(14.0))
        assertEquals("${MINUS}2.5", Calc.format(-2.5))
        assertEquals("1×10^15", Calc.format(1e15))
        assertEquals("1.5×10^${MINUS}7", Calc.format(1.5e-7))
        assertEquals("0", Calc.format(1e-15))
        assertEquals("0.333333333333", Calc.format(1.0 / 3))
        assertNull(Calc.format(1.0 / 0))
    }

    @Test
    fun conversions() {
        val length = Units.kinds.indexOfFirst { it.name == "length" }
        val temp = Units.kinds.indexOfFirst { it.name == "temperature" }
        val data = Units.kinds.indexOfFirst { it.name == "data" }
        val units = Units.kinds[length].units.map { it.name }
        near(1.609344, Units.convert(length, units.indexOf("miles"), units.indexOf("kilometres"), 1.0))
        near(3.280839895, Units.convert(length, units.indexOf("metres"), units.indexOf("feet"), 1.0))
        near(212.0, Units.convert(temp, 0, 1, 100.0))
        near(0.0, Units.convert(temp, 1, 0, 32.0))
        near(273.15, Units.convert(temp, 0, 2, 0.0))
        near(1024.0, Units.convert(data, 4, 3, 1.0))
    }
}
