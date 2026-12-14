package com.hayo.agent

import android.content.Context

class Prefs(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("agent", Context.MODE_PRIVATE)

    var provider: String
        get() = p.getString("provider", "gemini") ?: "gemini"
        set(v) { p.edit().putString("provider", v).apply() }

    var apiKey: String
        get() = p.getString("apiKey", "") ?: ""
        set(v) { p.edit().putString("apiKey", v.trim()).apply() }

    var model: String
        get() = p.getString("model", "") ?: ""
        set(v) { p.edit().putString("model", v.trim()).apply() }

    var useShot: Boolean
        get() = p.getBoolean("shot", true)
        set(v) { p.edit().putBoolean("shot", v).apply() }

    var wake: Boolean
        get() = p.getBoolean("wake", false)
        set(v) { p.edit().putBoolean("wake", v).apply() }

    fun effectiveModel(): String =
        if (model.isNotEmpty()) model else if (provider == "claude") "claude-sonnet-5" else "gemini-2.5-flash"
}
