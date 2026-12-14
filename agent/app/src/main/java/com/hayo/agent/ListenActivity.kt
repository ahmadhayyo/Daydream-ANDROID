package com.hayo.agent

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class ListenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = AgentService.instance
        if (s != null) {
            s.startListening()
        } else {
            Toast.makeText(this, "فعّل خدمة التحكم أولًا من تطبيق مساعدي", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }
}
