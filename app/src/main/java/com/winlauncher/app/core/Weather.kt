package com.winlauncher.app.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

data class DayForecast(
    val day: String,
    val code: Int,
    val maxC: Double,
    val minC: Double,
    /** Chance of rain, %. */
    val rain: Int = 0,
    /** Local times "2026-12-10T06:58". */
    val sunrise: String = "",
    val sunset: String = "",
    val uv: Double = 0.0,
    val date: String = ""
)

/** One hour of the forecast; [time] is local, "2026-12-10T14:00". */
data class HourForecast(val time: String, val code: Int, val tempC: Double, val rain: Int, val isDay: Boolean)

data class WeatherNow(
    val place: String,
    val tempC: Double,
    val code: Int,
    val maxC: Double,
    val minC: Double,
    /** The next three days. */
    val days: List<DayForecast>,
    val feelsC: Double = tempC,
    val humidity: Int = -1,
    val windKmh: Double = -1.0,
    val isDay: Boolean = true,
    /** Today and the next six days, for the weather app. */
    val week: List<DayForecast> = emptyList(),
    /** The next 24 hours. */
    val hours: List<HourForecast> = emptyList()
)

data class City(val name: String, val detail: String, val lat: Double, val lon: Double)

/** Reads Open-Meteo answers. No Android classes, so it is unit tested on the JVM. */
object WeatherParser {
    fun forecastUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,apparent_temperature,relative_humidity_2m,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max" +
            "&timezone=auto&forecast_days=7"

    fun parseForecast(json: String, place: String, locale: Locale = Locale.getDefault()): WeatherNow? = runCatching {
        val o = JSONObject(json)
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        val time = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val max = daily.getJSONArray("temperature_2m_max")
        val min = daily.getJSONArray("temperature_2m_min")
        // Optional columns: an answer cached by an older version lacks them
        val rain = daily.optJSONArray("precipitation_probability_max")
        val sunrise = daily.optJSONArray("sunrise")
        val sunset = daily.optJSONArray("sunset")
        val uv = daily.optJSONArray("uv_index_max")
        val week = (0 until time.length()).map { i ->
            val name = runCatching {
                LocalDate.parse(time.getString(i)).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            }.getOrDefault("")
            DayForecast(
                name, codes.optInt(i), max.optDouble(i), min.optDouble(i),
                rain = rain?.optInt(i) ?: 0,
                sunrise = sunrise?.optString(i).orEmpty(),
                sunset = sunset?.optString(i).orEmpty(),
                uv = uv?.optDouble(i)?.takeIf { !it.isNaN() } ?: 0.0,
                date = time.optString(i)
            )
        }
        val hours = o.optJSONObject("hourly")?.let { h ->
            val ht = h.getJSONArray("time")
            val temps = h.getJSONArray("temperature_2m")
            val hc = h.getJSONArray("weather_code")
            val hr = h.optJSONArray("precipitation_probability")
            val hd = h.optJSONArray("is_day")
            val now = cur.optString("time").take(13)
            (0 until ht.length())
                .map { i -> HourForecast(ht.getString(i), hc.optInt(i), temps.optDouble(i), hr?.optInt(i) ?: 0, (hd?.optInt(i) ?: 1) == 1) }
                .filter { now.isEmpty() || it.time.take(13) >= now }
                .take(24)
        }.orEmpty()
        WeatherNow(
            place = place,
            tempC = cur.getDouble("temperature_2m"),
            code = cur.getInt("weather_code"),
            maxC = max.optDouble(0),
            minC = min.optDouble(0),
            days = week.drop(1).take(3),
            feelsC = cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            humidity = cur.optInt("relative_humidity_2m", -1),
            windKmh = cur.optDouble("wind_speed_10m", -1.0),
            isDay = cur.optInt("is_day", 1) == 1,
            week = week,
            hours = hours
        )
    }.getOrNull()

