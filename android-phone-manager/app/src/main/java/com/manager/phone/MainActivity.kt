package com.manager.phone

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private var selectedPage = 0
    private var darkTheme = false

    private val pageNames = listOf("الرئيسية", "الأدوات", "الجهاز", "الإعدادات")
    private val pageSymbols = listOf("⌂", "▦", "◉", "⚙")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        darkTheme = getSharedPreferences("phone_manager", Context.MODE_PRIVATE)
            .getBoolean("dark_theme", false)
        applySystemBars()
        buildShell()
        showPage(0)
    }

    private fun applySystemBars() {
        val background = if (darkTheme) parse("#000000") else parse("#FFFFFF")
        window.statusBarColor = background
        window.navigationBarColor = background
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            var flags = window.decorView.systemUiVisibility
            flags = if (darkTheme) {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags = if (darkTheme) {
                    flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                } else {
                    flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
            }
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(bg())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(16), dp(22), dp(14))
            setBackgroundColor(bg())
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        titleRow.addView(label("مدير هاتفي", 23f, strong = true, tint = fg()),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val updateButton = TextView(this).apply {
            text = "↻ تحديث"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (darkTheme) Color.BLACK else Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(9), dp(13), dp(9))
            background = rounded(accent(), 14)
            setOnClickListener { startActivity(Intent(this@MainActivity, UpdateActivity::class.java)) }
        }
        titleRow.addView(updateButton)
        header.addView(titleRow)
        val subtitle = label("كل أدوات جهازك في مكان واحد", 13f, tint = muted())
        subtitle.setPadding(0, dp(3), 0, 0)
        header.addView(subtitle)
        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setBackgroundColor(bg())
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(5), dp(18), dp(22))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(7), dp(8), dp(8))
            setBackgroundColor(cardBg())
            elevation = dp(10).toFloat()
        }
        root.addView(bottomBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(66)
        ))
        setContentView(root)
    }

    private fun showPage(index: Int) {
        selectedPage = index
        content.removeAllViews()
        content.setBackgroundColor(bg())
        when (index) {
            0 -> buildHome()
            1 -> buildTools()
            2 -> buildDevice()
            else -> buildSettings()
        }
        buildBottomBar()
    }

    private fun buildHome() {
        addHeading("نظرة عامة", "معلومات أساسية عن هاتفك، بدون تعقيد.")

        val battery = batteryInfo()
        val storage = storageInfo()
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(parse("#222222"), parse("#000000"))
            ).apply { cornerRadius = dp(24).toFloat() }
            elevation = dp(3).toFloat()
        }
        hero.addView(label("لوحة هاتفك", 14f, tint = parse("#EAEAEA")))
        hero.addView(label(
            if (battery.first >= 0) battery.first.toString() + "% شحن البطارية" else "معلومات البطارية غير متاحة",
            25f, strong = true, tint = Color.WHITE
        ).apply { setPadding(0, dp(7), 0, dp(3)) })
        hero.addView(label(battery.second, 13f, tint = parse("#E0E0E0")))
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = battery.first.coerceAtLeast(0)
            progressTintList = android.content.res.ColorStateList.valueOf(parse("#FFFFFF"))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(parse("#66FFFFFF"))
        }
        val progressParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(7)
        )
        progressParams.topMargin = dp(15)
        hero.addView(progress, progressParams)
        content.addView(hero, matchWrap().apply { bottomMargin = dp(16) })

        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        stats.addView(statCard("المساحة المتاحة", storage.second, "من مساحة التخزين", "▤"),
            LinearLayout.LayoutParams(0, dp(126), 1f).apply { marginEnd = dp(7) })
        stats.addView(statCard("الاتصال", networkStatus(), "حالة الشبكة الحالية", "⌁"),
            LinearLayout.LayoutParams(0, dp(126), 1f).apply { marginStart = dp(7) })
        content.addView(stats, matchWrap().apply { bottomMargin = dp(18) })

        addSection("اختصارات سريعة")
        val firstRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        firstRow.addView(tile("التخزين", "مساحة الهاتف", "▤") {
            openSetting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        }, weightedTileParams(true))
        firstRow.addView(tile("التطبيقات", "إدارة التطبيقات", "▦") {
            openAppsScreen()
        }, weightedTileParams(false))
        content.addView(firstRow, matchWrap())
        val secondRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        secondRow.addView(tile("البطارية", "إعدادات الطاقة", "ϟ") {
            openSetting(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }, weightedTileParams(true))
        secondRow.addView(tile("الشبكة", "الواي فاي والإنترنت", "⌁") {
            openSetting(Settings.ACTION_WIFI_SETTINGS)
        }, weightedTileParams(false))
        content.addView(secondRow, matchWrap().apply { topMargin = dp(10) })

        addFootnote("تُعرض البيانات التي يسمح أندرويد للتطبيق بقراءتها فقط. لا توجد نتائج سرعة أو تنظيف وهمية.")
    }

    private fun buildTools() {
        addHeading("الأدوات", "اختصارات مباشرة إلى إعدادات أندرويد.")
        addAction("كل التطبيقات", "اعرض جميع التطبيقات المثبتة، وابحث عنها وافتحها أو اعرض معلوماتها.", "▦") {
            openAppsScreen()
        }
        addAction("مساحة التخزين", "راجع المساحة المستخدمة والمتاحة من إعدادات الهاتف.", "▤") {
            openSetting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        }
        addAction("البطارية والطاقة", "افتح إعدادات البطارية وتوفير الطاقة.", "ϟ") {
            openSetting(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
        addAction("اتصال الشبكة", "افتح إعدادات Wi-Fi والاتصال.", "⌁") {
            openSetting(Settings.ACTION_WIFI_SETTINGS)
        }
        addAction("إعدادات الهاتف", "انتقل إلى إعدادات النظام العامة.", "⚙") {
            openSetting(Settings.ACTION_SETTINGS)
        }
        addSection("تنظيف آمن")
        addAction("حذف الملفات المؤقتة الخاصة بالتطبيق", "يحذف ذاكرة التخزين المؤقت لهذا التطبيق فقط، ولا يلمس ملفاتك أو بيانات التطبيقات الأخرى.", "✦") {
            confirmClearOwnCache()
        }
        addFootnote("لا يستطيع التطبيق العادي حذف ذاكرة التطبيقات الأخرى أو تفريغ ذاكرة RAM بالقوة. هذه القيود يفرضها نظام أندرويد.")
    }

    private fun buildDevice() {
        addHeading("معلومات الجهاز", "تفاصيل يقرأها التطبيق مباشرة من النظام.")
        val storage = storageInfo()
        val battery = batteryInfo()
        addInfoRow("الشركة المصنّعة", Build.MANUFACTURER)
        addInfoRow("طراز الهاتف", Build.MODEL)
        addInfoRow("إصدار أندرويد", "Android " + Build.VERSION.RELEASE)
        addInfoRow("مستوى API", Build.VERSION.SDK_INT.toString())
        addInfoRow("مستوى البطارية", if (battery.first >= 0) battery.first.toString() + "%" else "غير متاح")
        addInfoRow("حالة الشحن", battery.second)
        addInfoRow("الشبكة", networkStatus())
        addInfoRow("إجمالي التخزين", storage.first)
        addInfoRow("المساحة المتاحة", storage.second)
        addSection("مركز إعدادات الجهاز")
        addAction("فتح معلومات الهاتف", "اعرض معلومات إضافية من إعدادات النظام.", "◉") {
            openSetting(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
    }

    private fun buildSettings() {
        addHeading("الإعدادات", "تحكم بمظهر التطبيق وطريقة استخدامه.")
        addAction(
            if (darkTheme) "تفعيل المظهر الفاتح" else "تفعيل المظهر الداكن",
            "غيّر ألوان التطبيق لتناسب استخدامك.", "◐"
        ) {
            darkTheme = !darkTheme
            getSharedPreferences("phone_manager", Context.MODE_PRIVATE)
                .edit().putBoolean("dark_theme", darkTheme).apply()
            recreate()
        }
        addAction("تحديث المعلومات", "إعادة قراءة البطارية والتخزين والاتصال.", "⟳") {
            showPage(0)
            Toast.makeText(this, "تم تحديث المعلومات", Toast.LENGTH_SHORT).show()
        }
        addAction("إعدادات التطبيق", "افتح صفحة أذونات وإعدادات مدير هاتفي.", "⚙") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            intent.data = android.net.Uri.parse("package:" + packageName)
            startActivity(intent)
        }
        addSection("الخصوصية")
        addFootnote("يعمل مدير هاتفي محلياً. لا يحتاج إلى حساب أو تسجيل دخول، ولا يرسل معلومات جهازك إلى خادم.")
        addFootnote("يطلب التطبيق صلاحية حالة الشبكة فقط لعرض الاتصال. لا يطلب الوصول إلى الصور أو جهات الاتصال أو الرسائل.")
        addSection("حول التطبيق")
        addInfoRow("اسم التطبيق", "مدير هاتفي")
        addInfoRow("الإصدار", "1.0.0")
        addInfoRow("طريقة التشغيل", "محلي على الجهاز")
    }

    private fun buildBottomBar() {
        bottomBar.removeAllViews()
        for (i in pageNames.indices) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                isClickable = true
                isFocusable = true
                setPadding(dp(4), dp(3), dp(4), dp(3))
                background = rounded(if (selectedPage == i) accentSoft() else cardBg(), 15)
                setOnClickListener { showPage(i) }
            }
            val icon = label(pageSymbols[i], 20f, strong = true,
                tint = if (selectedPage == i) accent() else muted(), center = true)
            val name = label(pageNames[i], 11f, strong = selectedPage == i,
                tint = if (selectedPage == i) accent() else muted(), center = true)
            item.addView(icon)
            item.addView(name)
            bottomBar.addView(item, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
    }

    private fun addHeading(title: String, description: String) {
        content.addView(label(title, 21f, strong = true, tint = fg()))
        content.addView(label(description, 13f, tint = muted()).apply {
            setPadding(0, dp(5), 0, dp(16))
        })
    }

    private fun addSection(title: String) {
        content.addView(label(title, 15f, strong = true, tint = fg()).apply {
            setPadding(0, dp(14), 0, dp(9))
        })
    }

    private fun addFootnote(message: String) {
        val note = label(message, 12f, tint = muted())
        note.setPadding(dp(3), dp(13), dp(3), dp(6))
        content.addView(note, matchWrap())
    }

    private fun statCard(title: String, value: String, detail: String, symbol: String): LinearLayout {
        val card = baseCard()
        card.setPadding(dp(14), dp(14), dp(14), dp(14))
        card.addView(label(symbol, 18f, strong = true, tint = accent()))
        card.addView(label(title, 12f, tint = muted()).apply {
            setPadding(0, dp(7), 0, dp(2))
        })
        card.addView(label(value, 18f, strong = true, tint = fg()))
        card.addView(label(detail, 10f, tint = muted()).apply {
            setPadding(0, dp(2), 0, 0)
        })
        return card
    }

    private fun tile(title: String, detail: String, symbol: String, action: () -> Unit): LinearLayout {
        val card = baseCard()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(14), dp(14), dp(14))
        card.addView(label(symbol, 21f, strong = true, tint = accent()))
        card.addView(label(title, 14f, strong = true, tint = fg()).apply {
            setPadding(0, dp(8), 0, dp(2))
        })
        card.addView(label(detail, 11f, tint = muted()))
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener { action() }
        return card
    }

    private fun weightedTileParams(first: Boolean): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, dp(112), 1f).apply {
            if (first) marginEnd = dp(6) else marginStart = dp(6)
        }
    }

    private fun addAction(title: String, detail: String, symbol: String, action: () -> Unit) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(cardBg(), 19, borderColor())
            elevation = dp(1).toFloat()
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        val icon = TextView(this).apply {
            text = symbol
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(accent())
            background = rounded(accentSoft(), 14)
        }
        card.addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), 0, dp(5), 0)
        }
        texts.addView(label(title, 14f, strong = true, tint = fg()))
        texts.addView(label(detail, 11f, tint = muted()).apply {
            setPadding(0, dp(4), 0, 0)
        })
        card.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(label("‹", 22f, tint = muted()))
        content.addView(card, matchWrap().apply { bottomMargin = dp(9) })
    }

    private fun addInfoRow(title: String, value: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(cardBg(), 16, borderColor())
        }
        row.addView(label(title, 13f, tint = muted()),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(label(value, 13f, strong = true, tint = fg(), endAligned = true))
        content.addView(row, matchWrap().apply { bottomMargin = dp(8) })
    }

    private fun baseCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = rounded(cardBg(), 20, borderColor())
            elevation = dp(1).toFloat()
        }
    }

    private fun label(
        value: String,
        size: Float,
        strong: Boolean = false,
        tint: Int = fg(),
        center: Boolean = false,
        endAligned: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(tint)
            typeface = Typeface.create("sans-serif", if (strong) Typeface.BOLD else Typeface.NORMAL)
            gravity = when {
                center -> Gravity.CENTER
                endAligned -> Gravity.END or Gravity.CENTER_VERTICAL
                else -> Gravity.START or Gravity.CENTER_VERTICAL
            }
            textDirection = View.TEXT_DIRECTION_LOCALE
            includeFontPadding = true
        }
    }

    private fun matchWrap(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun rounded(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }
    }

    private fun storageInfo(): Pair<String, String> {
        return try {
            val stats = StatFs(Environment.getDataDirectory().absolutePath)
            val total = stats.totalBytes
            val free = stats.availableBytes
            Pair(formatBytes(total), formatBytes(free))
        } catch (_: Exception) {
            Pair("غير متاح", "غير متاح")
        }
    }

    private fun batteryInfo(): Pair<Int, String> {
        return try {
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent == null) return Pair(-1, "لا تتوفر قراءة البطارية")
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val description = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "البطارية قيد الشحن"
                BatteryManager.BATTERY_STATUS_FULL -> "اكتمل شحن البطارية"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "الهاتف يعمل على البطارية"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "غير موصول بالشاحن"
                else -> "حالة الشحن غير معروفة"
            }
            Pair(percent, description)
        } catch (_: Exception) {
            Pair(-1, "لا تتوفر قراءة البطارية")
        }
    }

    private fun networkStatus(): String {
        return try {
            val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = manager.activeNetwork ?: return "غير متصل"
                val caps = manager.getNetworkCapabilities(network) ?: return "غير متصل"
                when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "متصل عبر Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "متصل ببيانات الهاتف"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "متصل عبر Ethernet"
                    else -> "متصل"
                }
            } else {
                @Suppress("DEPRECATION")
                if (manager.activeNetworkInfo?.isConnected == true) "متصل" else "غير متصل"
            }
        } catch (_: Exception) {
            "غير متاح"
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format(Locale.getDefault(), "%.1f GB", gb)
        } else {
            val mb = bytes / (1024.0 * 1024.0)
            String.format(Locale.getDefault(), "%.0f MB", mb)
        }
    }

    private fun openAppsScreen() {
        try {
            startActivity(Intent(this, AppsActivity::class.java))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح قائمة التطبيقات", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSetting(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "تعذر فتح إعدادات الهاتف", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmClearOwnCache() {
        AlertDialog.Builder(this)
            .setTitle("تنظيف آمن")
            .setMessage("سيحذف هذا الإجراء الملفات المؤقتة التابعة لتطبيق مدير هاتفي فقط. لن يحذف الصور أو التنزيلات أو بيانات تطبيقات أخرى.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("تنظيف") { _, _ -> clearOwnCache() }
            .show()
    }

    private fun clearOwnCache() {
        val before = directorySize(cacheDir)
        try {
            cacheDir.listFiles()?.forEach { file -> file.deleteRecursively() }
            Toast.makeText(
                this,
                "تم حذف " + formatBytes(before) + " من ملفات التطبيق المؤقتة",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر حذف بعض الملفات المؤقتة", Toast.LENGTH_SHORT).show()
        }
        showPage(1)
    }

    private fun directorySize(directory: File): Long {
        var total = 0L
        try {
            directory.walkTopDown().forEach { file ->
                if (file.isFile) total += file.length()
            }
        } catch (_: Exception) {
        }
        return total
    }

    private fun bg(): Int = parse(if (darkTheme) "#000000" else "#FFFFFF")
    private fun cardBg(): Int = parse(if (darkTheme) "#141414" else "#FFFFFF")
    private fun fg(): Int = parse(if (darkTheme) "#FFFFFF" else "#111111")
    private fun muted(): Int = parse(if (darkTheme) "#AAAAAA" else "#666666")
    private fun borderColor(): Int = parse(if (darkTheme) "#333333" else "#E5ECEE")
    private fun accent(): Int = parse(if (darkTheme) "#FFFFFF" else "#111111")
    private fun accentSoft(): Int = parse(if (darkTheme) "#262626" else "#EEEEEE")
    private fun parse(value: String): Int = Color.parseColor(value)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
