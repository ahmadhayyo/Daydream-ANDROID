package com.hayo.agent

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Voice(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    @Volatile var ttsStatus = "initializing"
    @Volatile var lastError = 0
    private val pending = HashMap<String, () -> Unit>()
    private var rec: SpeechRecognizer? = null
    private val sp = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val traceBuf = StringBuilder()

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                var lr = tts?.setLanguage(Locale("ar")) ?: -2
                if (lr < 0) lr = tts?.setLanguage(Locale("ar", "SA")) ?: -2
                ttsStatus = if (lr >= 0) "OK (Arabic voice available)" else "NO ARABIC VOICE (code $lr): install Arabic voice in Settings > General management > Text-to-speech"
                tts?.setSpeechRate(0.95f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { finish(utteranceId) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { finish(utteranceId) }
                })
                ttsReady = true
            } else {
                ttsStatus = "TTS engine failed to start (status $status)"
            }
        }
    }

    private fun finish(id: String?) {
        if (id == null) return
        val cb = synchronized(pending) { pending.remove(id) }
        if (cb != null) main.post { cb() }
    }

    fun speak(text: String, done: (() -> Unit)? = null) {
        if (!ttsReady || text.isBlank()) { if (done != null) main.post { done() }; return }
        val parts = chunk(text)
        for ((i, p) in parts.withIndex()) {
            val id = UUID.randomUUID().toString()
            if (done != null && i == parts.lastIndex) synchronized(pending) { pending[id] = done }
            tts?.speak(p, TextToSpeech.QUEUE_ADD, null, id)
        }
    }

    private fun chunk(t: String): List<String> {
        val sentences = t.split(Regex("(?<=[.!؟?\\n])")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (s in sentences) {
            if (cur.length + s.length > 280 && cur.isNotEmpty()) { out.add(cur.toString()); cur.clear() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(s)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return if (out.isEmpty()) listOf(t) else out
    }

    fun speakAndWait(text: String) {
        if (text.isBlank()) return
        val latch = CountDownLatch(1)
        speak(text) { latch.countDown() }
        latch.await(40, TimeUnit.SECONDS)
    }

    fun stopSpeaking() {
        tts?.stop()
        synchronized(pending) { pending.clear() }
    }

    // ---------------- speech recognition with engine fallback ----------------

    private class Eng(val name: String, val comp: ComponentName?, val onDevice: Boolean = false)

    private val engines: List<Eng> by lazy {
        val out = ArrayList<Eng>()
        val comps = try {
            ctx.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
        } catch (_: Exception) { emptyList() }
        comps.filter { it.packageName.startsWith("com.google") }.forEach { out.add(Eng(it.flattenToShortString(), it)) }
        out.add(Eng("system-default", null))
        if (Build.VERSION.SDK_INT >= 33) {
            try { if (SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) out.add(Eng("on-device", null, true)) } catch (_: Exception) {}
        }
        comps.filter { !it.packageName.startsWith("com.google") }.forEach { out.add(Eng(it.flattenToShortString(), it)) }
        out
    }

    fun engineNames(): String = engines.joinToString(" | ") { it.name }

    fun trace(): String = synchronized(traceBuf) { traceBuf.toString() }

    private fun tr(m: String) {
        synchronized(traceBuf) {
            traceBuf.append(m).append('\n')
            if (traceBuf.length > 3000) traceBuf.delete(0, traceBuf.length - 3000)
        }
    }

    private fun preferredIndex(): Int {
        val n = sp.getString("engine", null) ?: return 0
        val i = engines.indexOfFirst { it.name == n }
        return if (i < 0) 0 else i
    }

    private fun confirmed(): Boolean = sp.getString("engine", null) != null

    var lang: String
        get() = sp.getString("lang", "ar-JO") ?: "ar-JO"
        set(v) { sp.edit().putString("lang", v).apply() }

    @Volatile private var session = 0

    fun listen(quiet: Boolean = false, onResult: (String?) -> Unit) {
        lastError = 0
        val g = ++session
        main.post { if (g == session) listenIn(quiet, lang, onResult, preferredIndex(), 0, g) }
    }

    private fun destroyRec() {
        try { rec?.cancel() } catch (_: Exception) {}
        try { rec?.destroy() } catch (_: Exception) {}
        rec = null
    }

    // runs on main thread
    private fun listenIn(quiet: Boolean, lng: String, onResult: (String?) -> Unit, idx: Int, tried: Int, g: Int) {
        if (g != session) return
        destroyRec()
        if (tried >= engines.size || engines.isEmpty()) {
            if (lastError == 0) lastError = -1
            tr("all engines failed")
            onResult(null)
            return
        }
        val i = idx % engines.size
        val e = engines[i]
        val r = try {
            when {
                e.onDevice && Build.VERSION.SDK_INT >= 31 -> SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                e.comp != null -> SpeechRecognizer.createSpeechRecognizer(ctx, e.comp)
                else -> SpeechRecognizer.createSpeechRecognizer(ctx)
            }
        } catch (ex: Exception) {
            tr("${e.name}: create failed ${ex.message}")
            listenIn(quiet, lng, onResult, i + 1, tried + 1, g)
            return
        }
        rec = r
        var finished = false
        var ready = false
        tr("try ${e.name} lang=$lng")

        fun next(code: Int, why: String) {
            if (finished || g != session) return
            finished = true
            lastError = code
            tr("${e.name}: $why")
            try { r.cancel(); r.destroy() } catch (_: Exception) {}
            if (rec === r) rec = null
            listenIn(quiet, lng, onResult, i + 1, tried + 1, g)
        }

        fun done(text: String?) {
            if (finished || g != session) return
            finished = true
            try { r.destroy() } catch (_: Exception) {}
            if (rec === r) rec = null
            if (!text.isNullOrBlank()) {
                sp.edit().putString("engine", e.name).apply()
                if (lng != lang) lang = lng
                tr("${e.name}: OK")
            }
            onResult(text)
        }

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                ready = true
                tr("${e.name}: ready")
                if (!quiet) try { ToneGenerator(AudioManager.STREAM_MUSIC, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 120) } catch (_: Exception) {}
            }
            override fun onBeginningOfSpeech() { tr("${e.name}: speech began") }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { tr("${e.name}: speech ended") }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                if (finished) return
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank()) {
                    if (!confirmed()) next(-3, "empty result") else { lastError = 7; done(null) }
                } else done(t)
            }
            override fun onError(error: Int) {
                if (finished) return
                if ((error == 12 || error == 13) && lng != "ar-SA") {
                    finished = true
                    tr("${e.name}: language $lng unsupported, trying ar-SA")
                    try { r.destroy() } catch (_: Exception) {}
                    if (rec === r) rec = null
                    listenIn(quiet, "ar-SA", onResult, i, tried, g)
                    return
                }
                if ((error == 6 || error == 7) && confirmed()) {
                    lastError = error
                    tr("${e.name}: no speech (error $error)")
                    done(null)
                    return
                }
                next(error, "error $error")
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lng)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lng)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
        }
        try {
            r.startListening(intent)
        } catch (ex: Exception) {
            next(-5, "start failed ${ex.message}")
            return
        }
        main.postDelayed({ if (!finished && !ready) next(-1, "not ready after 6s") }, 6000)
        main.postDelayed({ if (!finished) next(-4, "no answer after 25s") }, 25000)
    }

    fun listenBlocking(): String? {
        var out: String? = null
        val latch = CountDownLatch(1)
        listen { out = it; latch.countDown() }
        latch.await(120, TimeUnit.SECONDS)
        return out
    }

    fun cancelListening() {
        session++
        main.post { destroyRec() }
    }

    fun shutdown() {
        stopSpeaking()
        tts?.shutdown()
        cancelListening()
    }
}
