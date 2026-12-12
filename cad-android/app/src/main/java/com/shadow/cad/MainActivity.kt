package com.shadow.cad

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var drawingView: DrawingView
    private lateinit var infoLabel: TextView
    private lateinit var undoButton: TextView
    private lateinit var redoButton: TextView
    private val toolButtons = mutableMapOf<String, TextView>()

    private val teal = Color.rgb(0, 137, 123)
    private val dark = Color.rgb(16, 42, 67)
    private val pale = Color.rgb(237, 244, 245)
    private val muted = Color.rgb(96, 112, 124)

    companion object {
        private const val REQUEST_SAVE = 501
        private const val REQUEST_OPEN = 502
        private const val REQUEST_DXF = 503
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = dark
        window.navigationBarColor = dark
        buildInterface()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val titleBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(dark)
        }
        val title = TextView(this).apply {
            text = "الرسم الهندسي"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        titleBar.addView(title, LinearLayout.LayoutParams(0, dp(42), 1f))
        titleBar.addView(topButton("فتح") { openProject() })
        titleBar.addView(topButton("حفظ") { saveProject() })
        root.addView(titleBar)

        val fileActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            setBackgroundColor(pale)
        }
        undoButton = toolButton("↶ تراجع") { drawingView.undo(); refreshState() }
        redoButton = toolButton("↷ إعادة") { drawingView.redo(); refreshState() }
        fileActions.addView(undoButton, LinearLayout.LayoutParams(0, dp(42), 1f))
        fileActions.addView(redoButton, LinearLayout.LayoutParams(0, dp(42), 1f))
        fileActions.addView(toolButton("حذف المحدد") { drawingView.deleteSelected(); refreshState() },
            LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(fileActions)

        val toolScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.WHITE)
        }
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        addTool(tools, DrawingView.TOOL_SELECT, "تحديد")
        tools.addView(toolButton("رسم") { showDrawingTools() })
        addTool(tools, DrawingView.TOOL_RECT, "مستطيل")
        addTool(tools, DrawingView.TOOL_CIRCLE, "دائرة")
        tools.addView(toolButton("شبكة ✓") {
            val enabled = drawingView.toggleGrid()
            (it as TextView).text = if (enabled) "شبكة ✓" else "شبكة ✕"
        })
        tools.addView(toolButton("الأبعاد ✓") {
            val enabled = drawingView.toggleDimensions()
            (it as TextView).text = if (enabled) "الأبعاد ✓" else "الأبعاد ✕"
        })
        tools.addView(toolButton("＋") { drawingView.zoomIn() })
        tools.addView(toolButton("－") { drawingView.zoomOut() })
        tools.addView(toolButton("1:1") { drawingView.resetView() })
        tools.addView(toolButton("الطبقات") { showLayers() })
        tools.addView(toolButton("أبعاد mm") { exactDimensions() })
        tools.addView(toolButton("إنهاء") { drawingView.finishLine(); refreshState() })
        tools.addView(toolButton("تراجع مقطع") { drawingView.undoLineSegment(); refreshState() })
        tools.addView(toolButton("إحداثيات / طول وزاوية") { lineInputDialog() })
        tools.addView(toolButton("Snap ✓") {
            val enabled = drawingView.toggleSnap()
            (it as TextView).text = if (enabled) "Snap ✓" else "Snap ✕"
        })
        tools.addView(toolButton("تصدير DXF") { exportDxf() })
        toolScroll.addView(tools)
        root.addView(toolScroll)
        root.addView(View(this).apply { setBackgroundColor(Color.rgb(220, 227, 230)) },
            LinearLayout.LayoutParams(-1, dp(1)))

        drawingView = DrawingView(this)
        drawingView.onInfoChanged = { info ->
            infoLabel.text = info
            refreshUndoRedo()
        }
        root.addView(drawingView, LinearLayout.LayoutParams(-1, 0, 1f))

        infoLabel = TextView(this).apply {
            text = drawingView.getSelectionInfo()
            textSize = 12f
            setTextColor(dark)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setBackgroundColor(pale)
            maxLines = 2
        }
        root.addView(infoLabel)
        setContentView(root)
        setActiveTool(DrawingView.TOOL_SELECT)
        refreshUndoRedo()
    }

    private fun showDrawingTools() {
        val choices = arrayOf("خط", "مستطيل", "دائرة")
        AlertDialog.Builder(this).setTitle("أدوات الرسم").setItems(choices) { _, index ->
            when (index) {
                0 -> setActiveTool(DrawingView.TOOL_LINE)
                1 -> setActiveTool(DrawingView.TOOL_RECT)
                2 -> setActiveTool(DrawingView.TOOL_CIRCLE)
            }
        }.show()
    }

    private fun lineInputDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(4)) }
        val x1 = EditText(this).apply { hint = "X البداية"; inputType = 12290 }
        val y1 = EditText(this).apply { hint = "Y البداية"; inputType = 8194 }
        val x2 = EditText(this).apply { hint = "X النهاية"; inputType = 8194 }
        val y2 = EditText(this).apply { hint = "Y النهاية"; inputType = 8194 }
        val length = EditText(this).apply { hint = "أو الطول (اترك الإحداثيات فارغة)"; inputType = 8194 }
        val angle = EditText(this).apply { hint = "الزاوية بالدرجات"; inputType = 8194 }
        listOf(x1, y1, x2, y2, length, angle).forEach { box.addView(it) }
        AlertDialog.Builder(this).setTitle("إدخال خط دقيق")
            .setMessage("أدخل إحداثيات البداية والنهاية، أو أدخل الطول والزاوية. في وضع السلسلة يبدأ الطول والزاوية من آخر نقطة.")
            .setView(box).setPositiveButton("رسم الخط") { _, _ ->
                try {
                    val coords = listOf(x1, y1, x2, y2).map { it.text.toString().trim() }
                    if (coords.any { it.isNotEmpty() } && !coords.all { it.isNotEmpty() }) {
                        throw IllegalArgumentException("أكمل إحداثيات X وY للبداية والنهاية كلها.")
                    } else if (coords.all { it.isNotEmpty() }) {
                        drawingView.addLineCoordinates(coords[0].toFloat(), coords[1].toFloat(), coords[2].toFloat(), coords[3].toFloat())
                    } else {
                        val l = length.text.toString().toFloatOrNull() ?: throw IllegalArgumentException("أدخل طولاً صحيحاً أكبر من صفر.")
                        val a = angle.text.toString().toFloatOrNull() ?: throw IllegalArgumentException("أدخل زاوية صحيحة بالدرجات.")
                        drawingView.addLineByLengthAngle(l, a)
                    }
                    refreshState()
                } catch (error: Exception) {
                    toast(error.message ?: "قيم الخط غير صالحة.")
                }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun addTool(parent: LinearLayout, tool: String, title: String) {
        val button = toolButton(title) { setActiveTool(tool) }
        toolButtons[tool] = button
        parent.addView(button)
    }

    private fun setActiveTool(tool: String) {
        drawingView.setTool(tool)
        toolButtons.forEach { (key, button) ->
            val active = key == tool
            button.setTextColor(if (active) Color.WHITE else dark)
            button.setBackgroundColor(if (active) teal else pale)
        }
    }

    private fun topButton(title: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            isClickable = true
            setOnClickListener { action() }
        }
    }

    private fun toolButton(title: String, action: (View) -> Unit): TextView {
        return TextView(this).apply {
            text = title
            textSize = 12f
            setTextColor(dark)
            gravity = Gravity.CENTER
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = rounded(pale, 9)
            isClickable = true
            isFocusable = true
            setOnClickListener { action(this) }
            layoutParams = LinearLayout.LayoutParams(-2, dp(40)).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
        }
    }

    private fun refreshState() {
        infoLabel.text = drawingView.getSelectionInfo()
        refreshUndoRedo()
    }

    private fun refreshUndoRedo() {
        if (!::undoButton.isInitialized || !::redoButton.isInitialized || !::drawingView.isInitialized) return
        undoButton.isEnabled = drawingView.canUndo()
        redoButton.isEnabled = drawingView.canRedo()
        undoButton.alpha = if (undoButton.isEnabled) 1f else 0.42f
        redoButton.alpha = if (redoButton.isEnabled) 1f else 0.42f
    }


    private fun showLayers() {
        val names = drawingView.layers.map { (if (it.visible) "◉ " else "○ ") + it.name + if (it.name == drawingView.currentLayer) " ✓" else "" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("الطبقات").setItems(names) { _, index ->
            val layer = drawingView.layers[index]
            val actions = arrayOf("اختيار الطبقة", "إظهار / إخفاء", "تغيير اللون", "إعادة تسمية")
            AlertDialog.Builder(this).setTitle(layer.name).setItems(actions) { _, action ->
                when (action) {
                    0 -> if (layer.visible) drawingView.setCurrentLayer(layer.name) else toast("أظهر الطبقة أولاً")
                    1 -> drawingView.toggleLayerVisibility(layer.name)
                    2 -> chooseLayerColor(layer.name)
                    3 -> renameLayer(layer.name)
                }
                refreshState()
            }.setNegativeButton("إغلاق", null).show()
        }.setPositiveButton("طبقة جديدة") { _, _ -> createLayer() }.setNegativeButton("إغلاق", null).show()
    }

    private fun createLayer() {
        val field = EditText(this).apply { hint = "اسم الطبقة" }
        AlertDialog.Builder(this).setTitle("إنشاء طبقة").setView(field).setPositiveButton("إنشاء") { _, _ ->
            try { drawingView.addLayer(field.text.toString(), Color.rgb(0,137,123)); refreshState() }
            catch (e: Exception) { toast(e.message ?: "تعذر إنشاء الطبقة") }
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun renameLayer(oldName: String) {
        val field = EditText(this).apply { setText(oldName) }
        AlertDialog.Builder(this).setTitle("إعادة تسمية الطبقة").setView(field).setPositiveButton("حفظ") { _, _ ->
            try { drawingView.renameLayer(oldName, field.text.toString()); refreshState() }
            catch (e: Exception) { toast(e.message ?: "تعذر تغيير الاسم") }
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun chooseLayerColor(name: String) {
        val colors = intArrayOf(Color.BLACK, Color.RED, Color.BLUE, Color.GREEN, Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.rgb(0,137,123))
        val labels = arrayOf("أسود","أحمر","أزرق","أخضر","سماوي","أرجواني","أصفر","فيروزي")
        AlertDialog.Builder(this).setTitle("لون الطبقة").setItems(labels) { _, i -> drawingView.setLayerColor(name, colors[i]); refreshState() }.show()
    }

    private fun exactDimensions() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18),dp(8),dp(18),dp(4)) }
        val w = EditText(this).apply { hint = "الطول / العرض بالملليمتر"; inputType = 8194 }
        val h = EditText(this).apply { hint = "الارتفاع للمستطيل (اختياري)"; inputType = 8194 }
        box.addView(w); box.addView(h)
        AlertDialog.Builder(this).setTitle("أبعاد دقيقة بالملليمتر")
            .setMessage("اختر أداة الرسم أولاً. للدائرة أدخل القطر.")
            .setView(box).setPositiveButton("تطبيق على الشكل التالي") { _, _ ->
                try { drawingView.setExactDimensions(w.text.toString().toFloat(), h.text.toString().toFloatOrNull() ?: w.text.toString().toFloat()); toast("ارسم الشكل التالي.") }
                catch (_: Exception) { toast("أدخل أرقاماً أكبر من صفر.") }
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun exportDxf() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/dxf"; putExtra(Intent.EXTRA_TITLE, "drawing.dxf")
        }
        startActivityForResult(intent, REQUEST_DXF)
    }

    private fun saveProject() {
        val name = "cad-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        startActivityForResult(intent, REQUEST_SAVE)
    }

    private fun openProject() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_OPEN)
    }

    @Deprecated("Use Activity Result APIs when modernizing")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            when (requestCode) {
                REQUEST_SAVE -> {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(drawingView.exportJson().toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("تعذر فتح ملف الحفظ.")
                    toast("تم حفظ التصميم.")
                }
                REQUEST_OPEN -> {
                    val json = contentResolver.openInputStream(uri)?.use { input ->
                        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
                    } ?: throw IllegalStateException("تعذر قراءة الملف.")
                    drawingView.importJson(json)
                    refreshState()
                    toast("تم فتح التصميم.")
                }
                REQUEST_DXF -> {
                    contentResolver.openOutputStream(uri)?.use { it.write(drawingView.exportDxf().toByteArray(Charsets.US_ASCII)) }
                        ?: throw IllegalStateException("تعذر إنشاء ملف DXF.")
                    toast("تم تصدير DXF.")
                }
            }
        } catch (error: Exception) {
            toast(error.message ?: "تعذرت العملية.")
        }
    }

    private fun rounded(color: Int, radius: Int): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
