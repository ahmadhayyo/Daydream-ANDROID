package com.hayo.aleppo

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var status: TextView
    private val state = SceneState()
    private lateinit var poller: WeatherPoller
    private lateinit var tilt: TiltInput
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            glView.requestRender()
            status.text = if (state.demo != null) "وضع تجريبي: ${state.demo}" else state.liveStatus
            handler.postDelayed(this, 33)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        poller = WeatherPoller(applicationContext, state)
        tilt = TiltInput(applicationContext, state)

        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(3)
        glView.setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        glView.setRenderer(CastleRenderer(applicationContext, state))
        glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY

        status = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 12f; setShadowLayer(4f, 0f, 1f, Color.BLACK)
            setPadding(24, 40, 24, 0)
        }

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(12, 8, 12, 24) }
        fun btn(label: String, onClick: () -> Unit) {
            row.addView(Button(this).apply {
                text = label; textSize = 12f; setOnClickListener { onClick() }
            })
        }
        btn("مباشر") { state.demo = null; state.demoHour = -1f }
        btn("صافٍ") { state.demo = "clear" }
        btn("مطر") { state.demo = "rain" }
        btn("ثلج") { state.demo = "snow" }
        btn("عاصفة") { state.demo = "storm" }
        btn("ضباب") { state.demo = "fog" }
        btn("ليل") { if (state.demo == null) state.demo = "clear"; state.demoHour = 23.5f }
        btn("غروب") { if (state.demo == null) state.demo = "clear"; state.demoHour = 16.4f }
        btn("ظهر") { if (state.demo == null) state.demo = "clear"; state.demoHour = 12.5f }
        btn("شاشة التوقف") {
            try { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
        }
        val scroll = HorizontalScrollView(this).apply { addView(row) }

        val root = FrameLayout(this)
        root.addView(glView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }

    override fun onResume() {
        super.onResume()
        running = true
        glView.onResume()
        poller.start()
        tilt.start()
        handler.post(tick)
    }

    override fun onPause() {
        running = false
        handler.removeCallbacks(tick)
        tilt.stop()
        poller.stop()
        glView.onPause()
        super.onPause()
    }
}
