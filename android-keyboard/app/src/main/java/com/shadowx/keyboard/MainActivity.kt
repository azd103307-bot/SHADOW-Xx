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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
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
