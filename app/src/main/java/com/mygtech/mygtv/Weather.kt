package com.mygtech.mygtv

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.concurrent.Executors

class Hour(val time: Long, val temp: Int, val code: Int, val day: Boolean)
class Day(val time: Long, val code: Int, val max: Int, val min: Int, val rise: Long, val set: Long)
class Weather(val temp: Int, val feels: Int, val code: Int, val cover: Int, val wind: Float, val day: Boolean,
              val hours: List<Hour>, val days: List<Day>)
class City(val name: String, val detail: String, val lat: Double, val lon: Double)

/** WMO hava kodunun Türkçe adı. */
fun weatherName(code: Int, day: Boolean) = when (code) {
    0 -> if (day) "Güneşli" else "Açık"
    1 -> "Az bulutlu"; 2 -> "Parçalı bulutlu"; 3 -> "Kapalı"
    45, 48 -> "Sisli"
    51, 53, 55 -> "Çisenti"; 56, 57, 66, 67 -> "Donan yağmur"
    61 -> "Hafif yağmur"; 63 -> "Yağmurlu"; 65 -> "Kuvvetli yağmur"
    71 -> "Hafif kar"; 73, 77 -> "Karlı"; 75 -> "Yoğun kar"
    80, 81, 82 -> "Sağanak"; 85, 86 -> "Kar sağanağı"
    95 -> "Fırtına"; 96, 99 -> "Dolulu fırtına"
    else -> "—"
}
fun isSnow(code: Int) = code in 71..77 || code == 85 || code == 86
fun isRain(code: Int) = code in 51..67 || code in 80..82 || code >= 95
fun isStorm(code: Int) = code >= 95
fun isFog(code: Int) = code == 45 || code == 48

/** Open-Meteo verisi (anahtar istemez). Şehri kullanıcı seçer; konum izni yoktur. */
class WeatherSource(context: Context) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor()
    private var tried = 0L
    var now: Weather? = prefs.getString("json", null)
        ?.takeIf { System.currentTimeMillis() - prefs.getLong("at", 0) < 3 * 3600_000L }?.let { runCatching { parse(it) }.getOrNull() }
        private set

    var city: City?
        get() = prefs.getString("city", null)?.let { City(it, "", prefs.getString("lat", "0")!!.toDouble(), prefs.getString("lon", "0")!!.toDouble()) }
        set(c) {
            c ?: return
            prefs.edit().putString("city", c.name).putString("lat", c.lat.toString()).putString("lon", c.lon.toString()).remove("json").remove("at").apply()
            now = null; tried = 0
        }

    /** 30 dakikada bir yeniler; hata olursa 2 dakika sonra yeniden dener. [done] arka iş parçacığında çağrılır. */
    fun refresh(done: () -> Unit) {
        val c = city ?: return
        val time = System.currentTimeMillis()
        if (now != null && time - prefs.getLong("at", 0) in 0 until 30 * 60_000L || time - tried in 0 until 120_000L) return
        tried = time
        worker.execute {
            runCatching {
                val text = get("https://api.open-meteo.com/v1/forecast?latitude=${c.lat}&longitude=${c.lon}" +
                    "&current=temperature_2m,apparent_temperature,weather_code,cloud_cover,wind_speed_10m,is_day" +
                    "&hourly=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                    "&forecast_days=6&timezone=auto&timeformat=unixtime")
                val parsed = parse(text)
                if (city?.name == c.name) { now = parsed; prefs.edit().putString("json", text).putLong("at", time).apply() }
            }
            done()
        }
    }

    fun search(name: String, done: (List<City>) -> Unit) = worker.execute {
        done(runCatching {
            val list = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=tr&name=" + URLEncoder.encode(name, "UTF-8"))).optJSONArray("results")
            (0 until (list?.length() ?: 0)).map { list!!.getJSONObject(it) }.map {
                City(it.getString("name"), listOf(it.optString("admin1"), it.optString("country")).filter(String::isNotEmpty).joinToString(", "), it.getDouble("latitude"), it.getDouble("longitude"))
            }
        }.getOrDefault(emptyList()))
    }

    fun close() = worker.shutdown()

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun parse(text: String): Weather {
        val j = JSONObject(text); val n = j.getJSONObject("current"); val h = j.getJSONObject("hourly"); val d = j.getJSONObject("daily")
        fun JSONObject.i(key: String, k: Int) = Math.round(getJSONArray(key).optDouble(k, 0.0)).toInt()
        fun JSONObject.t(key: String, k: Int) = getJSONArray(key).getLong(k) * 1000
        return Weather(Math.round(n.getDouble("temperature_2m")).toInt(), Math.round(n.getDouble("apparent_temperature")).toInt(), n.getInt("weather_code"),
            n.getInt("cloud_cover"), n.getDouble("wind_speed_10m").toFloat(), n.getInt("is_day") == 1,
            (0 until h.getJSONArray("time").length()).map { Hour(h.t("time", it), h.i("temperature_2m", it), h.i("weather_code", it), h.i("is_day", it) == 1) },
            (0 until d.getJSONArray("time").length()).map { Day(d.t("time", it), d.i("weather_code", it), d.i("temperature_2m_max", it), d.i("temperature_2m_min", it), d.t("sunrise", it), d.t("sunset", it)) })
    }
}

/** Kutlama günleri: gece havai fişek, gündüz yalnız yazı. */
fun celebration(): String? = Calendar.getInstance().let { it.get(Calendar.MONTH) * 100 + 100 + it.get(Calendar.DAY_OF_MONTH) }.let {
    when (it) { 1231, 101 -> "Mutlu yıllar"; 423 -> "23 Nisan kutlu olsun"; 519 -> "19 Mayıs kutlu olsun"; 830 -> "30 Ağustos kutlu olsun"; 1029 -> "Cumhuriyet Bayramı kutlu olsun"; else -> null }
}

/** Şu anki (veya [time] anındaki) gerçek gökyüzü. */
fun liveSky(source: WeatherSource, time: Long = System.currentTimeMillis()): SkyState {
    val c = source.city; val w = source.now; val lat = c?.lat ?: 39.0; val lon = c?.lon ?: 35.0 // şehir seçilmediyse Türkiye'nin ortası
    return SkyState(Astro.sun(time, lat, lon), Astro.moon(time, lat, lon), Astro.moonPhase(time), w?.code ?: 1, w?.cover ?: 20, w?.wind ?: 6f, celebration() != null)
}
