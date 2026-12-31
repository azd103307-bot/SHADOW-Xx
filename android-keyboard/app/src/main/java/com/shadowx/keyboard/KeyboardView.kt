package com.shadowx.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onText(text: String)
        fun onDelete()
        fun onEnter()
        fun onSpace()
    }

    enum class Mode { LATIN, ARABIC, SYMBOLS, EMOJI }

    var listener: Listener? = null

    private var theme = Themes.get(Prefs.theme(context))
    private var mode = Mode.LATIN
    private var lastAlpha = Mode.LATIN
    private var shifted = false
    private var caps = false
    private var lastShiftTap = 0L

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private val gap = dp(4f)
    private val padH = dp(4f)
    private val padV = dp(5f)
    private val radius = dp(9f)
    private val popupSize = dp(46f)

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }

    private var pressedRow = -1
    private var pressedCol = -1
    private val handler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var popupText: String? = null
    private var popupAnchor: RectF? = null

    private val rowHeight: Float get() = dp(Prefs.keyHeight(context).toFloat())

    private fun currentRows(): List<List<Key>> = when (mode) {
        Mode.LATIN -> Layouts.latin
        Mode.ARABIC -> Layouts.arabic
        Mode.SYMBOLS -> Layouts.symbols
        Mode.EMOJI -> Layouts.emoji + listOf(Layouts.emojiBottom)
    }

    fun refreshTheme() {
        theme = Themes.get(Prefs.theme(context))
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rows = currentRows()
        val h = padV * 2f + rows.size * rowHeight + (rows.size - 1) * gap
        setMeasuredDimension(w, h.toInt())
    }

    private fun keyRect(rows: List<List<Key>>, row: Int, col: Int): RectF {
        val keys = rows[row]
        var total = 0f
        for (k in keys) total += k.weight
        val usable = width - padH * 2f
        var x = padH
        for (i in 0 until col) x += usable * keys[i].weight / total
        val kw = usable * keys[col].weight / total
        val top = padV + row * (rowHeight + gap)
        return RectF(x + gap / 2f, top, x + kw - gap / 2f, top + rowHeight)
    }

    private fun hit(x: Float, y: Float): IntArray? {
        if (width == 0) return null
        val rows = currentRows()
        for (r in rows.indices) {
            for (c in rows[r].indices) {
                if (keyRect(rows, r, c).contains(x, y)) return intArrayOf(r, c)
            }
        }
        return null
    }

    private fun isSpecial(key: Key): Boolean =
        key.action != KeyAction.CHAR || key.label.length > 2 || key.action == KeyAction.SPACE

    private fun displayLabel(key: Key): String = when (key.action) {
        KeyAction.SHIFT -> if (caps) "⇪" else "⇧"
        KeyAction.LANG -> if (mode == Mode.ARABIC) "EN" else "ع"
        KeyAction.CHAR -> if (shifted && key.label.length == 1) key.label.uppercase() else key.label
        else -> key.label
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        keyPaint.shader = null
        val bg = Prefs.bgColor(context)
        keyPaint.color = if (bg != 0) bg else theme.bg
        canvas.drawRoundRect(RectF(0f, 0f, w, h + dp(24f)), dp(20f), dp(20f), keyPaint)

        val rows = currentRows()
        for (r in rows.indices) {
            for (c in rows[r].indices) drawKey(canvas, rows, r, c)
        }
        drawPopup(canvas)
    }

    private fun drawKey(canvas: Canvas, rows: List<List<Key>>, r: Int, c: Int) {
        val key = rows[r][c]
        val rect = keyRect(rows, r, c)
        val pressed = r == pressedRow && c == pressedCol
        val special = isSpecial(key)

        shadowPaint.color = theme.shadow
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + dp(2.5f), rect.right, rect.bottom + dp(2.5f)),
            radius, radius, shadowPaint
        )

        if (pressed) {
            keyPaint.shader = null
            keyPaint.color = theme.accent
        } else {
            val topColor = if (special) theme.specTop else theme.keyTop
            val bottomColor = if (special) theme.specBottom else theme.keyBottom
            keyPaint.shader = LinearGradient(
                0f, rect.top, 0f, rect.bottom, topColor, bottomColor, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, keyPaint)

        borderPaint.color = if (pressed) 0x66FFFFFF else 0x22FFFFFF
        borderPaint.strokeWidth = dp(1f)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val label = displayLabel(key)
        val emojiKey = mode == Mode.EMOJI && key.action == KeyAction.CHAR
        val wordLabel = key.action == KeyAction.SPACE || label.length > 2
        textPaint.textSize = when {
            emojiKey -> dp(22f)
            wordLabel -> dp(13f)
            label.length == 1 && label[0].code < 0x2000 -> dp(24f)
            else -> dp(20f)
        }
        textPaint.color = when {
            pressed -> theme.pressedText
            special -> theme.specText
            Prefs.blueLetters(context) -> 0xFF2E9BFF.toInt()
            else -> theme.text
        }
        val fm = textPaint.fontMetrics
        canvas.drawText(label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)

        if (r == 0 && key.action == KeyAction.CHAR && !emojiKey && (mode == Mode.LATIN || mode == Mode.ARABIC)) {
            val digits = "1234567890"
            if (c < digits.length) {
                textPaint.textSize = dp(11f)
                textPaint.color = if (pressed) theme.pressedText else theme.specText
                canvas.drawText(digits[c].toString(), rect.centerX(), rect.top + dp(15f), textPaint)
            }
        }
    }

    private fun drawPopup(canvas: Canvas) {
        val text = popupText ?: return
        val anchor = popupAnchor ?: return
        if (mode == Mode.EMOJI) return
        val cx = anchor.centerX().coerceIn(popupSize / 2f + dp(2f), width - popupSize / 2f - dp(2f))
        val top = (anchor.top - popupSize - dp(4f)).coerceAtLeast(dp(2f))
        val rect = RectF(cx - popupSize / 2f, top, cx + popupSize / 2f, top + popupSize)
        keyPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom, theme.keyTop, theme.keyBottom, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, dp(12f), dp(12f), keyPaint)
        borderPaint.color = theme.accent
        borderPaint.strokeWidth = dp(1.5f)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), borderPaint)
        textPaint.textSize = dp(24f)
        textPaint.color = if (Prefs.blueLetters(context)) 0xFF2E9BFF.toInt() else theme.text
        val fm = textPaint.fontMetrics
        canvas.drawText(text, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun showPopup(r: Int, c: Int) {
        val rows = currentRows()
        val key = rows[r][c]
        popupText = displayLabel(key)
        popupAnchor = keyRect(rows, r, c)
    }

    private fun hidePopup() {
        popupText = null
        popupAnchor = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val h = hit(event.x, event.y) ?: return false
                pressedRow = h[0]
                pressedCol = h[1]
                val key = currentRows()[pressedRow][pressedCol]
                tapFeedback()
                showPopup(pressedRow, pressedCol)
                if (key.action == KeyAction.BACKSPACE) startRepeat()
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedRow < 0) return false
                val h = hit(event.x, event.y)
                if (h != null && (h[0] != pressedRow || h[1] != pressedCol)) {
                    pressedRow = h[0]
                    pressedCol = h[1]
                    val key = currentRows()[pressedRow][pressedCol]
                    showPopup(pressedRow, pressedCol)
                    if (key.action == KeyAction.BACKSPACE) startRepeat() else stopRepeat()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (pressedRow < 0) return false
                val h = hit(event.x, event.y)
                val pr = pressedRow
                val pc = pressedCol
                stopRepeat()
                val rows = currentRows()
                pressedRow = -1
                pressedCol = -1
                hidePopup()
                invalidate()
                if (h != null && h[0] == pr && h[1] == pc) perform(rows[pr][pc])
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                stopRepeat()
                pressedRow = -1
                pressedCol = -1
                hidePopup()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun perform(key: Key) {
        when (key.action) {
            KeyAction.CHAR -> {
                listener?.onText(displayLabel(key))
                if (shifted && !caps) shifted = false
            }
            KeyAction.SPACE -> listener?.onSpace()
            KeyAction.ENTER -> listener?.onEnter()
            KeyAction.BACKSPACE -> listener?.onDelete()
            KeyAction.SHIFT -> {
                val now = System.currentTimeMillis()
                if (now - lastShiftTap < 320L) {
                    caps = !caps
                    shifted = caps
                } else {
                    if (caps) {
                        caps = false
                        shifted = false
                    } else {
                        shifted = !shifted
                    }
                }
                lastShiftTap = now
            }
            KeyAction.SYMBOLS -> {
                if (mode == Mode.LATIN || mode == Mode.ARABIC) lastAlpha = mode
                mode = Mode.SYMBOLS
                shifted = false
                caps = false
            }
            KeyAction.ALPHA -> {
                mode = lastAlpha
                shifted = false
                caps = false
            }
            KeyAction.EMOJI -> {
                mode = Mode.EMOJI
                shifted = false
                caps = false
            }
            KeyAction.LANG -> {
                mode = if (mode == Mode.ARABIC) Mode.LATIN else Mode.ARABIC
                lastAlpha = mode
                shifted = false
                caps = false
            }
        }
        requestLayout()
        invalidate()
    }

    private fun tapFeedback() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (Prefs.vibrate(context)) {
            try {
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(18)
                }
            } catch (_: Exception) {
            }
        }
        if (Prefs.sound(context)) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.playSoundEffect(AudioManager.FX_KEY_CLICK)
            } catch (_: Exception) {
            }
        }
    }

    private fun startRepeat() {
        stopRepeat()
        val r = object : Runnable {
            override fun run() {
                listener?.onDelete()
                handler.postDelayed(this, 55L)
            }
        }
        repeatRunnable = r
        handler.postDelayed(r, 420L)
    }

    private fun stopRepeat() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
    }
}
