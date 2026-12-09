package com.hayo.aleppo

import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class Sm(var cur: Float, var target: Float = cur)

class FrameU {
    var tiltX = 0f; var tiltY = 0f
    var cloud = 0f; var rain = 0f; var snow = 0f; var fog = 0f; var wind = 0f
    var accum = 0f; var wet = 0f; var night = 0f; var flash = 0f; var birds = 0f
    var skyReplace = 0f; var desat = 0f; var bright = 1f; var lamp = 0f; var people = 1f
    var lights = 0f; var precip = 0f; var sunAmt = 0f; var sunAlt = 0f; var shadow = 0f
    var windX = 0f; var gust = 0f; var smoke = 0f; var moonPhase = 0f
    var boltX = 0.5f; var boltOn = 0f; var dirX = 1f; var diffuse = 1f
    var lensR = 0f; var lensS = 0f
    var sunX = 0f; var sunY = 0f
    var skyTop = FloatArray(3); var skyHor = FloatArray(3); var grade = FloatArray(3)
    var cloudCol = FloatArray(3); var fogCol = FloatArray(3)
}

class Preset(val cloud: Float, val rain: Float, val snow: Float, val fog: Float, val wind: Float, val storm: Float)

class SceneState {
    companion object {
        val PRESETS = mapOf(
            "clear" to Preset(0.10f, 0f, 0f, 0f, 0.45f, 0f),
            "partly" to Preset(0.50f, 0f, 0f, 0f, 0.50f, 0f),
            "overcast" to Preset(1.0f, 0f, 0f, 0.05f, 0.45f, 0f),
            "rain" to Preset(0.95f, 0.8f, 0f, 0.14f, 0.60f, 0f),
            "storm" to Preset(1.0f, 1.0f, 0f, 0.18f, 0.95f, 1f),
            "snow" to Preset(0.95f, 0f, 0.85f, 0.16f, 0.35f, 0f),
            "fog" to Preset(0.55f, 0f, 0f, 0.78f, 0.12f, 0f),
        )
        val WNAME = mapOf(
            0 to "صافٍ", 1 to "غالبًا صافٍ", 2 to "غائم جزئيًا", 3 to "غائم", 45 to "ضباب", 48 to "ضباب متجمد",
            51 to "رذاذ خفيف", 53 to "رذاذ", 55 to "رذاذ كثيف", 56 to "رذاذ متجمد", 57 to "رذاذ متجمد",
            61 to "مطر خفيف", 63 to "مطر", 65 to "مطر غزير", 66 to "مطر متجمد", 67 to "مطر متجمد",
            71 to "ثلج خفيف", 73 to "ثلج", 75 to "ثلج كثيف", 77 to "حبيبات ثلج",
            80 to "زخات مطر", 81 to "زخات مطر", 82 to "زخات غزيرة", 85 to "زخات ثلج", 86 to "زخات ثلج كثيفة",
            95 to "عاصفة رعدية", 96 to "عاصفة وبرد", 99 to "عاصفة وبرد",
        )
        val DIRS = arrayOf("شمال", "شمال شرق", "شرق", "جنوب شرق", "جنوب", "جنوب غرب", "غرب", "شمال غرب")
        const val PAR = 0.06f
    }

    private val cloud = Sm(0.10f); private val rain = Sm(0f); private val snow = Sm(0f)
    private val fog = Sm(0f); private val wind = Sm(0.45f); private val storm = Sm(0f); private val smoke = Sm(0.55f)
    private var windX = 0.6f; private var windXT = 0.6f
    private var dirX = 1f
    private var hour = 16.4f; private var hourT = 16.4f
    private var accum = 0f; private var wet = 0f; private var flash = 0f
    private var lensR = 0f; private var lensS = 0f
    private var gAmp = 1f
    private var sunRise = 6.8f; private var sunSet = 17.0f
    private var wetT = 0f; private var accumT = 0f
    private var flashT = 8f; private var boltX = 0.5f; private var boltT = 0f
    private var tiltX = 0f; private var tiltY = 0f
    private var lastInput = -99.0
    @Volatile var tiltTX = 0f
    @Volatile var tiltTY = 0f
    private var autoTX = 0f; private var autoTY = 0f
    private var firstLive = true
    private var appliedLive: JSONObject? = null
    private var lastDemo: String? = "?"

    @Volatile var live: JSONObject? = null
    @Volatile var liveError: String? = null
    @Volatile var demo: String? = null
    @Volatile var demoHour: Float = -1f
    @Volatile var liveStatus: String = "جارٍ الاتصال بخدمة الطقس…"

    private val out = FrameU()
    private val moon = moonPhase()

