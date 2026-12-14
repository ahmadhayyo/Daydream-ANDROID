package com.hayo.agent

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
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
        val sentences = t.split(Regex("(?<=[.!\u061F?\\n])")).map { it.trim() }.filter { it.isNotEmpty() }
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

    var lang: String = "ar-JO"

    fun listen(quiet: Boolean = false, onResult: (String?) -> Unit) = listenIn(quiet, lang, onResult)

    private fun listenIn(quiet: Boolean, lang: String, onResult: (String?) -> Unit) {
        main.post {
            cancelListening()
            lastError = 0
            if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { lastError = -2; onResult(null); return@post }
            val r = SpeechRecognizer.createSpeechRecognizer(ctx)
            rec = r
            var finished = false
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (!quiet) try { ToneGenerator(AudioManager.STREAM_MUSIC, 70).startTone(ToneGenerator.TONE_PROP_BEEP, 120) } catch (_: Exception) {}
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onResults(results: Bundle?) {
                    if (finished) return
                    finished = true
                    val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    r.destroy(); rec = null
                    onResult(l?.firstOrNull())
                }
                override fun onError(error: Int) {
                    if (finished) return
                    finished = true
                    lastError = error
                    r.destroy(); rec = null
                    if ((error == 12 || error == 13) && lang != "ar-SA") { listenIn(quiet, "ar-SA", onResult); return }
                    onResult(null)
                }
            })
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            }
            r.startListening(i)
        }
    }

    fun listenBlocking(): String? {
        var out: String? = null
        val latch = CountDownLatch(1)
        listen { out = it; latch.countDown() }
        latch.await(30, TimeUnit.SECONDS)
        return out
    }

    fun cancelListening() {
        main.post {
            try { rec?.cancel(); rec?.destroy() } catch (_: Exception) {}
            rec = null
        }
    }

    fun shutdown() {
        stopSpeaking()
        tts?.shutdown()
        cancelListening()
    }
}
