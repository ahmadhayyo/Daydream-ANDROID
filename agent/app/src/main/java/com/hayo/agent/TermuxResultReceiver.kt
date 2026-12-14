package com.hayo.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch

class TermuxResultReceiver : BroadcastReceiver() {
    companion object {
        val results = ConcurrentHashMap<Int, String>()
        val latches = ConcurrentHashMap<Int, CountDownLatch>()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("exec_id", -1)
        val b = intent.getBundleExtra("result")
        val out = if (b != null) {
            "exit=" + b.getInt("exitCode", -1) +
                "\nstdout:\n" + (b.getString("stdout") ?: "") +
                "\nstderr:\n" + (b.getString("stderr") ?: "") +
                (b.getString("errmsg")?.let { "\nerror: $it" } ?: "")
        } else {
            "no result returned by Termux"
        }
        results[id] = out.take(2500)
        latches[id]?.countDown()
    }
}
