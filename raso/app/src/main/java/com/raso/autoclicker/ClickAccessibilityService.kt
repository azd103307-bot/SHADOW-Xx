package com.raso.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

data class TapPoint(val x: Float, val y: Float, val delayMs: Long = 0)

class ClickAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var points: List<TapPoint> = emptyList()
    private var index = 0
    private var loopsLeft = 0
    private var interval = 100L

    override fun onServiceConnected() { instance = this; super.onServiceConnected() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() = stop()

    fun play(newPoints: List<TapPoint>, loops: Int, requestedSpeed: Int) {
        stop()
        val dm = resources.displayMetrics
        points = newPoints.filter { it.x.isFinite() && it.y.isFinite() && it.x >= 0 && it.y >= 0 && it.x < dm.widthPixels && it.y < dm.heightPixels }
        if (points.isEmpty() || loops <= 0) return
        loopsLeft = loops.coerceAtMost(100000)
        interval = (1000L / requestedSpeed.coerceIn(1, 90)).coerceAtLeast(12L)
        index = 0
        running = true
        next()
    }

    fun stop() { running = false; handler.removeCallbacksAndMessages(null) }

    private fun next() {
        if (!running) return
        if (loopsLeft <= 0) { stop(); return }
        if (index >= points.size) { index = 0; loopsLeft--; handler.post { next() }; return }
        val point = points[index++]
        val path = Path().apply { moveTo(point.x, point.y) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 1)).build()
        val delay = (interval + point.delayMs.coerceIn(0, 5000)).coerceAtMost(10000)
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (running) handler.postDelayed({ next() }, delay)
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (running) handler.postDelayed({ next() }, delay)
            }
        }, handler)
        if (!accepted && running) handler.postDelayed({ next() }, delay)
    }

    override fun onDestroy() { stop(); instance = null; super.onDestroy() }

    companion object { @Volatile var instance: ClickAccessibilityService? = null; private set }
}
