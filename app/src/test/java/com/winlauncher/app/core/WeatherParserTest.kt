package com.winlauncher.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class WeatherParserTest {
    private val forecast = """
        {"current":{"temperature_2m":24.4,"weather_code":1},
         "daily":{"time":["2026-12-10","2026-12-11","2026-12-12","2026-12-13"],
                  "weather_code":[1,3,61,0],
                  "temperature_2m_max":[31.2,30.0,28.6,31.0],
                  "temperature_2m_min":[21.0,20.5,20.1,21.4]}}
    """.trimIndent()

    @Test
    fun readsCurrentWeatherAndTheNextThreeDays() {
        val w = WeatherParser.parseForecast(forecast, "Mumbai", Locale.ENGLISH)!!
        assertEquals("Mumbai", w.place)
        assertEquals(24.4, w.tempC, 0.001)
        assertEquals(1, w.code)
        assertEquals(31.2, w.maxC, 0.001)
        assertEquals(3, w.days.size)
        assertEquals("Fri", w.days[0].day)
        assertEquals(61, w.days[1].code)
    }

    @Test
    fun brokenAnswerGivesNull() {
        assertNull(WeatherParser.parseForecast("{\"oops\":1}", "x"))
    }

    @Test
    fun readsCitySearchResults() {
        val json = """{"results":[{"name":"Pune","latitude":18.52,"longitude":73.86,"admin1":"Maharashtra","country":"India"}]}"""
        val c = WeatherParser.parseCities(json).single()
        assertEquals("Pune", c.name)
        assertEquals("Maharashtra, India", c.detail)
        assertEquals(73.86, c.lon, 0.001)
    }

    @Test
    fun noResultsGivesEmptyList() {
        assertEquals(emptyList<City>(), WeatherParser.parseCities("{}"))
    }

    @Test
    fun temperaturesInBothUnits() {
        assertEquals("24°", WeatherParser.temp(24.4, false))
        assertEquals("76°", WeatherParser.temp(24.4, true))
    }

    @Test
    fun weatherCodesInWords() {
        assertEquals("Clear", WeatherParser.describe(0))
        assertEquals("Rain", WeatherParser.describe(61))
        assertEquals("Thunderstorm", WeatherParser.describe(95))
    }
}