    fun parseCities(json: String): List<City> = runCatching {
        val arr: JSONArray = JSONObject(json).optJSONArray("results") ?: return@runCatching emptyList<City>()
        (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            val detail = listOf(c.optString("admin1"), c.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
            City(c.getString("name"), detail, c.getDouble("latitude"), c.getDouble("longitude"))
        }
    }.getOrDefault(emptyList())

    /** WMO weather codes in plain words. */
    fun describe(code: Int): String = when (code) {
        0 -> tr("Clear")
        1 -> tr("Mostly clear")
        2 -> tr("Partly cloudy")
        3 -> tr("Cloudy")
        45, 48 -> tr("Fog")
        51, 53, 55, 56, 57 -> tr("Drizzle")
        61, 63, 66 -> tr("Rain")
        65, 67 -> tr("Heavy rain")
        71, 73, 75, 77 -> tr("Snow")
        80, 81 -> tr("Showers")
        82 -> tr("Heavy showers")
        85, 86 -> tr("Snow showers")
        95 -> tr("Thunderstorm")
        96, 99 -> tr("Storm with hail")
        else -> tr("Weather")
    }

    fun temp(c: Double, fahrenheit: Boolean): String =
        (if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt().toString() + "°"
}

/**
 * The weather tile's data. The place is a city the user searched for, or the phone's approximate
 * location if they allowed it. Only the place is sent to Open-Meteo. Refreshed at most every
 * 30 minutes, and only while a weather tile is on Start.
 */
class WeatherRepository(private val context: Context) {
    private val sp = context.getSharedPreferences("win_weather", Context.MODE_PRIVATE)

    private val _fahrenheit = mutableStateOf(sp.getBoolean("fahrenheit", false))
    var fahrenheit: Boolean
        get() = _fahrenheit.value
        set(v) { _fahrenheit.value = v; sp.edit().putBoolean("fahrenheit", v).apply() }

    private val _useLocation = mutableStateOf(sp.getBoolean("use_location", false))
    /** Weather for the phone's approximate location instead of the picked city. */
    var useLocation: Boolean
        get() = _useLocation.value
        set(v) { _useLocation.value = v; sp.edit().putBoolean("use_location", v).apply() }
    var cityName by mutableStateOf(sp.getString("city", null))
        private set
    var weather by mutableStateOf<WeatherNow?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    /** When the forecast was last fetched (ms), 0 if never. */
    val fetchedAt: Long get() = sp.getLong("fetched_at", 0L)

    init {
        val cached = sp.getString("cache_json", null)
        val place = sp.getString("cache_place", null)
        if (cached != null && place != null) weather = WeatherParser.parseForecast(cached, place)
    }

    val hasPlace: Boolean get() = (useLocation && hasLocationPermission()) || sp.contains("lat")

    fun setCity(city: City) {
        cityName = city.name
        useLocation = false
        sp.edit()
            .putString("city", city.name)
            .putString("lat", city.lat.toString())
            .putString("lon", city.lon.toString())
            .putBoolean("use_location", false)
            .putLong("fetched_at", 0L)
            .apply()
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(force: Boolean = false) {
        val age = System.currentTimeMillis() - sp.getLong("fetched_at", 0L)
        if (!force && age < 30 * 60_000L && weather != null) return
        if (loading) return
        loading = true
        try {
            withContext(Dispatchers.IO) {
                val (lat, lon, place) = place() ?: return@withContext
                val json = httpGet(WeatherParser.forecastUrl(lat, lon)) ?: return@withContext
                val parsed = WeatherParser.parseForecast(json, place) ?: return@withContext
                sp.edit()
                    .putString("cache_json", json)
                    .putString("cache_place", place)
                    .putLong("fetched_at", System.currentTimeMillis())
                    .apply()
                withContext(Dispatchers.Main) { weather = parsed }
            }
        } finally {
            loading = false
        }
    }

    suspend fun searchCities(query: String): List<City> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val lang = Locale.getDefault().language.ifBlank { "en" }
        httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=6&language=$lang&format=json")
            ?.let { WeatherParser.parseCities(it) }.orEmpty()
    }

    @SuppressLint("MissingPermission") // only reached after hasLocationPermission()
    private fun place(): Triple<Double, Double, String>? {
        if (useLocation && hasLocationPermission()) {
            val lm = context.getSystemService(LocationManager::class.java)
            val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .maxByOrNull { it.time }
            if (loc != null) {
                @Suppress("DEPRECATION")
                val name = runCatching {
                    Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)
                        ?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
                }.getOrNull() ?: tr("My location")
                return Triple(loc.latitude, loc.longitude, name)
            }
        }
        val lat = sp.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = sp.getString("lon", null)?.toDoubleOrNull() ?: return null
        return Triple(lat, lon, cityName ?: "")
    }

    private fun httpGet(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "WinLauncher")
        try {
            if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
