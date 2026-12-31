package com.manager.phone

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class AppsActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var count: TextView
    private var apps: List<ApplicationInfo> = emptyList()
    private var dark = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = getSharedPreferences("phone_manager", MODE_PRIVATE).getBoolean("dark_theme", false)
        val bg = color(if (dark) "#000000" else "#FFFFFF")
        val fg = color(if (dark) "#FFFFFF" else "#111111")
        val muted = color(if (dark) "#AAAAAA" else "#666666")
        val card = color(if (dark) "#141414" else "#F5F5F5")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(18), dp(16), dp(10))
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "كل التطبيقات"
            textSize = 22f
            setTextColor(fg)
            typeface = Typeface.DEFAULT_BOLD
        }
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val back = TextView(this).apply {
            text = "رجوع"
            textSize = 14f
            setTextColor(color("#159D91"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { finish() }
        }
        top.addView(back)
        root.addView(top)

        count = TextView(this).apply {
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(5), 0, dp(10))
        }
        root.addView(count)

        val search = EditText(this).apply {
            hint = "ابحث عن تطبيق..."
            textSize = 14f
            isSingleLine = true
            setTextColor(fg)
            setHintTextColor(muted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(card)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), color(if (dark) "#333333" else "#E5E5E5"))
            }
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(50)).apply {
            bottomMargin = dp(10)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        loadApps()
        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                render(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun loadApps() {
        apps = try {
            packageManager.getInstalledApplications(0)
                .filter { (it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0 }
                .sortedBy {
                it.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun render(query: String) {
        list.removeAllViews()
        val q = query.trim().lowercase(Locale.getDefault())
        val filtered = apps.filter {
            it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()).contains(q) ||
                it.packageName.lowercase(Locale.getDefault()).contains(q)
        }
        count.text = "التطبيقات المثبتة: ${filtered.size} تطبيق"
        if (filtered.isEmpty()) {
            val empty = TextView(this).apply {
                text = "لا توجد تطبيقات مطابقة للبحث."
                textSize = 14f
                setTextColor(color(if (dark) "#A8B8BF" else "#71838B"))
                gravity = Gravity.CENTER
                setPadding(0, dp(30), 0, dp(30))
            }
            list.addView(empty)
            return
        }
        filtered.forEach { app ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply {
                    setColor(color(if (dark) "#1B2932" else "#FFFFFF"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(1), color(if (dark) "#2B3B44" else "#E5ECEE"))
                }
            }
            val icon = ImageView(this).apply {
                try { setImageDrawable(app.loadIcon(packageManager)) } catch (_: Exception) {}
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, dp(8), 0)
            }
            val name = TextView(this).apply {
                text = app.loadLabel(packageManager).toString()
                textSize = 14f
                setTextColor(color(if (dark) "#F2F7F8" else "#14232C"))
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            val pkg = TextView(this).apply {
                text = app.packageName
                textSize = 9f
                setTextColor(color(if (dark) "#A8B8BF" else "#71838B"))
                maxLines = 1
            }
            texts.addView(name)
            texts.addView(pkg)
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val open = smallButton("فتح") {
                val launch = packageManager.getLaunchIntentForPackage(app.packageName)
                if (launch != null) {
                    try { startActivity(launch) }
                    catch (_: Exception) { Toast.makeText(this@AppsActivity, "تعذر فتح التطبيق", Toast.LENGTH_SHORT).show() }
                } else {
                    Toast.makeText(this@AppsActivity, "لا يملك هذا التطبيق شاشة تشغيل", Toast.LENGTH_SHORT).show()
                }
            }
            val info = smallButton("معلومات") {
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = android.net.Uri.parse("package:" + app.packageName)
                    })
                } catch (_: Exception) {
                    Toast.makeText(this@AppsActivity, "تعذر فتح معلومات التطبيق", Toast.LENGTH_SHORT).show()
                }
            }
            actions.addView(open)
            actions.addView(info)
            row.addView(actions)
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(7)
            })
        }
    }

    private fun smallButton(textValue: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(if (dark) Color.BLACK else Color.WHITE)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(color(if (dark) "#FFFFFF" else "#111111"))
                cornerRadius = dp(9).toFloat()
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    private fun color(value: String): Int = Color.parseColor(value)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}