    private fun moonPhase(): Float {
        val jd = System.currentTimeMillis() / 86400000.0 + 2440587.5
        var age = ((jd - 2451550.1) / 29.530588853) % 1.0
        if (age < 0) age += 1.0
        return (age * 2.0 * PI).toFloat()
    }

    private fun aleppoHour(): Float {
        val z = ZonedDateTime.now(ZoneId.of("Asia/Damascus"))
        return z.hour + z.minute / 60f + z.second / 3600f
    }

    fun noteInput(nowSec: Double) { lastInput = nowSec }

    private fun toH(s: String): Float {
        val t = s.substringAfter("T").split(":")
        return t[0].toFloat() + t[1].toFloat() / 60f
    }

    private fun applyLive(j: JSONObject, first: Boolean) {
        val c = j.getJSONObject("current")
        val hrl = j.optJSONObject("hourly")
        val times = hrl?.optJSONArray("time")
        var hi = 0
        val nowKey = c.getString("time").take(13)
        if (times != null) for (i in 0 until times.length()) if (times.getString(i).take(13) <= nowKey) hi = i

        fun at(name: String, i: Int, d: Double = 0.0): Double {
            val a = hrl?.optJSONArray(name) ?: return d
            if (i < 0 || i >= a.length() || a.isNull(i)) return d
            return a.optDouble(i, d)
        }

        val code = c.optInt("weather_code", 0)
        val temp = c.optDouble("temperature_2m", 10.0).toFloat()
        val cloudP = clamp(c.optDouble("cloud_cover", 0.0).toFloat() / 100f)
        val mmh = max(c.optDouble("precipitation", 0.0), max(at("precipitation", hi), c.optDouble("rain", 0.0) + c.optDouble("showers", 0.0))).toFloat()
        val snowCm = max(c.optDouble("snowfall", 0.0), at("snowfall", hi)).toFloat()
        val vis = at("visibility", hi, 20000.0).toFloat()
        val isSnow = code in listOf(71, 73, 75, 77, 85, 86)
        val isRain = code in listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82)
        val isStorm = code >= 95
        val isFog = code == 45 || code == 48
        var rainI = 0f
        var snowI = 0f
        if (isRain || isStorm) rainI = clamp(0.3f + mmh / 5f, 0.3f, 1f)
        else if (mmh > 0.1f && temp > 1.5f) rainI = clamp(mmh / 4f, 0.15f, 0.6f)
        if (isSnow) snowI = clamp(0.3f + snowCm / 0.6f, 0.3f, 1f)
        else if (mmh > 0.1f && temp <= 1.0f && !isRain) snowI = clamp(0.25f + mmh / 2f, 0.25f, 0.8f)
        var cl = cloudP
        if (code == 0) cl = min(cloudP, 0.18f)
        else if (code == 1) cl = min(cloudP, 0.40f)
        else if (code == 2) cl = clamp(cloudP, 0.35f, 0.75f)
        else if (code == 3) cl = max(cloudP, 0.88f)
        else if (isRain || isSnow || isStorm) cl = max(cloudP, 0.82f)
        else if (isFog) cl = max(cloudP, 0.5f)
        var fg = 0f
        if (isFog) fg = clamp(0.35f + (10000f - vis) / 12000f, 0.35f, 0.85f)
        else if (vis < 8000f) fg = clamp((8000f - vis) / 12000f, 0f, 0.5f)
        val wkmh = c.optDouble("wind_speed_10m", 0.0).toFloat()
        val gust = c.optDouble("wind_gusts_10m", wkmh.toDouble()).toFloat()
        val dirFrom = c.optDouble("wind_direction_10m", 270.0).toFloat()
        val toRad = (dirFrom + 180f) * PI.toFloat() / 180f

