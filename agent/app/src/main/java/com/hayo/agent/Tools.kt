package com.hayo.agent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.SmsManager

class Tools(private val ctx: Context) {
    private fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun launch(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    private fun contactNumber(name: String): String? {
        if (!has(Manifest.permission.READ_CONTACTS)) return null
        val c = ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$name%"),
            null
        ) ?: return null
        c.use { if (it.moveToFirst()) return it.getString(0) }
        return null
    }

    private fun resolveNumber(t: String): String? {
        val digits = t.filter { it.isDigit() || it == '+' }
        if (digits.count { it.isDigit() } >= 5) return digits
        return contactNumber(t.trim())
            ?: t.trim().split(" ").firstOrNull { it.length > 1 }?.let { contactNumber(it) }
    }

    fun call(target: String): String {
        val num = resolveNumber(target) ?: return "contact not found: $target (contacts permission may be missing)"
        val uri = Uri.parse("tel:" + Uri.encode(num))
        val i = if (has(Manifest.permission.CALL_PHONE)) Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        return if (launch(i)) "calling $num" else "call failed"
    }

    fun sms(target: String, text: String): String {
        val num = resolveNumber(target) ?: return "contact not found: $target"
        if (!has(Manifest.permission.SEND_SMS)) return "SMS permission is missing"
        return try {
            val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java)
            else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendMultipartTextMessage(num, null, sm.divideMessage(text), null, null)
            "sms sent to $num"
        } catch (e: Exception) {
            "sms failed: ${e.message}"
        }
    }

    fun navigate(dest: String): String {
        val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(dest)))
            .setPackage("com.google.android.apps.maps")
        if (launch(maps)) return "navigation opened (press Start if needed)"
        return if (launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dest))))) "map opened" else "no maps app"
    }

    fun webSearch(q: String): String =
        if (launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))) "search opened" else "failed"

    fun youtube(q: String): String =
        if (launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))))) "youtube search opened" else "failed"

    fun alarm(hour: Int, minute: Int, label: String): String {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (launch(i)) "alarm set for %02d:%02d".format(hour, minute) else "alarm failed"
    }

    fun timer(seconds: Int, label: String): String {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (launch(i)) "timer set for $seconds seconds" else "timer failed"
    }

    fun flashlight(on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                ?: return "no flash available"
            cm.setTorchMode(id, on)
            if (on) "flashlight on" else "flashlight off"
        } catch (e: Exception) {
            "flashlight failed: ${e.message}"
        }
    }

    fun volume(direction: String, level: Int): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        when (direction) {
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "set" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * level.coerceIn(0, 100) / 100), AudioManager.FLAG_SHOW_UI)
            else -> return "bad volume direction"
        }
        return "volume $direction"
    }

    fun answerCall(): String {
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return "answer-calls permission is missing"
        return try {
            ctx.getSystemService(TelecomManager::class.java).acceptRingingCall()
            "call answered"
        } catch (e: Exception) {
            "answer failed: ${e.message}"
        }
    }

    fun endCall(): String {
        if (!has(Manifest.permission.ANSWER_PHONE_CALLS)) return "answer-calls permission is missing"
        return try {
            val ok = ctx.getSystemService(TelecomManager::class.java).endCall()
            if (ok) "call ended" else "no active call"
        } catch (e: Exception) {
            "end failed: ${e.message}"
        }
    }
}
