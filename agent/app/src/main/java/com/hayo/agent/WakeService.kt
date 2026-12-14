package com.hayo.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class WakeService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var voice: Voice? = null
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("wake", "الاستماع الدائم", NotificationManager.IMPORTANCE_LOW))
        }
        val n = Notification.Builder(this, "wake")
            .setContentTitle("مساعدي يستمع")
            .setContentText("قل: «يا مساعد» ثم اطلب ما تريد")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
        if (!running) {
            running = true
            voice = Voice(this)
            main.postDelayed({ loop() }, 1500)
        }
        return START_STICKY
    }

    private fun loop() {
        if (!running) return
        val a = AgentService.instance
        if (a == null || a.isBusy()) {
            main.postDelayed({ loop() }, 800)
            return
        }
        voice?.listen(true) { text ->
            if (text != null && text.contains("مساعد")) {
                val rest = text.replace("يا مساعدي", "").replace("يا مساعد", "").replace("مساعدي", "").replace("مساعد", "").trim()
                a.handleWake(rest)
                main.postDelayed({ loop() }, 1500)
            } else {
                main.postDelayed({ loop() }, 250)
            }
        }
    }

    override fun onDestroy() {
        running = false
        voice?.shutdown()
        voice = null
        super.onDestroy()
    }
}
