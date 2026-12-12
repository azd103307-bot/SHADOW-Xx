package com.man0.hourly

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private var waitingForAlarmPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(44), dp(28), dp(32))
            setBackgroundColor(0xFFF5F6FA.toInt())
        }
        val title = TextView(this).apply {
            text = "man0"
            textSize = 38f
            setTextColor(0xFF17233B.toInt())
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = "اهتزازة واحدة عند بداية كل ساعة"
            textSize = 17f
            setTextColor(0xFF4F5D75.toInt())
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            textSize = 17f
            setTextColor(0xFF17233B.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(34), 0, dp(22))
        }
        val note = TextView(this).apply {
            text = "يعمل في الخلفية، ويعيد ضبط التنبيه بعد إعادة تشغيل الهاتف. لا يصدر أي صوت."
            textSize = 14f
            setTextColor(0xFF65718A.toInt())
            gravity = Gravity.CENTER
        }
        val enableButton = Button(this).apply {
            text = "تفعيل الاهتزاز الساعي"
            isAllCaps = false
            setOnClickListener { enableHourlyVibration() }
        }
        val disableButton = Button(this).apply {
            text = "إيقاف الاهتزاز"
            isAllCaps = false
            setOnClickListener {
                waitingForAlarmPermission = false
                HourlyAlarmScheduler.setEnabled(this@MainActivity, false)
                HourlyAlarmScheduler.cancel(this@MainActivity)
                refreshStatus()
            }
        }
        page.addView(title, matchWrap())
        page.addView(subtitle, matchWrap())
        page.addView(statusText, matchWrap().apply { topMargin = dp(20) })
        page.addView(note, matchWrap().apply { bottomMargin = dp(24) })
        page.addView(enableButton, matchWrap().apply { bottomMargin = dp(8) })
        page.addView(disableButton, matchWrap())
        setContentView(page)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (waitingForAlarmPermission) {
            waitingForAlarmPermission = false
            if (HourlyAlarmScheduler.hasExactAlarmAccess(this)) {
                HourlyAlarmScheduler.setEnabled(this, true)
                HourlyAlarmScheduler.scheduleNext(this)
            }
        }
        refreshStatus()
    }

    private fun enableHourlyVibration() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !HourlyAlarmScheduler.hasExactAlarmAccess(this)
        ) {
            waitingForAlarmPermission = true
            val settingsIntent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:$packageName")
            )
            startActivity(settingsIntent)
            return
        }
        HourlyAlarmScheduler.setEnabled(this, true)
        HourlyAlarmScheduler.scheduleNext(this)
        refreshStatus()
    }

    private fun refreshStatus() {
        val enabled = HourlyAlarmScheduler.isEnabled(this)
        statusText.text = if (enabled && HourlyAlarmScheduler.hasExactAlarmAccess(this)) {
            "الحالة: مفعّل\nالاهتزاز مرة واحدة عند كل ساعة كاملة."
        } else if (enabled) {
            "الحالة: يحتاج إلى سماح المنبهات الدقيقة من إعدادات الهاتف."
        } else {
            "الحالة: متوقف"
        }
    }

    private fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
