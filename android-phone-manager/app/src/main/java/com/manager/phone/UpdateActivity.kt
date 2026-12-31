package com.manager.phone

import android.app.Activity
import android.app.DownloadManager
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class UpdateActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("phone_manager_updates", MODE_PRIVATE) }
    private var registered = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            if (id == prefs.getLong("download_id", -2L)) finishDownload(id)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = getSharedPreferences("phone_manager", MODE_PRIVATE).getBoolean("dark_theme", false)
        val bg = if (dark) Color.BLACK else Color.WHITE
        val fg = if (dark) Color.WHITE else Color.rgb(17, 17, 17)
        val muted = if (dark) Color.LTGRAY else Color.DKGRAY
        val card = if (dark) Color.rgb(20, 20, 20) else Color.rgb(245, 245, 245)
        val accent = if (dark) Color.WHITE else Color.rgb(17, 17, 17)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(30), dp(22), dp(20))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "تحديث مدير هاتفي"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(0, 0, 0, dp(12))
        })
        root.addView(TextView(this).apply {
            text = "الصق رابط APK للتحديث الجديد. سيُنزل الملف ثم يفتح مثبت أندرويد."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, 0, 0, dp(18))
        })
        val input = EditText(this).apply {
            hint = "https://example.com/update.apk"
            textSize = 14f
            isSingleLine = true
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextColor(fg)
            setHintTextColor(muted)
            background = GradientDrawable().apply {
                setColor(card)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), if (dark) Color.DKGRAY else Color.LTGRAY)
            }
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        root.addView(input, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(TextView(this).apply {
            text = "تنزيل وتثبيت التحديث"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(if (dark) Color.BLACK else Color.WHITE)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = dp(12).toFloat()
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { download(input.text.toString().trim()) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        root.addView(TextView(this).apply {
            text = "رجوع"
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(dp(12), dp(18), dp(12), dp(12))
            setOnClickListener { finish() }
        })
        setContentView(root)
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
        registered = true
    }

    private fun download(url: String) {
        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() ||
            !uri.lastPathSegment.orEmpty().lowercase(Locale.ROOT).endsWith(".apk")) {
            Toast.makeText(this, "أدخل رابط HTTPS مباشر ينتهي بـ .apk", Toast.LENGTH_LONG).show()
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
            Toast.makeText(this, "بدأ التنزيل. ستظهر إشعار عند اكتماله.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر بدء التنزيل. تحقق من الرابط والإنترنت.", Toast.LENGTH_LONG).show()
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
            Toast.makeText(this, "فشل تنزيل ملف التحديث. راجع الرابط.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            prefs.edit().putLong("pending_install_id", id).apply()
            Toast.makeText(this, "اسمح لهذا التطبيق بتثبيت التطبيقات، ثم ارجع إليه.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).setData(Uri.parse("package:$packageName")))
        } else install(id)
    }

    override fun onResume() {
        super.onResume()
        val id = prefs.getLong("pending_install_id", -1L)
        if (id > 0 && (Build.VERSION.SDK_INT < 26 || packageManager.canRequestPackageInstalls())) {
            prefs.edit().remove("pending_install_id").apply()
            install(id)
        }
    }

    private fun install(id: Long) {
        try {
            val uri = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(id)
                ?: throw IllegalStateException("Missing APK")
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر فتح مثبت أندرويد.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        if (registered) try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
}
