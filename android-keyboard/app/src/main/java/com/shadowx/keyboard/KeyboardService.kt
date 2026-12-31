package com.shadowx.keyboard

import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class KeyboardService : InputMethodService(), KeyboardView.Listener {

    private var strip: LinearLayout? = null
    private var renderedTheme = -1
    private val word = StringBuilder()

    override fun onCreateInputView(): View {
        Dict.load(this)
        val theme = Themes.get(Prefs.theme(this))
        renderedTheme = Prefs.theme(this)
        val density = resources.displayMetrics.density

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
        }
        val stripView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(theme.stripBg)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (44 * density).toInt()
            )
        }
        val kbView = KeyboardView(this).apply {
            listener = this@KeyboardService
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(stripView)
        root.addView(kbView)
        strip = stripView
        updateSuggestions()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (Prefs.theme(this) != renderedTheme) {
            setInputView(onCreateInputView())
        }
        word.setLength(0)
        updateSuggestions()
    }

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
        if (text.length == 1 && text[0].isLetter()) {
            word.append(text)
        } else {
            word.setLength(0)
        }
        updateSuggestions()
    }

    override fun onDelete() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        if (word.isNotEmpty()) word.deleteCharAt(word.length - 1)
        updateSuggestions()
    }

    override fun onSpace() {
        currentInputConnection?.commitText(" ", 1)
        word.setLength(0)
        updateSuggestions()
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val hasAction = info != null &&
            (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
            action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED
        if (hasAction) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
        word.setLength(0)
        updateSuggestions()
    }

    private fun updateSuggestions() {
        val stripView = strip ?: return
        stripView.removeAllViews()
        val theme = Themes.get(Prefs.theme(this))
        val density = resources.displayMetrics.density
        val list: List<String> = if (Prefs.suggestions(this)) Dict.suggest(word.toString()) else emptyList()
        if (list.isEmpty()) {
            val hint = TextView(this).apply {
                text = if (word.isEmpty()) "اكتب بالعربية أو الإنجليزية" else word.toString()
                textSize = 14f
                setTextColor(theme.stripText)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            stripView.addView(hint)
            return
        }
        for (s in list) {
            val tv = TextView(this).apply {
                text = s
                textSize = 16f
                setTextColor(theme.stripText)
                gravity = Gravity.CENTER
                setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { applySuggestion(s) }
            }
            stripView.addView(tv)
        }
    }

    private fun applySuggestion(s: String) {
        val ic = currentInputConnection ?: return
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText(s, 1)
        word.setLength(0)
        updateSuggestions()
    }
}
