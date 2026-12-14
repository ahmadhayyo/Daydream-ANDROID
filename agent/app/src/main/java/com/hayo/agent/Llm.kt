package com.hayo.agent

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Llm {
    fun ask(prefs: Prefs, system: String, user: String, jpeg: ByteArray?): String =
        if (prefs.provider == "claude") claude(prefs, system, user, jpeg) else gemini(prefs, system, user, jpeg)

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000
        c.readTimeout = 70000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        for ((k, v) in headers) c.setRequestProperty(k, v)
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw RuntimeException("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun gemini(prefs: Prefs, system: String, user: String, jpeg: ByteArray?): String {
        val parts = JSONArray().put(JSONObject().put("text", user))
        if (jpeg != null) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                )
            )
        }
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.2))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${prefs.effectiveModel()}:generateContent"
        val res = post(url, mapOf("x-goog-api-key" to prefs.apiKey), body.toString())
        val cand = JSONObject(res).getJSONArray("candidates").getJSONObject(0)
        val ps = cand.getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until ps.length()) sb.append(ps.getJSONObject(i).optString("text"))
        return sb.toString()
    }

    private fun claude(prefs: Prefs, system: String, user: String, jpeg: ByteArray?): String {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", user))
        if (jpeg != null) {
            content.put(
                JSONObject().put("type", "image").put(
                    "source",
                    JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                )
            )
        }
        val body = JSONObject()
            .put("model", prefs.effectiveModel())
            .put("max_tokens", 1024)
            .put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        val res = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to prefs.apiKey, "anthropic-version" to "2023-06-01"),
            body.toString()
        )
        val arr = JSONObject(res).getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until arr.length()) sb.append(arr.getJSONObject(i).optString("text"))
        return sb.toString()
    }
}
