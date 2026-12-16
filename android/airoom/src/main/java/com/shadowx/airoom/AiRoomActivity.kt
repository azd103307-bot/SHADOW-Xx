package com.shadowx.airoom

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID

class AiRoomActivity : Activity() {
    private val participant = RoomParticipants.create().single()
    private lateinit var repo: RoomRepository
    private lateinit var store: SessionStore
    private lateinit var adapter: RoomAdapter
    private lateinit var manager: TurnManager

    private lateinit var root: LinearLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var accountPanel: LinearLayout
    private lateinit var conversationPanel: LinearLayout
    private lateinit var roomControlsPanel: LinearLayout
    private lateinit var finalPanel: LinearLayout
    private lateinit var finalText: TextView
    private lateinit var finalMeta: TextView
    private lateinit var statusText: TextView
    private lateinit var topicInput: EditText
    private lateinit var timeoutInput: EditText
    private lateinit var stopWordInput: EditText
    private lateinit var left: LinearLayout
    private lateinit var box: LinearLayout
    private lateinit var logs: TextView

    private val requestIds = mutableMapOf<String, String>()
    private val queuedPrompts = mutableMapOf<String, String>()
    private val participantButtons = mutableMapOf<String, TextView>()
    private val handler = Handler(Looper.getMainLooper())
    private var seconds = 90
    private var stopWord = "انتهينا"
    private var exportType = "txt"
    private var exportingFinal = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = 5894 or 1024 or 512

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            AlertDialog.Builder(this)
                .setMessage("حدّث Android System WebView")
                .setPositiveButton("موافق") { _, _ -> finish() }
                .show()
            return
        }

        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        repo = RoomRepository(this)
        store = SessionStore(this)
        build()
        addParticipant()
        adapter.render(repo.all())
        manager = buildManager()
        updateFinalPreview()
    }

    private fun d(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun button(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(49, 82, 57))
        setBackgroundColor(Color.WHITE)
        setPadding(d(5), d(4), d(5), d(4))
        setOnClickListener { action() }
    }

    private fun build() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(239, 244, 239))
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(10), d(8), d(10), d(8))
        }
        root.addView(
            ScrollView(this).apply {
                isFillViewport = true
                addView(page)
            },
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        roomControlsPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(button("رجوع") { finish() }, LinearLayout.LayoutParams(-2, d(42)))
        header.addView(
            TextView(this).apply {
                text = "غرفة الذكاء"
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(49, 82, 57))
            },
            LinearLayout.LayoutParams(0, d(42), 1f)
        )
        page.addView(header)

        topicInput = EditText(this).apply {
            hint = "كلامي: اكتب موضوعك هنا"
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
        }
        page.addView(topicInput, LinearLayout.LayoutParams(-1, d(76)))

        val config = LinearLayout(this)
        timeoutInput = EditText(this).apply {
            hint = "المهلة لكل دور (ث)"
            setText("90")
            inputType = 2
        }
        stopWordInput = EditText(this).apply {
            hint = "كلمة الإيقاف"
            setText("انتهينا")
        }
        config.addView(timeoutInput, LinearLayout.LayoutParams(0, d(50), 1f))
        config.addView(stopWordInput, LinearLayout.LayoutParams(0, d(50), 1f))
        roomControlsPanel.addView(config)

        val controls = LinearLayout(this)
        listOf(
            "ابدأ" to { startRoom() },
            "إيقاف مؤقت" to { manager.pause() },
            "استئناف" to { manager.resume() },
            "إيقاف نهائي" to { manager.stop() }
        ).forEach { (label, action) ->
            controls.addView(button(label, action), LinearLayout.LayoutParams(0, d(44), 1f))
        }
        roomControlsPanel.addView(controls)

        val exports = LinearLayout(this)
        listOf(
            "TXT" to { export("txt") },
            "JSON" to { export("json") },
            "مسح الغرفة" to { clearRoom() }
        ).forEach { (label, action) ->
            exports.addView(button(label, action), LinearLayout.LayoutParams(0, d(42), 1f))
        }
        roomControlsPanel.addView(exports)

        val views = LinearLayout(this)
        views.addView(button("المحادثة") { showConversation() }, LinearLayout.LayoutParams(0, d(42), 1f))
        views.addView(button("جيمناي ١") { showGemini() }, LinearLayout.LayoutParams(0, d(42), 1f))
        views.addView(button("النتيجة النهائية") { showFinal() }, LinearLayout.LayoutParams(0, d(42), 1f))
        roomControlsPanel.addView(views)

        statusText = TextView(this).apply {
            text = "المشارك: جيمناي ١ — ينتظر"
            setTextColor(Color.DKGRAY)
            setPadding(0, d(6), 0, d(6))
        }
        roomControlsPanel.addView(statusText)
        page.addView(folded(roomControlsPanel))

        conversationPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val chatScroll = ScrollView(this).apply { addView(box) }
        conversationPanel.addView(chatScroll, LinearLayout.LayoutParams(-1, d(160)))
        logs = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.rgb(157, 55, 55))
            maxLines = 3
        }
        conversationPanel.addView(logs)
        page.addView(conversationPanel)

        accountPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        left = LinearLayout(this)
        accountPanel.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(this@AiRoomActivity.left)
            }
        )
        roomControlsPanel.addView(accountPanel)

        finalPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(d(8), d(8), d(8), d(8))
        }
        finalPanel.addView(TextView(this).apply {
            text = "النتيجة النهائية"
            textSize = 19f
            setTextColor(Color.rgb(49, 82, 57))
        })
        finalMeta = TextView(this).apply {
            setTextColor(Color.DKGRAY)
            textSize = 12f
        }
        finalPanel.addView(finalMeta)
        finalText = TextView(this).apply {
            setTextColor(Color.BLACK)
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(0, d(10), 0, d(10))
        }
        finalPanel.addView(finalText)
        val finalActions = LinearLayout(this)
        finalActions.addView(button("نسخ") { copyFinal() }, LinearLayout.LayoutParams(0, d(42), 1f))
        finalActions.addView(button("TXT") { exportFinal("txt") }, LinearLayout.LayoutParams(0, d(42), 1f))
        finalActions.addView(button("JSON") { exportFinal("json") }, LinearLayout.LayoutParams(0, d(42), 1f))
        finalPanel.addView(finalActions)
        page.addView(finalPanel)

        webContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            visibility = View.GONE
        }
        root.addView(webContainer, LinearLayout.LayoutParams(-1, 0, 2f))
        setContentView(root)
        adapter = RoomAdapter(this, box)
        renderAccountRows()
    }

    private fun folded(content: View): LinearLayout {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(content)
        val arrow = button("⌃") {}
        arrow.setOnClickListener {
            val hidden = content.visibility != View.GONE
            content.visibility = if (hidden) View.GONE else View.VISIBLE
            arrow.text = if (hidden) "⌄" else "⌃"
        }
        wrap.addView(arrow, LinearLayout.LayoutParams(-1, d(24)))
        return wrap
    }

    private fun addParticipant() {
        participantButtons[participant.id] = button(participant.name) { showGemini() }
    }

    private fun renderAccountRows() {
        left.removeAllViews()
        val account = button("جيمناي ١") { showGemini() }
        account.setBackgroundColor(participant.color)
        left.addView(account, LinearLayout.LayoutParams(d(120), d(42)).apply {
            rightMargin = d(5)
        })
    }

    private fun showConversation() {
        finalPanel.visibility = View.GONE
        accountPanel.visibility = View.GONE
        webContainer.visibility = View.GONE
        conversationPanel.visibility = View.VISIBLE
        participant.webView?.visibility = View.GONE
    }

    private fun showGemini() {
        finalPanel.visibility = View.GONE
        conversationPanel.visibility = View.GONE
        accountPanel.visibility = View.VISIBLE
        webContainer.visibility = View.VISIBLE
        renderAccountRows()
        show(participant.id)
    }

    private fun showFinal() {
        conversationPanel.visibility = View.GONE
        accountPanel.visibility = View.GONE
        webContainer.visibility = View.GONE
        finalPanel.visibility = View.VISIBLE
        participant.webView?.visibility = View.GONE
        updateFinalPreview()
    }

    private fun updateFinalPreview() {
        if (!::finalText.isInitialized) return
        val last = repo.all().lastOrNull()
        if (last == null) {
            finalText.text = "لا توجد نتيجة بعد."
            finalMeta.text = ""
            return
        }
        finalText.text = last.text
        val time = java.text.SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()
        ).format(java.util.Date(last.timestamp))
        finalMeta.text = "آخر تحديث: $time • المشارك: جيمناي ١ • الدورة: ${last.cycle} • الرد: ${last.turn}"
    }

    private fun copyFinal() {
        val last = repo.all().lastOrNull()
        if (last == null) {
            Toast.makeText(this, "لا توجد نتيجة لنسخها", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("النتيجة النهائية", last.text))
        Toast.makeText(this, "تم نسخ النتيجة", Toast.LENGTH_SHORT).show()
    }

    private fun exportFinal(kind: String) {
        if (repo.all().isEmpty()) {
            Toast.makeText(this, "لا توجد نتيجة لتصديرها", Toast.LENGTH_SHORT).show()
            return
        }
        exportingFinal = true
        export(kind)
    }

    private fun clearRoom() {
        AlertDialog.Builder(this)
            .setMessage("مسح سجل غرفة الذكاء؟")
            .setPositiveButton("مسح") { _, _ ->
                if (manager.isRunning()) manager.stop()
                repo.clear()
                adapter.render(emptyList())
                logs.text = ""
                updateFinalPreview()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun buildManager(): TurnManager = TurnManager(
        listOf(participant),
        seconds * 1000L,
        stopWord,
        { _, prompt -> send(prompt) },
        { cancel() },
        { p, text, cycle ->
            p.lastMessage = text
            repo.add(
                RoomMessage(
                    repo.all().size + 1,
                    p.id,
                    p.name,
                    p.color,
                    text,
                    System.currentTimeMillis(),
                    "complete",
                    cycle
                )
            )
            adapter.render(repo.all())
            updateFinalPreview()
        },
        { p, state ->
            p.status = state
            refresh()
        },
        { message -> log(message) },
        { log("انتهت الغرفة") }
    )

    private fun ensureWebView(): WebView {
        participant.webView?.let {
            participant.lastUsedAt = System.currentTimeMillis()
            return it
        }

        val webView = WebView(this)
        WebViewCompat.setProfile(webView, participant.profileName)
        val profile = WebViewCompat.getProfile(webView)
        profile.cookieManager.setAcceptCookie(true)
        profile.cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            loadsImagesAutomatically = true
            userAgentString = "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        }
        webView.setBackgroundColor(Color.WHITE)

        WebViewCompat.addWebMessageListener(
            webView,
            "GeminiRoom",
            setOf(GeminiAdapter.origin)
        ) { _, message, origin, isMainFrame, _ ->
            if (isMainFrame && origin.scheme == "https" && origin.host == GeminiAdapter.host &&
                (origin.port == -1 || origin.port == 443)) {
                runCatching {
                    val json = org.json.JSONObject(message.data)
                    bridge(
                        json.optString("type"),
                        json.optString("text"),
                        json.optString("requestId")
                    )
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean = false

            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                log("WebConsole • ${message.messageLevel()} • ${message.message()}")
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                super.onReceivedError(view, request, error)
                if (request.isForMainFrame) {
                    log("تعذر تحميل صفحة جيمناي: ${error.description}")
                }
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceResponse
            ) {
                super.onReceivedHttpError(view, request, error)
                if (request.isForMainFrame && error.statusCode >= 400) {
                    log("استجابة جيمناي: HTTP ${error.statusCode}")
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (runCatching { Uri.parse(url).host }.getOrNull() == GeminiAdapter.host) {
                    view.evaluateJavascript(ConnectorScript.observer(GeminiAdapter.config()), null)
                    participant.loggedIn = true
                    val prompt = queuedPrompts[participant.id]
                    if (prompt != null && participant.sending) {
                        requestIds.remove(participant.id)
                        sendNow(view, prompt)
                    }
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean = request.url.scheme != "https"
        }

        participant.webView = webView
        participant.lastUsedAt = System.currentTimeMillis()
        webContainer.addView(webView, FrameLayout.LayoutParams(-1, -1))

        val savedState = store.restore(participant)
        if (savedState != null) {
            runCatching { webView.restoreState(savedState) }
        }
        if (webView.url.isNullOrBlank()) {
            webView.loadUrl(store.url(participant))
        }
        webView.visibility = View.VISIBLE
        return webView
    }

    private fun send(prompt: String) {
        showGemini()
        queuedPrompts[participant.id] = prompt
        val webView = ensureWebView()
        val host = runCatching { Uri.parse(webView.url ?: "").host }.getOrNull()
        if (host == GeminiAdapter.host && webView.progress >= 100) {
            sendNow(webView, prompt)
        }
    }

    private fun sendNow(webView: WebView, prompt: String) {
        if (!participant.sending) return
        val requestId = requestIds.getOrPut(participant.id) { UUID.randomUUID().toString() }
        webView.evaluateJavascript(
            ConnectorScript.send(GeminiAdapter.config(), prompt, requestId),
            null
        )
    }

    private fun cancel() {
        val config = GeminiAdapter.config()
        participant.webView?.evaluateJavascript(
            """(() => {
                const c = $config;
                for (const selector of c.stop) {
                  const button = document.querySelector(selector);
                  if (button && !button.disabled) { button.click(); break; }
                }
                if (window.__geminiRoomArm) window.__geminiRoomArm("");
            })()""",
            null
        )
        requestIds.remove(participant.id)
        queuedPrompts.remove(participant.id)
    }

    private fun show(id: String) {
        if (id != participant.id) return
        finalPanel.visibility = View.GONE
        conversationPanel.visibility = View.GONE
        accountPanel.visibility = View.VISIBLE
        webContainer.visibility = View.VISIBLE
        val webView = ensureWebView()
        webView.visibility = View.VISIBLE
        webView.bringToFront()
        refresh()
    }

    private fun bridge(type: String, text: String, token: String) {
        if (type == "ready") return
        if (token.isBlank() || requestIds[participant.id] != token) {
            if (type == "error") log(text)
            return
        }
        when (type) {
            "not-ready" -> {
                val prompt = queuedPrompts[participant.id] ?: return
                handler.postDelayed({
                    val webView = participant.webView
                    if (requestIds[participant.id] == token &&
                        manager.isRunning() && participant.sending &&
                        webView != null &&
                        runCatching { Uri.parse(webView.url ?: "").host }.getOrNull() == GeminiAdapter.host &&
                        webView.progress >= 100) {
                        sendNow(webView, prompt)
                    }
                }, 850)
            }
            "writing" -> manager.onWriting(participant.id)
            "sent" -> {
                queuedPrompts.remove(participant.id)
                manager.onSent(participant.id)
            }
            "complete" -> {
                requestIds.remove(participant.id)
                manager.onComplete(participant.id, text)
            }
            "error" -> {
                requestIds.remove(participant.id)
                queuedPrompts.remove(participant.id)
                manager.onError(participant.id, text)
            }
        }
    }

    private fun refresh() {
        participantButtons[participant.id]?.alpha = if (participant.enabled) 1f else 0.3f
        if (::statusText.isInitialized) {
            val state = when (participant.status) {
                ParticipantStatus.WRITING -> "يكتب"
                ParticipantStatus.WAITING -> "ينتظر"
                ParticipantStatus.STOPPED -> "متوقف"
                ParticipantStatus.ERROR -> "خطأ"
            }
            statusText.text = "${participant.name}: $state"
        }
    }

    private fun log(message: String) {
        runOnUiThread {
            if (::logs.isInitialized) logs.append("• $message\n")
        }
    }

    private fun startRoom() {
        val topic = topicInput.text.toString().trim()
        if (topic.isBlank()) {
            Toast.makeText(this, "اكتب موضوعك في خانة كلامي أولاً", Toast.LENGTH_SHORT).show()
            topicInput.requestFocus()
            return
        }
        if (manager.isRunning()) manager.stop()
        manager.destroy()
        if (!participant.enabled) return

        repo.clear()
        adapter.render(emptyList())
        logs.text = ""
        seconds = (timeoutInput.text.toString().toIntOrNull() ?: 90).coerceAtLeast(10)
        stopWord = stopWordInput.text.toString().trim().ifBlank { "انتهينا" }
        manager = buildManager()
        showGemini()
        manager.start(topic)
    }

    private fun export(kind: String) {
        exportType = kind
        startActivityForResult(
            android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = if (kind == "json") "application/json" else "text/plain"
                putExtra(
                    android.content.Intent.EXTRA_TITLE,
                    if (kind == "json") "ai-room.json" else "ai-room.txt"
                )
            },
            71
        )
    }

    @Deprecated("Deprecated")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 71 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val last = repo.all().lastOrNull()
            val output = if (exportingFinal) {
                if (exportType == "json") {
                    org.json.JSONObject()
                        .put("participant", last?.participantName)
                        .put("timestamp", last?.timestamp ?: 0L)
                        .put("text", last?.text ?: "")
                        .toString(2)
                } else last?.text.orEmpty()
            } else if (exportType == "json") repo.exportJson() else repo.exportTxt()
            exportingFinal = false
            runCatching {
                contentResolver.openOutputStream(uri)?.use { it.write(output.toByteArray()) }
            }
        }
    }

    override fun onPause() {
        participant.webView?.let { webView ->
            runCatching {
                val state = Bundle()
                webView.saveState(state)
                store.save(participant, state, webView.url)
                WebViewCompat.getProfile(webView).cookieManager.flush()
                webView.onPause()
            }
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::manager.isInitialized) manager.destroy()
        participant.webView?.let { webView ->
            runCatching {
                val state = Bundle()
                webView.saveState(state)
                store.save(participant, state, webView.url)
                WebViewCompat.getProfile(webView).cookieManager.flush()
                webView.stopLoading()
                webView.destroy()
            }
        }
        super.onDestroy()
    }
}
