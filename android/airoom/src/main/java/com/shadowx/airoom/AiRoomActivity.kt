package com.shadowx.airoom

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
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

class AiRoomActivity : Activity() {
    private val participant get() = GeminiRuntime.participant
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

    private val requestIds get() = GeminiRuntime.requestIds
    private val queuedPrompts get() = GeminiRuntime.queuedPrompts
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
        GeminiRuntime.activity = this
        repo = GeminiRuntime.repository ?: RoomRepository(this).also { GeminiRuntime.repository = it }
        store = SessionStore(this)
        val savedRun = repo.loadRunState()
        if (!savedRun.isNullOrBlank()) {
            runCatching {
                val saved = org.json.JSONObject(savedRun)
                seconds = (saved.optLong("waitMillis", 90_000L) / 1000L).toInt().coerceAtLeast(10)
                stopWord = saved.optString("stopWord", "انتهينا")
            }
        }
        build()
        addParticipant()
        adapter.render(repo.all())
        manager = GeminiRuntime.manager ?: buildManager().also {
            it.restore(savedRun)
            GeminiRuntime.manager = it
        }
        requestNotificationPermissionOnce()
        updateFinalPreview()
        if (manager.isRunning()) {
            startForegroundRunService()
            showGemini()
            val view = ensureWebView()
            if (view.progress >= 100 && Uri.parse(view.url ?: "").host == GeminiAdapter.host) {
                GeminiRuntime.onGeminiPageReady(view, view.url ?: GeminiAdapter.url)
            }
        }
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
        { _, prompt -> GeminiRuntime.dispatchPrompt(prompt) },
        { GeminiRuntime.cancelCurrent() },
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
            runOnUiThread {
                adapter.render(repo.all())
                updateFinalPreview()
            }
        },
        { p, state ->
            p.status = state
            runOnUiThread { refresh() }
        },
        { message -> log(message) },
        { state -> repo.saveRunState(state) },
        {
            repo.saveRunState(null)
            runOnUiThread { stopForegroundRunService() }
        }
    )

    internal fun ensureWebViewForRuntime(): WebView = ensureWebView()

    private fun ensureWebView(): WebView {
        GeminiRuntime.webView?.let { existing ->
            participant.webView = existing
            (existing.parent as? android.view.ViewGroup)?.removeView(existing)
            if (existing.parent == null) webContainer.addView(existing, FrameLayout.LayoutParams(-1, -1))
            participant.lastUsedAt = System.currentTimeMillis()
            existing.visibility = View.VISIBLE
            if (existing.progress >= 100 && Uri.parse(existing.url ?: "").host == GeminiAdapter.host) {
                GeminiRuntime.onGeminiPageReady(existing, existing.url ?: GeminiAdapter.url)
            }
            return existing
        }

        val webView = WebView(applicationContext)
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
                    GeminiRuntime.handleBridge(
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
                    GeminiRuntime.pageFailed(error.description?.toString() ?: "Network error")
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
                GeminiRuntime.onGeminiPageReady(view, url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean = request.url.scheme != "https"
        }

        participant.webView = webView
        GeminiRuntime.webView = webView
        participant.lastUsedAt = System.currentTimeMillis()
        webContainer.addView(webView, FrameLayout.LayoutParams(-1, -1))

        val savedState = store.restore(participant)
        val restored = savedState != null &&
            runCatching { webView.restoreState(savedState) != null }.getOrDefault(false)
        if (!restored && webView.url.isNullOrBlank()) {
            webView.loadUrl(store.url(participant))
        }
        webView.visibility = View.VISIBLE
        return webView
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
        manager.destroy()
        manager = buildManager()
        GeminiRuntime.manager = manager
        startForegroundRunService()
        showGemini()
        manager.start(topic)
    }

    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("room_permissions", MODE_PRIVATE)
        if (!prefs.getBoolean("notification_permission_requested", false)) {
            prefs.edit().putBoolean("notification_permission_requested", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4109)
        }
    }

    private fun startForegroundRunService() {
        val intent = Intent(this, GeminiForegroundService::class.java)
            .setAction(GeminiForegroundService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
    }

    private fun stopForegroundRunService() {
        stopService(Intent(this, GeminiForegroundService::class.java))
    }

    internal fun onNetworkAvailabilityChanged(available: Boolean) {
        runOnUiThread {
            if (!available) statusText.text = "بانتظار الشبكة" else refresh()
        }
    }

    internal fun appendRuntimeLog(message: String) {
        log(message)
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

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        showGemini()
    }

    override fun onResume() {
        super.onResume()
        GeminiRuntime.activity = this
        adapter.render(repo.all())
        if (!GeminiRuntime.networkAvailable && manager.isRunning()) {
            onNetworkAvailabilityChanged(false)
        } else {
            refresh()
        }
        if (manager.isRunning()) {
            startForegroundRunService()
            val view = ensureWebView()
            if (view.progress >= 100 && Uri.parse(view.url ?: "").host == GeminiAdapter.host) {
                GeminiRuntime.onGeminiPageReady(view, view.url ?: GeminiAdapter.url)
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
            }
        }
        super.onPause()
    }

    override fun onDestroy() {
        participant.webView?.let { webView ->
            runCatching {
                val state = Bundle()
                webView.saveState(state)
                store.save(participant, state, webView.url)
                WebViewCompat.getProfile(webView).cookieManager.flush()
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                GeminiRuntime.webView = webView
            }
        }
        if (GeminiRuntime.activity === this) GeminiRuntime.activity = null
        // The foreground service owns the live run. Preserve the WebView and turn manager.
        super.onDestroy()
    }
}
