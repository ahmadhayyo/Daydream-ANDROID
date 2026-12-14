package com.hayo.agent

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var keyEdit: EditText
    private lateinit var modelEdit: EditText
    private lateinit var providerBtn: Button
    private var provider = "gemini"

    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        provider = prefs.provider

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(24), px(16), px(32))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        fun text(t: String, size: Float, bold: Boolean = false, color: Int = Color.BLACK): TextView {
            val tv = TextView(this)
            tv.text = t; tv.textSize = size; tv.setTextColor(color)
            if (bold) tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
            tv.setPadding(0, px(8), 0, px(8))
            root.addView(tv)
            return tv
        }

        fun big(label: String, onClick: () -> Unit): Button {
            val b = Button(this)
            b.text = label; b.textSize = 20f; b.minHeight = px(72)
            b.setOnClickListener { onClick() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = px(10)
            root.addView(b, lp)
            return b
        }

        text("مساعدي الصوتي", 30f, true)
        status = text("", 18f)

        big("١) السماح بالميكروفون") {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        big("٢) تفعيل خدمة التحكم بالهاتف") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "اختر «مساعدي – التحكم بالهاتف» ثم فعّله", Toast.LENGTH_LONG).show()
        }
        text("إن كان الزر رماديًا: إعدادات ← التطبيقات ← مساعدي ← ⋮ ← السماح بالإعدادات المقيّدة، ثم أعد المحاولة.", 14f, false, 0xFF555555.toInt())

        text("٣) إعدادات الذكاء الاصطناعي (يدخلها ابنك)", 20f, true)
        providerBtn = big("") {
            provider = if (provider == "gemini") "claude" else "gemini"
            showProvider()
        }
        keyEdit = EditText(this).apply {
            hint = "مفتاح API"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            textSize = 16f
            setText(prefs.apiKey)
        }
        root.addView(keyEdit)
        modelEdit = EditText(this).apply {
            hint = "اسم النموذج (اتركه فارغًا للافتراضي)"
            textSize = 16f
            setText(prefs.model)
        }
        root.addView(modelEdit)
        big("حفظ الإعدادات") {
            prefs.provider = provider
            prefs.apiKey = keyEdit.text.toString()
            prefs.model = modelEdit.text.toString()
            Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show()
            refresh()
        }

        text("٤) التجربة", 20f, true)
        big("ابدأ الاستماع الآن") {
            val s = AgentService.instance
            if (s != null) s.startListening()
            else Toast.makeText(this, "فعّل خدمة التحكم أولًا", Toast.LENGTH_LONG).show()
        }

        text("كيف تناديه دون لمس الشاشة؟", 20f, true)
        text(
            "• قل: «هاي غوغل، افتح مساعدي استماع».\n" +
                "• أو اجعل ضغطة طويلة على الزر الجانبي تفتح تطبيق «مساعدي · استماع»: الإعدادات ← الميزات المتقدمة ← الزر الجانبي ← الضغط مع الاستمرار ← فتح تطبيق.\n" +
                "• أو اضغط الدائرة الزرقاء التي تظهر على حافة الشاشة. اضغطها مرة ثانية لإيقاف أي مهمة.\n\n" +
                "يسألك المساعد دائمًا قبل إرسال رسالة أو اتصال أو شراء أو حذف، فأجبه بـ «نعم» أو «لا».",
            16f
        )

        setContentView(ScrollView(this).apply { addView(root) })
        showProvider()
    }

    private fun showProvider() {
        providerBtn.text = if (provider == "gemini") "المزوّد: Gemini (اضغط للتبديل إلى Claude)" else "المزوّد: Claude (اضغط للتبديل إلى Gemini)"
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val acc = AgentService.instance != null
        val key = prefs.apiKey.isNotEmpty()
        status.text = (if (mic) "✅" else "❌") + " الميكروفون\n" +
            (if (acc) "✅" else "❌") + " خدمة التحكم بالهاتف\n" +
            (if (key) "✅" else "❌") + " مفتاح الذكاء الاصطناعي"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }
}
