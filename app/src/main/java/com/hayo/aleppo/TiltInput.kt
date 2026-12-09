package com.hayo.aleppo

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs

class TiltInput(ctx: Context, private val st: SceneState) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val acc: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var fx = 0f
    private var fy = 0f
    private var sx = 0f
    private var sy = 0f
    private var ready = false

    fun start() {
        ready = false
        acc?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sm.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val ax = e.values[0] / 9.81f
        val ay = e.values[1] / 9.81f
        if (!ready) { fx = ax; fy = ay; sx = ax; sy = ay; ready = true }
        fx += (ax - fx) * 0.15f; fy += (ay - fy) * 0.15f
        sx += (ax - sx) * 0.004f; sy += (ay - sy) * 0.004f
        val tx = (fx - sx) * 3.5f
        val ty = (sy - fy) * 3.5f
        if (abs(tx) > 0.05f || abs(ty) > 0.05f) st.noteInput(SystemClock.elapsedRealtimeNanos() / 1e9)
        st.tiltTX = clamp(tx, -1f, 1f)
        st.tiltTY = clamp(ty, -1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
