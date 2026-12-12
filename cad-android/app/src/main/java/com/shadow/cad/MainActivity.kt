package com.shadow.cad

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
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
        addTool(tools, DrawingView.TOOL_LINE, "خط")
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
