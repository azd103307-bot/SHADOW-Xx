package com.manager.phone

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LauncherActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("phone_manager_updates", MODE_PRIVATE) }
    private var dark = false
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var clock: TextView
    private lateinit var dateView: TextView
    private lateinit var statusView: TextView
    private lateinit var grid: LinearLayout
    private lateinit var updateBanner: TextView
    private var registered = false

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 30000L)
        }
    }

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            if (id == prefs.getLong("download_id", -2L)) finishDownload(id)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = getSharedPreferences("phone_manager", Context.MODE_PRIVATE).getBoolean("dark_theme", false)
        buildUi()
        loadApps()
        updateClock()
        updateStatus()
        checkUpdate()
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
        updateStatus()
        checkUpdate()
        val pending = prefs.getLong("pending_install_id", -1L)
        if (pending > 0 && (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls())) {
            prefs.edit().remove("pending_install_id").apply()
            install(pending)
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        if (registered) try { unregisterReceiver(downloadReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    @Deprecated("Back stays on home")
    override fun onBackPressed() {
        // stay on the home screen
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(bg())
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(10))
        }
        val headCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        clock = TextView(this).apply {
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg())
        }
        dateView = TextView(this).apply {
            textSize = 13f
            setTextColor(muted())
        }
        headCol.addView(clock)
        headCol.addView(dateView)
        header.addView(headCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        statusView = TextView(this).apply {
            textSize = 12f
            setTextColor(muted())
            gravity = Gravity.END
        }
        header.addView(statusView)
        root.addView(header)

        updateBanner = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (dark) Color.BLACK else Color.WHITE)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(accent(), 12)
            visibility = View.GONE
        }
        root.addView(updateBanner, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(14), 0, dp(14), dp(6)) })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(bg())
        }
        grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(10), dp(6), dp(10), dp(16))
        }
        scroll.addView(grid)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(8), dp(14), dp(10))
            setBackgroundColor(cardBg())
        }
        bottom.addView(bottomButton("⚙ الإعدادات") { startActivity(Intent(Settings.ACTION_SETTINGS)) },
            LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        bottom.addView(bottomButton("▦ مدير هاتفي") {
            startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
        root.addView(bottom)

        setContentView(root)
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(downloadReceiver, filter, Context.RECEIVER_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(downloadReceiver, filter)
        }
        registered = true
    }

    private fun bottomButton(text: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(fg())
            background = rounded(accentSoft(), 14)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun loadApps() {
        grid.removeAllViews()
        val pm = packageManager
        val list = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(pm).toString() }

        var row: LinearLayout? = null
        var col = 0
        for (ri in list) {
            if (col == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                }
                grid.addView(row, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ))
            }
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener {
                    try {
                        startActivity(Intent().setClassName(
                            ri.activityInfo.packageName, ri.activityInfo.name
                        ))
                    } catch (_: Exception) {
                        Toast.makeText(this@LauncherActivity, "تعذر فتح التطبيق", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            val icon = ImageView(this).apply {
                setImageDrawable(ri.loadIcon(pm))
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            }
            val name = TextView(this).apply {
                text = ri.loadLabel(pm).toString()
                textSize = 11f
                setTextColor(fg())
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(4), 0, 0)
            }
            item.addView(icon)
            item.addView(name)
            row?.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            col = (col + 1) % 4
        }
    }

    private fun updateClock() {
        val now = Date()
        clock.text = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now)
        dateView.text = SimpleDateFormat("EEEE، d MMMM", Locale.forLanguageTag("ar")).format(now)
    }

    private fun updateStatus() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        var online = false
        if (cm != null) {
            val net = cm.activeNetwork
            val caps = if (net != null) cm.getNetworkCapabilities(net) else null
            online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
        val batteryText = if (level >= 0) "🔋 $level%" else ""
        statusView.text = batteryText + " · " + (if (online) "متصل" else "غير متصل")
    }

    private fun installedBuild(): Int {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
            else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun checkUpdate() {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_check", 0L) < 24L * 3600L * 1000L) return
        prefs.edit().putLong("last_check", now).apply()
        Thread {
            var latestNum = -1
            var url: String? = null
            try {
                val conn = URL("https://api.github.com/repos/azd103307-bot/SHADOW-Xx/releases?per_page=30")
                    .openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                val body = conn.inputStream.bufferedReader().readText()
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val rel = arr.getJSONObject(i)
                    val tag = rel.optString("tag_name")
                    if (!tag.startsWith("phone-manager-build-")) continue
                    val num = tag.substringAfterLast('-').toIntOrNull() ?: continue
                    if (num > latestNum) {
                        val assets = rel.optJSONArray("assets")
                        if (assets != null && assets.length() > 0) {
                            latestNum = num
                            url = assets.getJSONObject(0).optString("browser_download_url")
                        }
                    }
                }
            } catch (_: Exception) {
            }
            val foundNum = latestNum
            val foundUrl = url
            val installed = installedBuild()
            handler.post {
                if (foundNum > installed && !foundUrl.isNullOrEmpty()) showUpdate(foundNum, foundUrl)
            }
        }.start()
    }

    private fun showUpdate(build: Int, url: String) {
        updateBanner.text = "⬇ يوجد تحديث جديد (بناء $build) — اضغط للتثبيت"
        updateBanner.visibility = View.VISIBLE
        updateBanner.setOnClickListener {
            Toast.makeText(this, "بدأ تنزيل التحديث…", Toast.LENGTH_SHORT).show()
            downloadUpdate(url)
        }
    }

    private fun downloadUpdate(url: String) {
        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        if (uri == null || uri.scheme != "https") {
            Toast.makeText(this, "رابط التحديث غير صالح", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val req = DownloadManager.Request(uri)
                .setTitle("تحديث مدير هاتفي")
                .setDescription("جارٍ تنزيل التحديث")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "phone-manager-update.apk")
            val id = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            prefs.edit().putLong("download_id", id).apply()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر بدء التنزيل", Toast.LENGTH_SHORT).show()
        }
    }

    private fun finishDownload(id: Long) {
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val c = dm.query(DownloadManager.Query().setFilterById(id))
        val ok = try {
            c != null && c.moveToFirst() &&
                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL
        } catch (_: Exception) { false } finally { c?.close() }
        prefs.edit().remove("download_id").apply()
        if (!ok) {
            Toast.makeText(this, "فشل تنزيل التحديث", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            prefs.edit().putLong("pending_install_id", id).apply()
            Toast.makeText(this, "اسمح لهذا التطبيق بتثبيت التطبيقات ثم ارجع", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).setData(Uri.parse("package:$packageName")))
        } else install(id)
    }

    private fun install(id: Long) {
        try {
            val uri = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(id)
                ?: throw IllegalStateException("Missing APK")
            startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح مثبت أندرويد", Toast.LENGTH_SHORT).show()
        }
    }

    private fun bg(): Int = parse(if (dark) "#000000" else "#FFFFFF")
    private fun cardBg(): Int = parse(if (dark) "#141414" else "#FFFFFF")
    private fun fg(): Int = parse(if (dark) "#FFFFFF" else "#111111")
    private fun muted(): Int = parse(if (dark) "#AAAAAA" else "#666666")
    private fun accent(): Int = parse(if (dark) "#FFFFFF" else "#111111")
    private fun accentSoft(): Int = parse(if (dark) "#262626" else "#EEEEEE")
    private fun parse(value: String): Int = Color.parseColor(value)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun rounded(fill: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(fill); cornerRadius = dp(radius).toFloat() }
}
