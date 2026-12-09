package com.hayo.aleppo

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class WeatherPoller(private val ctx: Context, private val state: SceneState) {
    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread { loop() }.also { it.isDaemon = true; it.start() }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }

    private fun loop() {
        val prefs = ctx.getSharedPreferences("weather", Context.MODE_PRIVATE)
        try {
            val cached = prefs.getString("json", null)
            if (cached != null && System.currentTimeMillis() - prefs.getLong("t", 0L) < 3 * 3600_000L) {
                state.live = JSONObject(cached)
            }
        } catch (_: Exception) {
        }
        while (running) {
            try {
                val txt = download()
                val j = JSONObject(txt)
                prefs.edit().putString("json", txt).putLong("t", System.currentTimeMillis()).apply()
                state.live = j
                state.liveError = null
            } catch (e: Exception) {
                state.liveError = e.message
                if (state.live == null) state.liveStatus = "غير متصل بخدمة الطقس — يعمل بالوقت الحقيقي فقط"
            }
            try {
                Thread.sleep(10 * 60_000L)
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun download(): String {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=36.2021&longitude=37.1343" +
            "&current=temperature_2m,relative_humidity_2m,is_day,precipitation,rain,showers,snowfall,weather_code,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
            "&hourly=visibility,snow_depth,precipitation,snowfall&past_hours=6&forecast_hours=1" +
            "&daily=sunrise,sunset&timezone=auto&forecast_days=1&wind_speed_unit=kmh"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        try {
            if (c.responseCode != 200) throw RuntimeException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
