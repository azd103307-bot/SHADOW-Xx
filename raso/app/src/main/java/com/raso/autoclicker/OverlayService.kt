package com.raso.autoclicker

import android.app.*
import android.content.ComponentName
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var radialMenu: View? = null
    private val points = mutableListOf<TapPoint>()
    private val prefs by lazy { getSharedPreferences("raso", MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var loops = 10
    private var speed = 10

    override fun onCreate() {
        super.onCreate()
        val channel = "raso_service"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "RASO controls", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, channel).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("راسو يعمل").build()
        else @Suppress("DEPRECATION") Notification.Builder(this).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("راسو يعمل").build()
        startForeground(7, notification)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        restore()
        showBubble()
    }

    private fun isRASOAccessibilityEnabled(): Boolean {
        val component = ComponentName(this, ClickAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { item ->
            ComponentName.unflattenFromString(item) == component
        }
    }

    private fun startWhenServiceConnected(
        selectedPoints: List<TapPoint>,
        selectedLoops: Int,
        selectedSpeed: Int,
        attemptsLeft: Int = 10
    ) {
        val accessibility = ClickAccessibilityService.instance
        if (accessibility != null) {
            accessibility.play(selectedPoints, selectedLoops, selectedSpeed)
            Toast.makeText(this, "بدأ راسو تنفيذ النقرات", Toast.LENGTH_SHORT).show()
            return
        }
        if (attemptsLeft > 0) {
            mainHandler.postDelayed({
                startWhenServiceConnected(selectedPoints, selectedLoops, selectedSpeed, attemptsLeft - 1)
            }, 300)
        } else {
            Toast.makeText(
                this,
                "إعدادات Android تؤكد تفعيل خدمة راسو، لكن النظام لم يشغّلها. أوقف خدمة راسو من تسهيل الاستخدام ثم فعّلها مجدداً، وبعدها أعد المحاولة.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun restore() {
        loops = prefs.getInt("loops", 10).coerceIn(1, 100000)
        speed = prefs.getInt("speed", 10)
        try {
            val a = JSONArray(prefs.getString("points", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                points.add(TapPoint(o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optLong("delay", 0)))
            }
        } catch (_: Exception) { points.clear() }
    }

    private fun persist() {
        val a = JSONArray()
        points.forEach { a.put(JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("delay", it.delayMs)) }
        prefs.edit().putString("points", a.toString()).putInt("loops", loops).putInt("speed", speed).apply()
    }

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; x = prefs.getInt("bx", 20); y = prefs.getInt("by", 220) }

    private fun roundControl(label: String, color: Int, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(2, 0xFF8CCBFF.toInt())
            }
            elevation = 10f
            setOnClickListener { action() }
        }
    }

    private fun showBubble() {
        val b = roundControl("●", Color.WHITE) { toggleRadialMenu() }.apply {
            textSize = 28f
            setTextColor(0xFF1677D2.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(dp(2), 0xFF1677D2.toInt())
            }
        }
        bubble = b
        val p = WindowManager.LayoutParams(
            dp(64), dp(64), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("bx", 20)
            y = prefs.getInt("by", 220)
        }
        b.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx=e.rawX; sy=e.rawY; ox=p.x; oy=p.y; moved=false; return true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx=(e.rawX-sx).toInt(); val dy=(e.rawY-sy).toInt()
                        if (kotlin.math.abs(dx)+kotlin.math.abs(dy)>8) moved=true
                        p.x=(ox+dx).coerceAtLeast(0); p.y=(oy+dy).coerceAtLeast(0)
                        wm.updateViewLayout(b,p)
                        prefs.edit().putInt("bx",p.x).putInt("by",p.y).apply()
                        return true
                    }
                    MotionEvent.ACTION_UP -> { if (!moved) toggleRadialMenu(); return true }
                }
                return false
            }
        })
        wm.addView(b,p)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toggleRadialMenu() {
        radialMenu?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
            radialMenu = null
            return
        }
        val menu = FrameLayout(this)
        menu.setBackgroundColor(Color.TRANSPARENT)
        val size = dp(224)
        fun add(label: String, color: Int, gravity: Int, action: () -> Unit) {
            val v = roundControl(label, color, action)
            val lp = FrameLayout.LayoutParams(dp(62), dp(62), gravity)
            lp.setMargins(dp(5), dp(5), dp(5), dp(5))
            menu.addView(v, lp)
        }
        add("نقطة", 0xFF087F8C.toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL) {
            toggleRadialMenu(); showPointDialog()
        }
        add("التكرار", 0xFF42536D.toInt(), Gravity.CENTER_VERTICAL or Gravity.LEFT) {
            toggleRadialMenu(); showLoopsDialog()
        }
        add("السرعة", 0xFF42536D.toInt(), Gravity.CENTER_VERTICAL or Gravity.RIGHT) {
            toggleRadialMenu(); showSpeedDialog()
        }
        add("تشغيل", 0xFF16834A.toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL) {
            toggleRadialMenu()
            if (points.isEmpty()) Toast.makeText(this, "أضف نقطة أولاً", Toast.LENGTH_LONG).show()
            else if (!isRASOAccessibilityEnabled()) Toast.makeText(this, "فعّل خدمة راسو من تسهيل الاستخدام", Toast.LENGTH_LONG).show()
            else startWhenServiceConnected(points.toList(), loops, speed)
        }
        add("إيقاف", 0xFFB83232.toInt(), Gravity.BOTTOM or Gravity.LEFT) {
            toggleRadialMenu()
            ClickAccessibilityService.instance?.stop()
            Toast.makeText(this, "تم إيقاف النقر", Toast.LENGTH_SHORT).show()
        }
        add("مسح", 0xFF8A3434.toInt(), Gravity.BOTTOM or Gravity.RIGHT) {
            toggleRadialMenu()
            points.clear(); persist()
            Toast.makeText(this, "تم حذف جميع النقاط", Toast.LENGTH_SHORT).show()
        }
        val p = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val bx = prefs.getInt("bx", 20)
            val by = prefs.getInt("by", 220)
            x = (bx - dp(80)).coerceAtLeast(0)
            y = (by - dp(80)).coerceAtLeast(0)
        }
        radialMenu = menu
        wm.addView(menu, p)
    }

    private fun showPointDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }
        fun field(hintText: String, value: String) = EditText(this).apply {
            hint = hintText
            setSingleLine(true)
            setText(value)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        }
        val x = field("إحداثي X", "500")
        val y = field("إحداثي Y", "900")
        val delay = field("التأخير بالمللي ثانية", "0")
        box.addView(x); box.addView(y); box.addView(delay)
        AlertDialog.Builder(this)
            .setTitle("إضافة نقطة نقر")
            .setView(box)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إضافة") { _, _ ->
                val xx = x.text.toString().toFloatOrNull()
                val yy = y.text.toString().toFloatOrNull()
                val dd = delay.text.toString().toLongOrNull() ?: 0L
                val dm = resources.displayMetrics
                if (xx == null || yy == null || dd < 0 || xx < 0 || yy < 0 ||
                    xx >= dm.widthPixels || yy >= dm.heightPixels) {
                    Toast.makeText(this, "تحقق من الإحداثيات والتأخير", Toast.LENGTH_SHORT).show()
                } else {
                    points.add(TapPoint(xx, yy, dd.coerceAtMost(5000)))
                    persist()
                    Toast.makeText(this, "أضيفت النقطة. الإجمالي: ${points.size}", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun showLoopsDialog() {
        val input = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(loops.toString())
            hint = "عدد مرات التكرار"
        }
        AlertDialog.Builder(this)
            .setTitle("عدد التكرارات")
            .setView(input)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                loops = input.text.toString().toIntOrNull()?.coerceIn(1, 100000) ?: loops
                persist()
                Toast.makeText(this, "تم حفظ التكرار: $loops", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showSpeedDialog() {
        val choices = arrayOf("1", "10", "20", "50", "90", "1000")
        val selected = choices.indexOf(speed.toString()).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("سرعة النقر")
            .setSingleChoiceItems(choices, selected) { dialog, which ->
                speed = choices[which].toInt()
                persist()
                dialog.dismiss()
                Toast.makeText(this, "تم حفظ السرعة: $speed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int)=START_STICKY
    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        ClickAccessibilityService.instance?.stop()
        try { radialMenu?.let { wm.removeView(it) }; bubble?.let { wm.removeView(it) } } catch (_: Exception) {}
        radialMenu=null; bubble=null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
