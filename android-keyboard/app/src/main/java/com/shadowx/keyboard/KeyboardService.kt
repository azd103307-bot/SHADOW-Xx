package com.shadowx.keyboard

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class KeyboardService : InputMethodService(), KeyboardView.Listener {

    private var strip: LinearLayout? = null
    private var renderedTheme = -1
    private val word = StringBuilder()
    private var translated: String? = null
    private var translating = false
    private val mainHandler = Handler(Looper.getMainLooper())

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
        translated = null
        updateSuggestions()
    }

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
        if (text.length == 1 && text[0].isLetter()) {
            word.append(text)
        } else {
            word.setLength(0)
        }
        translated = null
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
        translated = null
        updateSuggestions()
    }

    override fun onSpace() {
        currentInputConnection?.commitText(" ", 1)
        word.setLength(0)
        translated = null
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
        translated = null
        updateSuggestions()
    }

    private fun updateSuggestions() {
        val stripView = strip ?: return
        stripView.removeAllViews()
        val theme = Themes.get(Prefs.theme(this))
        val density = resources.displayMetrics.density

        val trText = translated
        if (trText != null) {
            val tv = TextView(this).apply {
                text = "🌐 " + trText
                textSize = 16f
                setTextColor(theme.accent)
                gravity = Gravity.CENTER
                setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { applyTranslation(trText) }
            }
            stripView.addView(tv)
        } else {
            val list: List<String> = if (Prefs.suggestions(this)) Dict.suggest(word.toString()) else emptyList()
            if (list.isEmpty()) {
                val hint = TextView(this).apply {
                    text = if (word.isEmpty()) "اكتب بالعربية أو الإنجليزية" else word.toString()
                    textSize = 14f
                    setTextColor(theme.stripText)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                }
                stripView.addView(hint)
            } else {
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
        }

        val tr = TextView(this).apply {
            text = if (translating) "…" else "🌐"
            textSize = 18f
            setTextColor(theme.accent)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams((46 * density).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
            setOnClickListener { startTranslate() }
        }
        stripView.addView(tr)
    }

    private fun startTranslate() {
        val text = word.toString()
        if (text.isEmpty() || translating) return
        translating = true
        updateSuggestions()
        val lang = Prefs.transLang(this)
        Thread {
            var res: String? = null
            try {
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" +
                    lang + "&dt=t&q=" + URLEncoder.encode(text, "UTF-8")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                val body = conn.inputStream.bufferedReader().readText()
                val arr = JSONArray(body).getJSONArray(0)
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val seg = arr.getJSONArray(i)
                    if (!seg.isNull(0)) sb.append(seg.getString(0))
                }
                res = sb.toString().trim()
            } catch (_: Exception) {
            }
            mainHandler.post {
                translating = false
                if (!res.isNullOrEmpty()) translated = res
                updateSuggestions()
            }
        }.start()
    }

    private fun applySuggestion(s: String) {
        val ic = currentInputConnection ?: return
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText(s, 1)
        word.setLength(0)
        translated = null
        updateSuggestions()
    }

    private fun applyTranslation(s: String) {
        val ic = currentInputConnection ?: return
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText(s, 1)
        word.setLength(0)
        translated = null
        updateSuggestions()
    }
}
