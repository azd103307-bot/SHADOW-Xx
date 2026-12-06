package com.raso.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

data class TapPoint(val x: Float, val y: Float, val delayMs: Long = 0)
data class TouchSample(val x: Float, val y: Float)
data class RecordedGesture(
    val path: List<TouchSample>,
    val durationMs: Long,
    val pauseBeforeMs: Long
)

class ClickAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var points: List<TapPoint> = emptyList()
    private var recording: List<RecordedGesture> = emptyList()
    private var index = 0
    private var loopsLeft = 0
    private var interval = 100L

    override fun onServiceConnected() { instance = this; super.onServiceConnected() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() = stop()

    fun play(newPoints: List<TapPoint>, loops: Int, requestedSpeed: Int) {
        stop()
        val dm = resources.displayMetrics
        points = newPoints.filter {
            it.x.isFinite() && it.y.isFinite() && it.x >= 0 && it.y >= 0 &&
                it.x < dm.widthPixels && it.y < dm.heightPixels
        }
        if (points.isEmpty() || loops <= 0) return
        loopsLeft = loops.coerceAtMost(100000)
        interval = (1000L / requestedSpeed.coerceIn(1, 90)).coerceAtLeast(12L)
        index = 0
        running = true
        nextPoint()
    }

    fun playRecording(events: List<RecordedGesture>, loops: Int) {
        stop()
        recording = events.filter { it.path.isNotEmpty() }
        if (recording.isEmpty() || loops <= 0) return
        loopsLeft = loops.coerceIn(1, 100000)
        index = 0
        running = true
        nextRecordedGesture()
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun nextPoint() {
        if (!running) return
        if (loopsLeft <= 0) { stop(); return }
        if (index >= points.size) { index = 0; loopsLeft--; handler.post { nextPoint() }; return }
        val point = points[index++]
        val path = Path().apply { moveTo(point.x, point.y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 1))
            .build()
        val delay = (interval + point.delayMs.coerceIn(0, 5000)).coerceAtMost(10000)
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (running) handler.postDelayed({ nextPoint() }, delay)
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (running) handler.postDelayed({ nextPoint() }, delay)
            }
        }, handler)
        if (!accepted && running) handler.postDelayed({ nextPoint() }, delay)
    }

    private fun nextRecordedGesture() {
        if (!running) return
        if (loopsLeft <= 0) { stop(); return }
        if (index >= recording.size) {
            index = 0
            loopsLeft--
            if (loopsLeft <= 0) { stop(); return }
            handler.post { nextRecordedGesture() }
            return
        }
        val event = recording[index]
        val wait = event.pauseBeforeMs.coerceIn(0, 10000)
        handler.postDelayed({
            if (!running) return@postDelayed
            val first = event.path.first()
            val path = Path().apply {
                moveTo(first.x, first.y)
                event.path.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val stroke = GestureDescription.StrokeDescription(
                path, 0, event.durationMs.coerceIn(1, 10000)
            )
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (running) { index++; nextRecordedGesture() }
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (running) { index++; nextRecordedGesture() }
                }
            }, handler)
            if (!accepted && running) {
                index++
                handler.postDelayed({ nextRecordedGesture() }, 150)
            }
        }, wait)
    }

    override fun onDestroy() { stop(); instance = null; super.onDestroy() }

    companion object {
        @Volatile var instance: ClickAccessibilityService? = null
            private set
    }
}
