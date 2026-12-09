package com.hayo.aleppo

import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService

class CastleDreamService : DreamService() {
    private var view: GLSurfaceView? = null
    private val state = SceneState()
    private lateinit var poller: WeatherPoller
    private lateinit var tilt: TiltInput
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            view?.requestRender()
            handler.postDelayed(this, 33)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isFullscreen = true
        isInteractive = false
        isScreenBright = true
        poller = WeatherPoller(applicationContext, state)
        tilt = TiltInput(applicationContext, state)
        val v = GLSurfaceView(this)
        v.setEGLContextClientVersion(3)
        v.setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        v.setRenderer(CastleRenderer(applicationContext, state))
        v.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        val dm = resources.displayMetrics
        v.holder.setFixedSize((dm.widthPixels * 0.8f).toInt(), (dm.heightPixels * 0.8f).toInt())
        view = v
        setContentView(v)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        running = true
        view?.onResume()
        poller.start()
        tilt.start()
        handler.post(tick)
    }

    override fun onDreamingStopped() {
        running = false
        handler.removeCallbacks(tick)
        tilt.stop()
        poller.stop()
        view?.onPause()
        super.onDreamingStopped()
    }
}
