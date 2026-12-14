package com.hayo.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class Snap(val pkg: String, val text: String, val nodes: List<AccessibilityNodeInfo>)

class AgentService : AccessibilityService() {
    companion object {
        @Volatile var instance: AgentService? = null
        private const val BLUE = 0xCC2E5BD9.toInt()
        private const val ORANGE = 0xCCD9822E.toInt()
        private const val GREEN = 0xCC2E9B4E.toInt()
    }

    private lateinit var voice: Voice
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private var bubble: TextView? = null
    private var wm: WindowManager? = null
    @Volatile private var busy = false
    private val cancel = AtomicBoolean(false)
    private val memory = ArrayList<String>()
    private val bg = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = Prefs(this)
        voice = Voice(this)
        addBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        try { bubble?.let { wm?.removeView(it) } } catch (_: Exception) {}
        voice.shutdown()
        super.onDestroy()
    }

    fun log(m: String) { Log.d("VoiceAgent", m) }

    fun toast(m: String) { main.post { Toast.makeText(this, m, Toast.LENGTH_LONG).show() } }

    val tools by lazy { Tools(this) }

    fun isBusy(): Boolean = busy

    fun screenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return Pair(dm.widthPixels, dm.heightPixels)
    }

    fun handleWake(rest: String) {
        main.post {
            if (busy) return@post
            if (prefs.apiKey.isEmpty()) {
                voice.speak("لم يُدخَل مفتاح الذكاء الاصطناعي بعد.")
                return@post
            }
            busy = true
            cancel.set(false)
            if (rest.length > 2) {
                runTask(rest)
            } else {
                setBubble("🎧", ORANGE)
                voice.listen { text ->
                    if (text.isNullOrBlank()) { busy = false; setBubble("🎤", BLUE) } else runTask(text)
                }
            }
        }
    }

    private fun isEnd(t: String): Boolean {
        val s = t.trim()
        return s == "لا" || s.startsWith("لا ") || s.startsWith("شكر") || s.contains("انتهيت") || s.contains("كفى") ||
            s.contains("خلاص") || s.startsWith("توقف") || s.contains("ما في شي") || s.contains("لا شيء")
    }

    private fun addBubble() {
        val w = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = w
        val dp = resources.displayMetrics.density
        val size = (78 * dp).toInt()
        val tv = TextView(this).apply {
            text = "🎤"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(BLUE) }
            contentDescription = "مساعدي. اضغط للتحدث"
            setOnClickListener { startListening() }
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        lp.x = (8 * dp).toInt()
        w.addView(tv, lp)
        bubble = tv
    }

    private fun setBubble(label: String, color: Int) {
        main.post {
            bubble?.text = label
            (bubble?.background as? GradientDrawable)?.setColor(color)
        }
    }

    fun startListening() {
        main.post {
            if (busy) { cancelAll(); return@post }
            if (prefs.apiKey.isEmpty()) {
                voice.speak("لم يُدخَل مفتاح الذكاء الاصطناعي بعد. اطلب من ابنك إدخاله من تطبيق مساعدي.")
                return@post
            }
            busy = true
            cancel.set(false)
            setBubble("🎧", ORANGE)
            voice.listen { text ->
                if (text.isNullOrBlank()) {
                    busy = false
                    setBubble("🎤", BLUE)
                    toast("لم يُلتقط كلام (رمز الخطأ ${voice.lastError}). TTS: ${voice.ttsStatus}")
                    voice.speak("لم أسمعك، حاول مرة أخرى.")
                } else {
                    runTask(text)
                }
            }
        }
    }

    private fun runTask(text: String) {
        setBubble("⏳", GREEN)
        bg.execute {
            var task: String? = text
            var turns = 0
            while (task != null && !cancel.get() && turns < 12) {
                turns++
                val ag = Agent(this, voice, prefs, cancel, ArrayList(memory))
                try {
                    ag.run(task)
                } catch (e: Exception) {
                    log("agent crash: ${e.message}")
                    toast("خطأ: ${e.message}")
                    voice.speakAndWait("حدث خطأ غير متوقع.")
                }
                memory.add("User: $task")
                if (ag.lastSay.isNotBlank()) memory.add("Assistant: ${ag.lastSay.take(400)}")
                while (memory.size > 12) memory.removeAt(0)
                if (cancel.get()) break
                setBubble("🎧", ORANGE)
                if (!ag.askedQuestion) voice.speakAndWait("هل تريد شيئًا آخر؟")
                val next = voice.listenBlocking()
                task = if (next.isNullOrBlank() || isEnd(next)) null else next
                if (task != null) setBubble("⏳", GREEN)
            }
            busy = false
            setBubble("🎤", BLUE)
        }
    }

    fun cancelAll() {
        cancel.set(true)
        voice.stopSpeaking()
        voice.cancelListening()
        busy = false
        setBubble("🎤", BLUE)
        voice.speak("توقفت.")
    }

    fun installedAppLabels(): List<String> {
        val pm = packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0).map { it.loadLabel(pm).toString() }.distinct().sorted().take(90)
    }

    fun observe(): Snap {
        val root = rootInActiveWindow ?: return Snap("?", "(screen not available)", emptyList())
        val nodes = ArrayList<AccessibilityNodeInfo>()
        val sb = StringBuilder()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (nodes.size >= 160 || depth > 30) return
            if (n.isVisibleToUser) {
                val label = (n.text?.toString() ?: n.contentDescription?.toString() ?: n.hintText?.toString() ?: "")
                    .trim().replace("\n", " ").take(80)
                val interesting = label.isNotEmpty() || n.isClickable || n.isEditable || n.isScrollable || n.isCheckable
                if (interesting) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    val idx = nodes.size
                    nodes.add(n)
                    sb.append('[').append(idx).append("] ")
                        .append(n.className?.toString()?.substringAfterLast('.') ?: "View")
                        .append(" \"").append(label).append('"')
                    if (n.isClickable) sb.append(" click")
                    if (n.isEditable) sb.append(" edit")
                    if (n.isScrollable) sb.append(" scroll")
                    if (n.isCheckable) sb.append(if (n.isChecked) " checked" else " unchecked")
                    if (n.isPassword) sb.append(" PASSWORD")
                    sb.append(" (").append(r.centerX()).append(',').append(r.centerY()).append(")\n")
                }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        return Snap(root.packageName?.toString() ?: "?", sb.toString(), nodes)
    }

    fun screenshotJpeg(): ByteArray? {
        if (Build.VERSION.SDK_INT < 30) return null
        var out: ByteArray? = null
        val latch = CountDownLatch(1)
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        if (hw != null) {
                            val sw = hw.copy(Bitmap.Config.ARGB_8888, false)
                            val s = minOf(1f, 800f / maxOf(sw.width, sw.height))
                            val scaled = if (s < 1f) Bitmap.createScaledBitmap(sw, (sw.width * s).toInt(), (sw.height * s).toInt(), true) else sw
                            val bos = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 55, bos)
                            out = bos.toByteArray()
                        }
                        result.hardwareBuffer.close()
                    } catch (e: Exception) { log("shot: ${e.message}") }
                    latch.countDown()
                }

                override fun onFailure(errorCode: Int) { latch.countDown() }
            })
        } catch (e: Exception) { return null }
        latch.await(4, TimeUnit.SECONDS)
        return out
    }

    fun act(snap: Snap, a: JSONObject): String {
        return try {
            when (a.optString("action")) {
                "tap" -> {
                    val n = snap.nodes.getOrNull(a.optInt("id", -1)) ?: return "no such element"
                    if (clickNode(n, false)) "tapped" else "tap failed"
                }
                "long_press" -> {
                    val n = snap.nodes.getOrNull(a.optInt("id", -1)) ?: return "no such element"
                    if (clickNode(n, true)) "long-pressed" else "long press failed"
                }
                "type" -> {
                    val n = snap.nodes.getOrNull(a.optInt("id", -1)) ?: return "no such element"
                    if (n.isPassword) return "refused: password field, ask the user to type it themselves"
                    setText(n, a.optString("text"), a.optBoolean("submit", false))
                }
                "scroll" -> scroll(a.optString("direction", "down"))
                "back" -> { performGlobalAction(GLOBAL_ACTION_BACK); "back" }
                "home" -> { performGlobalAction(GLOBAL_ACTION_HOME); "home" }
                "recents" -> { performGlobalAction(GLOBAL_ACTION_RECENTS); "recents" }
                "notifications" -> { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); "notifications" }
                "call" -> tools.call(a.optString("contact"))
                "sms" -> tools.sms(a.optString("contact"), a.optString("text"))
                "navigate" -> tools.navigate(a.optString("destination"))
                "web_search" -> tools.webSearch(a.optString("query"))
                "youtube" -> tools.youtube(a.optString("query"))
                "set_alarm" -> tools.alarm(a.optInt("hour", 7), a.optInt("minute", 0), a.optString("label", ""))
                "set_timer" -> tools.timer(a.optInt("seconds", 60), a.optString("label", ""))
                "flashlight" -> tools.flashlight(a.optBoolean("on", true))
                "volume" -> tools.volume(a.optString("direction", "up"), a.optInt("level", 50))
                "answer_call" -> tools.answerCall()
                "end_call" -> tools.endCall()
                "tap_xy" -> {
                    val p = Path()
                    p.moveTo(a.optDouble("x", 0.0).toFloat(), a.optDouble("y", 0.0).toFloat())
                    if (gesture(p, 60)) "tapped xy" else "tap_xy failed"
                }
                "swipe" -> {
                    val p = Path()
                    p.moveTo(a.optDouble("x", 0.0).toFloat(), a.optDouble("y", 0.0).toFloat())
                    p.lineTo(a.optDouble("x2", 0.0).toFloat(), a.optDouble("y2", 0.0).toFloat())
                    if (gesture(p, a.optLong("ms", 350).coerceIn(80, 1500))) "swiped" else "swipe failed"
                }
                "termux" -> tools.termux(a.optString("command"), a.optBoolean("visible", false))
                "open_app" -> openApp(a.optString("app"))
                "open_url" -> openUrl(a.optString("url"))
                "wait" -> {
                    Thread.sleep((a.optDouble("seconds", 1.0).coerceIn(0.2, 5.0) * 1000).toLong())
                    "waited"
                }
                else -> "unknown action"
            }
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private fun clickNode(n: AccessibilityNodeInfo, long: Boolean): Boolean {
        var cur: AccessibilityNodeInfo? = n
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable || (long && cur.isLongClickable)) {
                return cur.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            depth++
        }
        val r = Rect()
        n.getBoundsInScreen(r)
        val p = Path()
        p.moveTo(r.centerX().toFloat(), r.centerY().toFloat())
        return gesture(p, if (long) 700 else 60)
    }

    private fun setText(n: AccessibilityNodeInfo, text: String, submit: Boolean): String {
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Thread.sleep(250)
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        val ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok && submit) {
            Thread.sleep(300)
            if (Build.VERSION.SDK_INT >= 30) n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return if (ok) "typed" else "type failed"
    }

    private fun gesture(path: Path, dur: Long): Boolean {
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, dur)).build()
        val latch = CountDownLatch(1)
        var ok = false
        val posted = dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { ok = true; latch.countDown() }
            override fun onCancelled(gestureDescription: GestureDescription?) { latch.countDown() }
        }, main)
        if (!posted) return false
        latch.await(3, TimeUnit.SECONDS)
        return ok
    }

    private fun scroll(dir: String): String {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val p = Path()
        when (dir) {
            "down" -> { p.moveTo(w / 2, h * 0.72f); p.lineTo(w / 2, h * 0.28f) }
            "up" -> { p.moveTo(w / 2, h * 0.28f); p.lineTo(w / 2, h * 0.72f) }
            "left" -> { p.moveTo(w * 0.8f, h / 2); p.lineTo(w * 0.2f, h / 2) }
            "right" -> { p.moveTo(w * 0.2f, h / 2); p.lineTo(w * 0.8f, h / 2) }
            else -> return "bad direction"
        }
        return if (gesture(p, 350)) "scrolled $dir" else "scroll failed"
    }

    private fun openApp(name: String): String {
        val pm = packageManager
        val direct = pm.getLaunchIntentForPackage(name)
        if (direct != null) {
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(direct)
            return "opened $name"
        }
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val q = name.trim().lowercase()
        val m = list.firstOrNull { it.loadLabel(pm).toString().lowercase() == q }
            ?: list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: list.firstOrNull { q.contains(it.loadLabel(pm).toString().lowercase()) }
            ?: return "app not found: $name"
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(m.activityInfo.packageName, m.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        return "opened ${m.loadLabel(pm)}"
    }

    private fun openUrl(url: String): String {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        return "opened url"
    }
}
