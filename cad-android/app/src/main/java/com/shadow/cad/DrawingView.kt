package com.shadow.cad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class CadShape(var type: String, var x1: Float, var y1: Float, var x2: Float, var y2: Float)

class DrawingView(context: Context) : View(context) {
    companion object {
        const val TOOL_SELECT = "select"
        const val TOOL_LINE = "line"
        const val TOOL_RECT = "rect"
        const val TOOL_CIRCLE = "circle"
        private const val GRID_STEP = 25f
        private const val MIN_ZOOM = 0.2f
        private const val MAX_ZOOM = 8f
    }

    private val shapes = mutableListOf<CadShape>()
    private var selectedIndex = -1
    private var activeTool = TOOL_SELECT
    private var gridEnabled = true
    private var dimensionsEnabled = true
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var startWorldX = 0f
    private var startWorldY = 0f
    private var lastWorldX = 0f
    private var lastWorldY = 0f
    private var lastScreenX = 0f
    private var lastScreenY = 0f
    private var isDrawing = false
    private var isMoving = false
    private var isPanning = false
    private var shapeChanged = false
    private var previewShape: CadShape? = null
    private var lastMultiX = 0f
    private var lastMultiY = 0f
    private val history = mutableListOf<String>()
    private var historyIndex = -1
    var onInfoChanged: ((String) -> Unit)? = null

    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(27, 48, 67)
        style = Paint.Style.STROKE
        strokeWidth = 2f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 137, 123)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(229, 235, 239)
        style = Paint.Style.STROKE
        strokeWidth = 0.7f
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(205, 216, 224)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
    }
    private val previewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 137, 123)
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(82, 100, 113)
        textSize = 12f
        style = Paint.Style.FILL
    }
    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val oldZoom = zoom
                val nextZoom = (zoom * detector.scaleFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val worldX = (detector.focusX - panX) / oldZoom
                val worldY = (detector.focusY - panY) / oldZoom
                zoom = nextZoom
                panX = detector.focusX - worldX * zoom
                panY = detector.focusY - worldY * zoom
                invalidate()
                notifyInfo()
                return true
            }
        })

    init {
        setBackgroundColor(Color.WHITE)
        isFocusable = true
        pushHistory()
    }

    fun setTool(tool: String) { activeTool = tool; previewShape = null; invalidate(); notifyInfo() }
    fun getTool(): String = activeTool

    fun toggleGrid(): Boolean { gridEnabled = !gridEnabled; invalidate(); return gridEnabled }
    fun toggleDimensions(): Boolean { dimensionsEnabled = !dimensionsEnabled; invalidate(); return dimensionsEnabled }
    fun zoomIn() = zoomAt(1.25f, width / 2f, height / 2f)
    fun zoomOut() = zoomAt(0.8f, width / 2f, height / 2f)

    fun resetView() {
        zoom = 1f
        panX = 0f
        panY = 0f
        invalidate()
        notifyInfo()
    }

    private fun zoomAt(factor: Float, focusX: Float, focusY: Float) {
        val old = zoom
        val next = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val wx = (focusX - panX) / old
        val wy = (focusY - panY) / old
        zoom = next
        panX = focusX - wx * zoom
        panY = focusY - wy * zoom
        invalidate()
        notifyInfo()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoom, zoom)
        if (gridEnabled) drawGrid(canvas)
        shapes.forEachIndexed { index, shape ->
            drawShape(canvas, shape, if (index == selectedIndex) selectedPaint else shapePaint)
        }
        previewShape?.let { drawShape(canvas, it, previewPaint) }
        if (selectedIndex in shapes.indices && dimensionsEnabled) drawDimensions(canvas, shapes[selectedIndex])
        canvas.restore()

        val overlay = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(95, 109, 120)
            textSize = 11f * resources.displayMetrics.density
        }
        canvas.drawText("مقياس " + String.format("%.1f", zoom) + "×",
            12f * resources.displayMetrics.density, height - 12f * resources.displayMetrics.density, overlay)
    }

    private fun drawGrid(canvas: Canvas) {
        val left = -panX / zoom
        val top = -panY / zoom
        val right = (width - panX) / zoom
        val bottom = (height - panY) / zoom
        var x = kotlin.math.floor(left / GRID_STEP).toInt() * GRID_STEP
        while (x <= right) {
            canvas.drawLine(x, top, x, bottom, if (abs(x) < 0.01f) axisPaint else gridPaint)
            x += GRID_STEP
        }
        var y = kotlin.math.floor(top / GRID_STEP).toInt() * GRID_STEP
        while (y <= bottom) {
            canvas.drawLine(left, y, right, y, if (abs(y) < 0.01f) axisPaint else gridPaint)
            y += GRID_STEP
        }
    }

    private fun drawShape(canvas: Canvas, shape: CadShape, paint: Paint) {
        when (shape.type) {
            TOOL_LINE -> canvas.drawLine(shape.x1, shape.y1, shape.x2, shape.y2, paint)
            TOOL_RECT -> canvas.drawRect(min(shape.x1, shape.x2), min(shape.y1, shape.y2),
                max(shape.x1, shape.x2), max(shape.y1, shape.y2), paint)
            TOOL_CIRCLE -> canvas.drawCircle(shape.x1, shape.y1, shapeSize(shape), paint)
        }
    }

    private fun drawDimensions(canvas: Canvas, shape: CadShape) {
        val p = Paint(textPaint).apply {
            textSize = 12f / zoom.coerceAtLeast(0.35f)
            color = Color.rgb(0, 110, 101)
        }
        val label: String
        val x: Float
        val y: Float
        when (shape.type) {
            TOOL_LINE -> {
                label = String.format("%.2f", shapeSize(shape))
                x = (shape.x1 + shape.x2) / 2f
                y = (shape.y1 + shape.y2) / 2f - 8f / zoom
            }
            TOOL_RECT -> {
                label = String.format("%.2f × %.2f", abs(shape.x2 - shape.x1), abs(shape.y2 - shape.y1))
                x = min(shape.x1, shape.x2)
                y = min(shape.y1, shape.y2) - 8f / zoom
            }
            TOOL_CIRCLE -> {
                label = "قطر " + String.format("%.2f", shapeSize(shape) * 2f)
                x = shape.x1 + shapeSize(shape) + 5f / zoom
                y = shape.y1
            }
            else -> return
        }
        canvas.drawText(label, x, y, p)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.pointerCount > 1) {
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                    val cx = (event.getX(0) + event.getX(1)) / 2f
                    val cy = (event.getY(0) + event.getY(1)) / 2f
                    if (lastMultiX != 0f || lastMultiY != 0f) {
                        panX += cx - lastMultiX
                        panY += cy - lastMultiY
                    }
                    lastMultiX = cx
                    lastMultiY = cy
                    invalidate()
                }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> { lastMultiX = 0f; lastMultiY = 0f }
            }
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastMultiX = 0f
                lastMultiY = 0f
                lastScreenX = event.x
                lastScreenY = event.y
                startWorldX = screenToWorldX(event.x)
                startWorldY = screenToWorldY(event.y)
                lastWorldX = startWorldX
                lastWorldY = startWorldY
                when (activeTool) {
                    TOOL_SELECT -> {
                        selectedIndex = hitTest(startWorldX, startWorldY)
                        isMoving = selectedIndex >= 0
                        isPanning = selectedIndex < 0
                        shapeChanged = false
                    }
                    else -> {
                        previewShape = CadShape(activeTool, startWorldX, startWorldY, startWorldX, startWorldY)
                        isDrawing = true
                    }
                }
                invalidate()
                notifyInfo()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val wx = screenToWorldX(event.x)
                val wy = screenToWorldY(event.y)
                if (isDrawing) {
                    previewShape = CadShape(activeTool, startWorldX, startWorldY, wx, wy)
                } else if (isMoving && selectedIndex in shapes.indices) {
                    val dx = wx - lastWorldX
                    val dy = wy - lastWorldY
                    val shape = shapes[selectedIndex]
                    shape.x1 += dx; shape.y1 += dy; shape.x2 += dx; shape.y2 += dy
                    shapeChanged = shapeChanged || abs(dx) + abs(dy) > 0.001f
                } else if (isPanning) {
                    panX += event.x - lastScreenX
                    panY += event.y - lastScreenY
                }
                lastWorldX = wx; lastWorldY = wy
                lastScreenX = event.x; lastScreenY = event.y
                invalidate()
                if (isDrawing) notifyInfo()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDrawing) {
                    val preview = previewShape
                    if (preview != null && shapeSize(preview) > 2f) {
                        shapes.add(preview)
                        selectedIndex = shapes.lastIndex
                        pushHistory()
                    }
                } else if (shapeChanged) pushHistory()
                previewShape = null
                isDrawing = false; isMoving = false; isPanning = false; shapeChanged = false
                invalidate()
                notifyInfo()
                return true
            }
        }
        return true
    }

    private fun shapeSize(shape: CadShape): Float =
        hypot((shape.x2 - shape.x1).toDouble(), (shape.y2 - shape.y1).toDouble()).toFloat()

    private fun screenToWorldX(x: Float) = (x - panX) / zoom
    private fun screenToWorldY(y: Float) = (y - panY) / zoom

    private fun hitTest(x: Float, y: Float): Int {
        val tolerance = 14f / zoom
        for (i in shapes.indices.reversed()) {
            val s = shapes[i]
            val hit = when (s.type) {
                TOOL_LINE -> distanceToSegment(x, y, s.x1, s.y1, s.x2, s.y2) <= tolerance
                TOOL_RECT -> x >= min(s.x1, s.x2) - tolerance && x <= max(s.x1, s.x2) + tolerance &&
                    y >= min(s.y1, s.y2) - tolerance && y <= max(s.y1, s.y2) + tolerance
                TOOL_CIRCLE -> abs(hypot((x - s.x1).toDouble(), (y - s.y1).toDouble()).toFloat() - shapeSize(s)) <= tolerance
                else -> false
            }
            if (hit) return i
        }
        return -1
    }

    private fun distanceToSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0f && dy == 0f) return hypot((px - x1).toDouble(), (py - y1).toDouble()).toFloat()
        val t = (((px - x1) * dx + (py - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        val qx = x1 + t * dx
        val qy = y1 + t * dy
        return hypot((px - qx).toDouble(), (py - qy).toDouble()).toFloat()
    }

    fun deleteSelected() {
        if (selectedIndex !in shapes.indices) return
        shapes.removeAt(selectedIndex)
        selectedIndex = -1
        pushHistory()
        invalidate()
        notifyInfo()
    }

    fun undo() { if (historyIndex > 0) { historyIndex--; restoreHistory() } }
    fun redo() { if (historyIndex < history.lastIndex) { historyIndex++; restoreHistory() } }
    fun canUndo() = historyIndex > 0
    fun canRedo() = historyIndex in 0 until history.lastIndex

    private fun pushHistory() {
        val snapshot = exportJson()
        while (history.size > historyIndex + 1) history.removeAt(history.lastIndex)
        if (history.lastOrNull() != snapshot) {
            history.add(snapshot)
            historyIndex = history.lastIndex
        }
    }

    private fun restoreHistory() {
        importJson(history[historyIndex], resetHistory = false)
        invalidate()
        notifyInfo()
    }

    fun exportJson(): String {
        val root = JSONObject()
        root.put("format", "shadow-cad")
        root.put("version", 1)
        val items = JSONArray()
        shapes.forEach { shape ->
            val item = JSONObject()
            item.put("type", shape.type)
            item.put("x1", shape.x1.toDouble())
            item.put("y1", shape.y1.toDouble())
            item.put("x2", shape.x2.toDouble())
            item.put("y2", shape.y2.toDouble())
            items.put(item)
        }
        root.put("shapes", items)
        return root.toString(2)
    }

    fun importJson(json: String, resetHistory: Boolean = true) {
        val root = JSONObject(json)
        require(root.optString("format") == "shadow-cad") { "هذا ليس ملف مشروع للرسم الهندسي." }
        val items = root.optJSONArray("shapes") ?: JSONArray()
        val loaded = mutableListOf<CadShape>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val type = item.getString("type")
            require(type in setOf(TOOL_LINE, TOOL_RECT, TOOL_CIRCLE)) { "نوع شكل غير معروف." }
            loaded.add(CadShape(type, item.getDouble("x1").toFloat(), item.getDouble("y1").toFloat(),
                item.getDouble("x2").toFloat(), item.getDouble("y2").toFloat()))
        }
        shapes.clear()
        shapes.addAll(loaded)
        selectedIndex = -1
        previewShape = null
        if (resetHistory) {
            history.clear()
            historyIndex = -1
            pushHistory()
        }
        invalidate()
        notifyInfo()
    }

    fun getSelectionInfo(): String {
        if (selectedIndex !in shapes.indices) return "اختر أداة ثم ارسم. استخدم إصبعين للتكبير والتحريك."
        val shape = shapes[selectedIndex]
        return when (shape.type) {
            TOOL_LINE -> "خط • الطول: " + String.format("%.2f", shapeSize(shape)) + " وحدة"
            TOOL_RECT -> "مستطيل • العرض: " + String.format("%.2f", abs(shape.x2 - shape.x1)) +
                " • الارتفاع: " + String.format("%.2f", abs(shape.y2 - shape.y1)) + " وحدة"
            TOOL_CIRCLE -> "دائرة • القطر: " + String.format("%.2f", shapeSize(shape) * 2f) + " وحدة"
            else -> "عنصر محدد"
        }
    }

    private fun notifyInfo() {
        val info = if (isDrawing && previewShape != null) {
            val p = previewShape!!
            when (p.type) {
                TOOL_LINE -> "الطول: " + String.format("%.2f", shapeSize(p)) + " وحدة"
                TOOL_RECT -> "العرض: " + String.format("%.2f", abs(p.x2 - p.x1)) +
                    " • الارتفاع: " + String.format("%.2f", abs(p.y2 - p.y1))
                TOOL_CIRCLE -> "القطر: " + String.format("%.2f", shapeSize(p) * 2f) + " وحدة"
                else -> getSelectionInfo()
            }
        } else getSelectionInfo()
        onInfoChanged?.invoke(info)
    }
}