        if (demo == null) {
            cloud.target = cl; rain.target = rainI; snow.target = snowI; fog.target = fg
            wind.target = clamp(wkmh / 45f, 0.04f, 1f); windXT = sin(toRad)
            storm.target = if (isStorm) 1f else 0f
            smoke.target = smooth(15f, 3f, temp) * (1f - 0.5f * rainI)
        }
        gAmp = clamp((gust - wkmh) / 25f, 0.15f, 1f)
        val pastRain = (hi - 2..hi).sumOf { at("precipitation", max(0, it)) }.toFloat()
        wetT = clamp(pastRain / 2f + (if (rainI > 0f) 0.35f else 0f)) * (if (temp > 1f) 1f else 0.3f)
        accumT = clamp(at("snow_depth", hi).toFloat() / 0.08f)
        val daily = j.optJSONObject("daily")
        val sr = daily?.optJSONArray("sunrise")
        val ss = daily?.optJSONArray("sunset")
        if (sr != null && ss != null && sr.length() > 0 && ss.length() > 0) { sunRise = toH(sr.getString(0)); sunSet = toH(ss.getString(0)) }
        val dirName = DIRS[(((dirFrom % 360f) / 45f).roundToInt()) % 8]
        liveStatus = "حلب الآن: ${WNAME[code] ?: "—"} · ${temp.roundToInt()}°م · رياح ${wkmh.roundToInt()} كم/س من $dirName · غيوم ${(cloudP * 100).roundToInt()}% · رطوبة ${c.optInt("relative_humidity_2m", 0)}%"
        if (first && demo == null) {
            cloud.cur = cloud.target; rain.cur = rain.target; snow.cur = snow.target; fog.cur = fog.target
            wind.cur = wind.target; storm.cur = storm.target; smoke.cur = smoke.target; windX = windXT
            wet = wetT; accum = accumT; lensR = rainI * 0.7f; lensS = snowI * 0.7f
            hour = aleppoHour(); hourT = hour
        }
    }

    private fun applyDemo(name: String) {
        val p = PRESETS[name] ?: PRESETS["clear"]!!
        cloud.target = p.cloud; rain.target = p.rain; snow.target = p.snow; fog.target = p.fog
        wind.target = p.wind; storm.target = p.storm; windXT = 0.6f
        if (p.snow > 0.05f) accumT = 0.9f
        wetT = if (p.rain > 0.05f) 0.8f else 0f
    }

    fun update(now: Double, dtIn: Float): FrameU {
        val dt = min(0.1f, dtIn)
        val lv = live
        if (lv !== appliedLive && lv != null) {
            appliedLive = lv
            try { applyLive(lv, firstLive); firstLive = false } catch (e: Exception) { liveError = e.message }
        }
        val dm = demo
        if (dm != lastDemo) { lastDemo = dm; if (dm != null) applyDemo(dm) else appliedLive?.let { try { applyLive(it, false) } catch (_: Exception) {} } }

        val kk = 1f - exp(-dt * 0.9f)
        for (s in arrayOf(cloud, rain, snow, fog, wind, storm, smoke)) s.cur = mix(s.cur, s.target, kk)
        windX = mix(windX, windXT, 1f - exp(-dt * 0.35f))
        dirX = mix(dirX, if (windX >= 0f) 1f else -1f, 1f - exp(-dt * 0.8f))
        hourT = if (dm != null && demoHour >= 0f) demoHour else aleppoHour()
        hour = mix(hour, hourT, 1f - exp(-dt * 2.2f))
        run {
            val tr = if (rain.cur > 0.05f) rain.cur else 0f
            val ts = if (snow.cur > 0.05f) snow.cur * 0.9f else 0f
            lensR = if (tr > lensR) min(tr, lensR + 0.35f * dt) else max(tr, lensR - 0.03f * dt)
            lensS = if (ts > lensS) min(ts, lensS + 0.30f * dt) else max(ts, lensS - 0.04f * dt)
        }
        val kq = 1f - exp(-dt * 0.02f)
        if (dm != null) {
            if (snow.cur > 0.05f) accum = clamp(accum + dt * 0.012f * snow.cur) else accum = clamp(accum - dt * 0.004f)
            if (rain.cur > 0.05f) wet = clamp(wet + dt * 0.022f * rain.cur) else wet = clamp(wet - dt * 0.004f)
        } else {
            accum = mix(accum, max(accumT, if (snow.cur > 0.05f) accum else 0f), kq)
            wet = mix(wet, wetT, kq)
        }

        flashT -= dt
        boltT = max(0f, boltT - dt)
        if (storm.cur > 0.5f && flashT < 0f) {
            flash = 1f; flashT = 3f + Random.nextFloat() * 7f
            boltX = 0.15f + 0.7f * Random.nextFloat(); boltT = 0.28f
        }
        flash = max(0f, flash - dt * (if (flash > 0.5f) 6f else 3.2f))
        val flashV = flash * (0.55f + 0.45f * abs(sin((now * 40.0).toFloat())))

        val auto = now - lastInput > 4.0
        val tgx: Float
        val tgy: Float
        if (auto) {
            autoTX = (sin(now * 0.21) * 0.55).toFloat(); autoTY = (cos(now * 0.17) * 0.25).toFloat()
            tgx = autoTX; tgy = autoTY
        } else { tgx = tiltTX; tgy = tiltTY }
        val kt = 1f - exp(-dt * 4f)
        tiltX = mix(tiltX, tgx, kt); tiltY = mix(tiltY, tgy, kt)
        gAmp = if (dm != null) 1f else gAmp
        val gustT = clamp(0.5f + gAmp * 0.30f * (sin(now * 0.11) + sin(now * 0.23 + 1.0) * 0.8 + sin(now * 0.41 + 2.0) * 0.6).toFloat())

        val h = hour; val rise = sunRise; val set = sunSet
        val L = smooth(rise - 0.55f, rise + 0.55f, h) * (1f - smooth(set - 0.55f, set + 0.55f, h))
        val g1 = exp(-(((h - rise - 0.5f) / 1.1f).pow(2)))
        val g2 = exp(-(((h - set + 0.7f) / 1.1f).pow(2)))
        val G = clamp(max(g1, g2)) * L
        val noon = L * (1f - G)
        val night = 1f - L
        val ov = clamp(cloud.cur * 1.05f)
        val rn = rain.cur; val sn = snow.cur

        var grade = mix3(v3(0.15f, 0.20f, 0.36f), mix3(v3(1f, 1f, 1f), v3(0.96f, 0.99f, 1.04f), noon), L)
        grade = mix3(grade, v3(0.93f, 0.96f, 1.0f), ov * 0.55f * L)
        val bright = mix(0.95f, mix(1.0f, 1.07f, noon), L) * (1f - 0.20f * ov * L) * (1f - 0.12f * rn)
        val desat = clamp(0.62f * ov * L + 0.22f * night + 0.25f * sn)

        val skyDay = mix3(v3(0.98f, 0.78f, 0.55f), v3(0.84f, 0.89f, 0.95f), noon)
        val skyDayTop = mix3(v3(0.33f, 0.50f, 0.76f), v3(0.40f, 0.58f, 0.84f), noon)
        var skyTop = mix3(v3(0.012f, 0.018f, 0.055f), skyDayTop, L)
        var skyHor = mix3(v3(0.05f, 0.07f, 0.15f), skyDay, L)
        val ovTop = mix3(v3(0.025f, 0.03f, 0.045f), mul3(v3(0.50f, 0.53f, 0.58f), 1f - 0.28f * rn), L)
        val ovHor = mix3(v3(0.06f, 0.07f, 0.09f), mul3(v3(0.70f, 0.72f, 0.74f), 1f - 0.22f * rn), L)
        skyTop = mix3(skyTop, ovTop, ov); skyHor = mix3(skyHor, ovHor, ov)
        val skyReplace = clamp(night + noon * 0.8f + ov * 0.96f)

        var cloudCol = mix3(v3(0.10f, 0.12f, 0.19f), mix3(v3(1.0f, 0.88f, 0.75f), v3(1f, 1f, 1f), noon), L)
        cloudCol = mul3(mix3(cloudCol, v3(0.62f, 0.64f, 0.68f), ov * 0.5f * L), 1f - 0.30f * ov - 0.12f * rn)
        val fogCol = mix3(v3(0.05f, 0.06f, 0.09f), mix3(v3(0.88f, 0.78f, 0.66f), v3(0.80f, 0.82f, 0.85f), noon), L)
        val fogAll = clamp(fog.cur + rn * 0.10f + sn * 0.08f)

        val frac = clamp((h - rise) / (set - rise))
        val salt = sin(PI.toFloat() * frac)

        val o = out
        o.tiltX = tiltX; o.tiltY = tiltY
        o.cloud = cloud.cur; o.rain = rn; o.snow = sn; o.fog = fogAll; o.wind = wind.cur
        o.accum = accum; o.wet = wet; o.night = night; o.flash = flashV
        o.birds = L * (1f - rn) * (1f - sn * 0.85f) * (1f - fog.cur * 0.6f) * (1f - storm.cur) * (1f - ov * 0.4f)
        o.skyReplace = skyReplace; o.desat = desat; o.bright = bright
        o.lamp = clamp(night + ov * 0.12f * L + (1f - L) * 0.5f)
        o.people = (1f - storm.cur * 0.9f) * (1f - night * 0.45f) * (1f - fog.cur * 0.25f)
        o.lights = smooth(0.15f, 0.85f, night)
        o.precip = max(rn, sn * 0.9f)
        o.sunAmt = clamp(L) * (1f - 0.92f * ov) * (1f - 0.5f * fog.cur) * (1f - 0.85f * rn) * (1f - 0.7f * sn) * smooth(-0.02f, 0.05f, salt)
        o.sunAlt = salt
        o.sunX = 0.30f - 0.24f * frac + 0.05f * salt; o.sunY = 0.50f - 0.40f * salt
        o.shadow = L * (1f - ov) * (1f - rn)
        o.windX = windX; o.gust = gustT; o.smoke = smoke.cur; o.moonPhase = moon
        o.boltX = boltX; o.boltOn = if (boltT > 0f) 1f else 0f
        o.dirX = dirX; o.diffuse = clamp(1f - 0.75f * ov)
        o.lensR = lensR; o.lensS = lensS
        o.skyTop = skyTop; o.skyHor = skyHor; o.grade = grade; o.cloudCol = cloudCol; o.fogCol = fogCol
        return o
    }
}
