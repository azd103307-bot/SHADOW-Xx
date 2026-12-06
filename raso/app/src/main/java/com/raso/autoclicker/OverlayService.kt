package com.raso.autoclicker

import android.app.*
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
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
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var radialMenu: View? = null
    private var captureOverlay: View? = null
    private var captureParams: WindowManager.LayoutParams? = null
    private val points = mutableListOf<TapPoint>()
    private val recordedGestures = mutableListOf<RecordedGesture>()
    private val prefs by lazy { getSharedPreferences("raso", MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var loops = 10
    private var speed = 10
    private var recording = false
    private var lastGestureEnd = 0L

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
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    private fun startWhenServiceConnected(
        selectedPoints: List<TapPoint>, selectedLoops: Int, selectedSpeed: Int, attemptsLeft: Int = 10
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
            Toast.makeText(this, "أوقف خدمة راسو من تسهيل الاستخدام ثم فعّلها مجدداً.", Toast.LENGTH_LONG).show()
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
        try {
            val all = JSONArray(prefs.getString("recorded_gestures", "[]"))
            for (i in 0 until all.length()) {
                val item = all.getJSONObject(i)
                val samples = mutableListOf<TouchSample>()
                val path = item.getJSONArray("path")
                for (j in 0 until path.length()) {
                    val p = path.getJSONObject(j)
                    samples.add(TouchSample(p.getDouble("x").toFloat(), p.getDouble("y").toFloat()))
                }
                if (samples.isNotEmpty()) recordedGestures.add(
                    RecordedGesture(samples, item.optLong("duration", 60), item.optLong("pause", 0))
                )
            }
        } catch (_: Exception) { recordedGestures.clear() }
    }

    private fun persist() {
        val a = JSONArray()
        points.forEach { a.put(JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("delay", it.delayMs)) }
        val events = JSONArray()
        recordedGestures.forEach { gesture ->
            val path = JSONArray()
            gesture.path.forEach { sample ->
                path.put(JSONObject().put("x", sample.x.toDouble()).put("y", sample.y.toDouble()))
            }
            events.put(JSONObject().put("path", path).put("duration", gesture.durationMs).put("pause", gesture.pauseBeforeMs))
        }
        prefs.edit()
            .putString("points", a.toString())
            .putString("recorded_gestures", events.toString())
            .putInt("loops", loops)
            .putInt("speed", speed)
            .apply()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundControl(label: String, color: Int, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(dp(2), 0xFF8CCBFF.toInt())
            }
            elevation = 10f
            setOnClickListener { action() }
        }
    }

    private fun showBubble() {
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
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
                        if (abs(dx)+abs(dy)>8) moved=true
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

    private fun toggleRadialMenu() {
        radialMenu?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
            radialMenu = null
            return
        }
        val menu = FrameLayout(this)
        menu.setBackgroundColor(Color.TRANSPARENT)
        val size = dp(270)
        fun add(label: String, color: Int, column: Int, row: Int, action: () -> Unit) {
            val v = roundControl(label, color, action)
            val lp = FrameLayout.LayoutParams(dp(78), dp(78))
            lp.leftMargin = dp(5 + column * 90)
            lp.topMargin = dp(5 + row * 90)
            menu.addView(v, lp)
        }
        add("نقطة", 0xFF087F8C.toInt(), 1, 0) { toggleRadialMenu(); showPointDialog() }
        add(if (recording) "يسجل..." else "تسجيل", 0xFFB06A16.toInt(), 0, 0) {
            toggleRadialMenu()
            if (!recording) startRecording()
        }
        add("إنهاء التسجيل", 0xFF8A3434.toInt(), 2, 0) { toggleRadialMenu(); stopRecording() }
        add("التكرار", 0xFF42536D.toInt(), 0, 1) { toggleRadialMenu(); showLoopsDialog() }
        add("تشغيل التسجيل", 0xFF087F8C.toInt(), 1, 1) { toggleRadialMenu(); playRecording() }
        add("السرعة", 0xFF42536D.toInt(), 2, 1) { toggleRadialMenu(); showSpeedDialog() }
        add("تشغيل النقاط", 0xFF16834A.toInt(), 0, 2) {
            toggleRadialMenu()
            if (points.isEmpty()) Toast.makeText(this, "أضف نقطة أولاً", Toast.LENGTH_LONG).show()
            else if (!isRASOAccessibilityEnabled()) Toast.makeText(this, "فعّل خدمة راسو من تسهيل الاستخدام", Toast.LENGTH_LONG).show()
            else startWhenServiceConnected(points.toList(), loops, speed)
        }
        add("إيقاف", 0xFFB83232.toInt(), 1, 2) {
            toggleRadialMenu()
            ClickAccessibilityService.instance?.stop()
            Toast.makeText(this, "تم إيقاف التنفيذ", Toast.LENGTH_SHORT).show()
        }
        add("مسح", 0xFF8A3434.toInt(), 2, 2) {
            toggleRadialMenu()
            points.clear(); recordedGestures.clear(); persist()
            Toast.makeText(this, "تم مسح النقاط والتسجيل", Toast.LENGTH_SHORT).show()
        }
        val p = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val bx = prefs.getInt("bx", 20)
            val by = prefs.getInt("by", 220)
            x = (bx - dp(100)).coerceAtLeast(0)
            y = (by - dp(100)).coerceAtLeast(0)
        }
        radialMenu = menu
        wm.addView(menu, p)
    }

    private fun startRecording() {
        if (!isRASOAccessibilityEnabled() || ClickAccessibilityService.instance == null) {
            Toast.makeText(this, "فعّل خدمة راسو من تسهيل الاستخدام أولاً", Toast.LENGTH_LONG).show()
            return
        }
        if (recording) return
        recordedGestures.clear()
        lastGestureEnd = 0L
        recording = true
        val capture = object : View(this) {
            private val samples = mutableListOf<TouchSample>()
            private var downAt = 0L
            private var lastSampleAt = 0L

            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        samples.clear()
                        downAt = event.eventTime
                        lastSampleAt = event.eventTime
                        samples.add(TouchSample(event.rawX, event.rawY))
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (samples.isNotEmpty() && event.eventTime - lastSampleAt >= 12L) {
                            samples.add(TouchSample(event.rawX, event.rawY))
                            lastSampleAt = event.eventTime
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (samples.isEmpty()) return true
                        val end = event.eventTime
                        val x = event.rawX
                        val y = event.rawY
                        val last = samples.last()
                        if (abs(last.x - x) + abs(last.y - y) > 1f) samples.add(TouchSample(x, y))
                        val pause = if (lastGestureEnd == 0L) 0L else (downAt - lastGestureEnd).coerceAtLeast(0L)
                        val duration = (end - downAt).coerceIn(1L, 10000L)
                        val savedPath = samples.toList()
                        recordedGestures.add(RecordedGesture(savedPath, duration, pause))
                        lastGestureEnd = end
                        persist()
                        samples.clear()
                        forwardCapturedGesture(savedPath, duration)
                        return true
                    }
                }
                return true
            }
        }
        capture.setBackgroundColor(Color.TRANSPARENT)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        captureOverlay = capture
        captureParams = params
        try {
            wm.addView(capture, params)
            showBubble()
            Toast.makeText(this, "بدأ التسجيل. المس الشاشة ثم اضغط الدائرة لإنهائه.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            recording = false
            captureOverlay = null
            captureParams = null
            Toast.makeText(this, "تعذر بدء طبقة تسجيل اللمس.", Toast.LENGTH_LONG).show()
        }
    }

    private fun forwardCapturedGesture(samples: List<TouchSample>, duration: Long) {
        val accessibility = ClickAccessibilityService.instance
        val capture = captureOverlay
        val params = captureParams
        if (accessibility == null || capture == null || params == null) {
            Toast.makeText(this, "خدمة راسو غير متصلة؛ أوقف التسجيل وأعد تفعيل الخدمة.", Toast.LENGTH_LONG).show()
            stopRecording()
            return
        }
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try { wm.updateViewLayout(capture, params) } catch (_: Exception) {}
        val first = samples.first()
        val path = Path().apply {
            moveTo(first.x, first.y)
            samples.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, duration.coerceIn(1L, 10000L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = accessibility.dispatchGesture(gesture, object : android.accessibilityservice.AccessibilityService.GestureResultCallback() {
            private fun restoreTouch() {
                mainHandler.post {
                    if (recording && captureOverlay === capture && captureParams === params) {
                        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                        try { wm.updateViewLayout(capture, params) } catch (_: Exception) {}
                    }
                }
            }
            override fun onCompleted(gestureDescription: android.accessibilityservice.GestureDescription?) = restoreTouch()
            override fun onCancelled(gestureDescription: android.accessibilityservice.GestureDescription?) = restoreTouch()
        }, mainHandler)
        if (!accepted) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            try { wm.updateViewLayout(capture, params) } catch (_: Exception) {}
            Toast.makeText(this, "لم يقبل Android تمرير اللمسة؛ قد لا يستجيب التطبيق أثناء التسجيل.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopRecording() {
        if (!recording) {
            Toast.makeText(this, "لا يوجد تسجيل نشط", Toast.LENGTH_SHORT).show()
            return
        }
        recording = false
        captureOverlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        captureOverlay = null
        captureParams = null
        persist()
        showBubble()
        Toast.makeText(this, "انتهى التسجيل: " + recordedGestures.size + " لمسة/حركة محفوظة", Toast.LENGTH_LONG).show()
    }

    private fun playRecording() {
        if (recordedGestures.isEmpty()) {
            Toast.makeText(this, "لا يوجد تسجيل محفوظ", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isRASOAccessibilityEnabled()) {
            Toast.makeText(this, "فعّل خدمة راسو من تسهيل الاستخدام", Toast.LENGTH_LONG).show()
            return
        }
        val service = ClickAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, "أعد تفعيل خدمة راسو ثم حاول مجدداً", Toast.LENGTH_LONG).show()
            return
        }
        service.playRecording(recordedGestures.toList(), loops)
        Toast.makeText(this, "بدأ تشغيل التسجيل", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(this, "أضيفت النقطة. الإجمالي: " + points.size, Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "تم حفظ التكرار: " + loops, Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "تم حفظ السرعة: " + speed, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int)=START_STICKY

    override fun onDestroy() {
        recording = false
        mainHandler.removeCallbacksAndMessages(null)
        ClickAccessibilityService.instance?.stop()
        try {
            captureOverlay?.let { wm.removeView(it) }
            radialMenu?.let { wm.removeView(it) }
            bubble?.let { wm.removeView(it) }
        } catch (_: Exception) {}
        captureOverlay = null; radialMenu = null; bubble = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
