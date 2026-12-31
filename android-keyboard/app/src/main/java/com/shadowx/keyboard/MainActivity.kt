package com.shadowx.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#F2F5FA"))
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        scroll.addView(box)
        setContentView(scroll)

        box.addView(label("كيبورد", 26f, true, "#12161F"))
        box.addView(label("لوحة مفاتيح عربية وإنجليزية: مفاتيح ثلاثية الأبعاد، ثيمات، إيموجي واقتراحات", 14f, false, "#5B6577"))

        box.addView(button("1) تفعيل الكيبورد من الإعدادات") {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (_: Exception) {
            }
        })
        box.addView(button("2) اختيار «كيبورد» كلوحة مفاتيح") {
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            } catch (_: Exception) {
            }
        })

        box.addView(label("تجربة", 18f, true, "#12161F"))
        val edit = EditText(this).apply {
            hint = "اكتب هنا لتجربة الكيبورد..."
            textSize = 18f
            setTextColor(if (Prefs.blueLetters(this@MainActivity)) Color.parseColor("#1E7FE0") else Color.parseColor("#12161F"))
            setHintTextColor(Color.parseColor("#8B96A8"))
            minHeight = dp(96)
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#D5DCE8"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        box.addView(edit)

        box.addView(label("الثيم", 18f, true, "#12161F"))
        val group = RadioGroup(this)
        for (i in Themes.all.indices) {
            val rb = RadioButton(this)
            rb.id = 1000 + i
            rb.text = Themes.all[i].name
            rb.textSize = 16f
            group.addView(rb)
        }
        group.check(1000 + Prefs.theme(this))
        group.setOnCheckedChangeListener { _, checkedId ->
            val idx = checkedId - 1000
            if (idx in Themes.all.indices) Prefs.setTheme(this, idx)
        }
        box.addView(group)

        box.addView(label("خلفية الكيبورد", 18f, true, "#12161F"))
        val bgs = listOf(
            "افتراضي" to 0,
            "أسود" to 0xFF000000.toInt(),
            "رمادي" to 0xFF2B2F38.toInt(),
            "أبيض" to 0xFFF2F5FA.toInt(),
            "أزرق" to 0xFF0B3A6B.toInt(),
            "أخضر" to 0xFF0D4B2E.toInt(),
            "أحمر" to 0xFF5A1030.toInt(),
            "بنفسجي" to 0xFF3B1E6B.toInt()
        )
        val bgGroup = RadioGroup(this)
        for (i in bgs.indices) {
            val rb = RadioButton(this)
            rb.id = 2000 + i
            rb.text = bgs[i].first
            rb.textSize = 16f
            bgGroup.addView(rb)
        }
        val curBg = Prefs.bgColor(this)
        val bgIdx = bgs.indexOfFirst { it.second == curBg }.let { if (it < 0) 0 else it }
        bgGroup.check(2000 + bgIdx)
        bgGroup.setOnCheckedChangeListener { _, checkedId ->
            val idx = checkedId - 2000
            if (idx in bgs.indices) Prefs.setBgColor(this, bgs[idx].second)
        }
        box.addView(bgGroup)

        box.addView(label("لغة الترجمة", 18f, true, "#12161F"))
        val langs = listOf(
            "en" to "الإنجليزية", "fr" to "الفرنسية", "de" to "الألمانية", "es" to "الإسبانية",
            "it" to "الإيطالية", "pt" to "البرتغالية", "ru" to "الروسية", "zh-CN" to "الصينية",
            "ja" to "اليابانية", "ko" to "الكورية", "tr" to "التركية", "fa" to "الفارسية",
            "ur" to "الأردية", "hi" to "الهندية", "id" to "الإندونيسية", "ms" to "الماليزية",
            "th" to "التايلاندية", "vi" to "الفيتنامية", "nl" to "الهولندية", "pl" to "البولندية",
            "uk" to "الأوكرانية", "ro" to "الرومانية", "el" to "اليونانية", "sv" to "السويدية",
            "da" to "الدنماركية", "fi" to "الفنلندية", "no" to "النرويجية", "cs" to "التشيكية",
            "hu" to "المجرية", "bg" to "البلغارية", "hr" to "الكرواتية", "sr" to "الصربية",
            "sk" to "السلوفاكية", "he" to "العبرية", "sw" to "السواحيلية", "am" to "الأمهرية",
            "bn" to "البنغالية", "ta" to "التاميلية", "te" to "التيلوغوية", "ml" to "المالايالامية",
            "fil" to "الفلبينية", "ku" to "الكردية", "so" to "الصومالية", "ha" to "الهوسا",
            "yo" to "اليوروبا", "az" to "الأذربيجانية", "kk" to "الكازاخية", "uz" to "الأوزبكية",
            "tg" to "الطاجيكية", "ar" to "العربية"
        )
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, langs.map { it.second })
        val curLang = Prefs.transLang(this)
        val lIdx = langs.indexOfFirst { it.first == curLang }.let { if (it < 0) 0 else it }
        spinner.setSelection(lIdx)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (position in langs.indices) Prefs.setTransLang(this@MainActivity, langs[position].first)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        box.addView(spinner)

        box.addView(label("الإعدادات", 18f, true, "#12161F"))

        val vib = Switch(this).apply {
            text = "الاهتزاز عند الضغط"
            textSize = 16f
            isChecked = Prefs.vibrate(this@MainActivity)
        }
        vib.setOnCheckedChangeListener { _, on -> Prefs.setVibrate(this@MainActivity, on) }
        box.addView(vib)

        val sound = Switch(this).apply {
            text = "صوت الضغط"
            textSize = 16f
            isChecked = Prefs.sound(this@MainActivity)
        }
        sound.setOnCheckedChangeListener { _, on -> Prefs.setSound(this@MainActivity, on) }
        box.addView(sound)

        val suggest = Switch(this).apply {
            text = "اقتراحات الكلمات"
            textSize = 16f
            isChecked = Prefs.suggestions(this@MainActivity)
        }
        suggest.setOnCheckedChangeListener { _, on -> Prefs.setSuggestions(this@MainActivity, on) }
        box.addView(suggest)

        val blue = Switch(this).apply {
            text = "حروف الكيبورد بالأزرق"
            textSize = 16f
            isChecked = Prefs.blueLetters(this@MainActivity)
        }
        blue.setOnCheckedChangeListener { _, on ->
            Prefs.setBlueLetters(this@MainActivity, on)
            edit.setTextColor(if (on) Color.parseColor("#1E7FE0") else Color.parseColor("#12161F"))
        }
        box.addView(blue)

        box.addView(label("حجم المفاتيح", 16f, true, "#12161F"))
        val seek = SeekBar(this)
        seek.max = 30
        seek.progress = (Prefs.keyHeight(this) - 44).coerceIn(0, 30)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                Prefs.setKeyHeight(this@MainActivity, 44 + progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        box.addView(seek)

        box.addView(
            label(
                "بعد التفعيل: في أي حقل كتابة اسحب شريط الإشعارات واختر «كيبورد»",
                13f, false, "#7A8597"
            )
        )
    }

    private fun label(text: String, size: Float, bold: Boolean, color: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.parseColor(color))
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(12), 0, dp(4))
        }
    }

    private fun button(text: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 16f
            isAllCaps = false
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }
}
