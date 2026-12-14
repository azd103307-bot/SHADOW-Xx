package com.shadowx.mushaf

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID

class AiRoomActivity : Activity() {
    private val participants = mutableListOf<Participant>()
    private lateinit var repository: RoomRepository
    private lateinit var adapter: RoomAdapter
    private lateinit var manager: TurnManager

    private lateinit var conversationPanel: LinearLayout
    private lateinit var accountPanel: LinearLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var messagesBox: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var maxInput: EditText
    private lateinit var timeoutInput: EditText
    private lateinit var stopWordInput: EditText
    private var exportType = "txt"
    private var selectedProfile = 0
    private var activeRequestId = ""
    private var lifecyclePaused = false

    private val bus = RoomBus { participantId, type, text, requestId ->
        runOnUiThread {
            handleBridge(participantId, type, text, requestId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            AlertDialog.Builder(this)
                .setTitle("ميزة غير مدعومة")
                .setMessage("إصدار Android System WebView المثبت لا يدعم Multi-Profile وWebMessageListener. حدّث WebView ثم أعد المحاولة.")
                .setPositiveButton("موافق") { _, _ -> finish() }
                .show()
            return
        }

        repository = RoomRepository(this)
        buildScreen()
        createParticipants()
        adapter.render(repository.all())
        createManager(20, 90, "انتهينا", false)
        showAccounts()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.rgb(239, 244, 239))
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(button("رجوع") { finish() })
        header.addView(TextView(this).apply {
            text = "غرفة الذكاء"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(49, 82, 57))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        val config = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        maxInput = EditText(this).apply {
            hint = "حد الرسائل"
            setText("20")
            inputType = 2
        }
        timeoutInput = EditText(this).apply {
            hint = "المهلة (ث)"
            setText("90")
            inputType = 2
        }
        stopWordInput = EditText(this).apply {
            hint = "كلمة الإيقاف"
            setText("انتهينا")
        }
        config.addView(maxInput, LinearLayout.LayoutParams(0, dp(50), 1f))
        config.addView(timeoutInput, LinearLayout.LayoutParams(0, dp(50), 1f))
        config.addView(stopWordInput, LinearLayout.LayoutParams(0, dp(50), 1.2f))
        root.addView(config)

        val stopAtTimeout = CheckBox(this).apply {
            tag = "stopAtTimeout"
            text = "إيقاف الغرفة عند انتهاء المهلة"
            isChecked = false
            setTextColor(Color.DKGRAY)
        }
        root.addView(stopAtTimeout)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(button("ابدأ") { askTopic(stopAtTimeout.isChecked) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(button("إيقاف مؤقت") { manager.pause() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(button("استئناف") { manager.resume() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(button("إيقاف نهائي") { manager.stop() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        root.addView(controls)

        val exportControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        exportControls.addView(button("TXT") { export("txt") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        exportControls.addView(button("JSON") { export("json") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        exportControls.addView(button("مسح الغرفة") { confirmClear() }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(exportControls)

        val viewControls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        viewControls.addView(button("المحادثة") { showConversation() }, LinearLayout.LayoutParams(0, dp(42), 1f))
        viewControls.addView(button("الحسابات") { showAccounts() }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(viewControls)

        statusText = TextView(this).apply {
            text = "المشاركون: ينتظرون"
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(statusText)

        conversationPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val chatScroll = ScrollView(this)
        messagesBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        chatScroll.addView(messagesBox)
        conversationPanel.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        logText = TextView(this).apply {
            setTextColor(Color.rgb(157, 55, 55))
            textSize = 12f
            setPadding(0, dp(6), 0, dp(6))
        }
        conversationPanel.addView(logText)
        root.addView(conversationPanel, LinearLayout.LayoutParams(-1, 0, 1f))

        accountPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val profileTabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        RoomParticipants.names.forEachIndexed { index, name ->
            profileTabs.addView(
                button("حساب ${index + 1}") { showProfile(index) },
                LinearLayout.LayoutParams(0, dp(42), 1f)
            )
        }
        accountPanel.addView(profileTabs)

        accountPanel.addView(TextView(this).apply {
            text = "سجّل الدخول في كل حساب من تبويبه. لكل تبويب ملفات تعريف ارتباط مستقلة."
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(5), 0, dp(5))
        })

        webContainer = FrameLayout(this)
        accountPanel.addView(webContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(accountPanel, LinearLayout.LayoutParams(-1, 0, 1f))

        setContentView(root)
        adapter = RoomAdapter(this, messagesBox)
    }

    private fun createParticipants() {
        repeat(5) { index ->
            val webView = WebView(this)

            // setProfile must run before settings, navigation, JavaScript, or evaluateJavascript.
            WebViewCompat.setProfile(
                webView,
                "bnm_ai_room_profile_${index + 1}"
            )

            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.databaseEnabled = true
            webView.settings.javaScriptCanOpenWindowsAutomatically = false
            webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webView.settings.allowFileAccess = false
            webView.settings.allowContentAccess = false
            webView.settings.loadsImagesAutomatically = true
            webView.settings.cacheMode = WebSettings.LOAD_DEFAULT
            webView.setBackgroundColor(Color.WHITE)

            bus.attach(webView, "p${index + 1}")

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    val uri = runCatching { Uri.parse(url) }.getOrNull()
                    if (uri?.scheme == "https" && uri.host == "chatgpt.com") {
                        view.evaluateJavascript(ConnectorScript.observer(), null)
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    if (!request.isForMainFrame) return false
                    val uri = request.url
                    if (uri.scheme != "https") return true
                    val host = uri.host ?: return true
                    return !(
                        host == "chatgpt.com" ||
                        host.endsWith(".chatgpt.com") ||
                        host == "openai.com" ||
                        host.endsWith(".openai.com") ||
                        host == "accounts.google.com" ||
                        host == "google.com" ||
                        host == "www.google.com"
                    )
                }
            }

            webView.webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    request.deny()
                }
            }

            webContainer.addView(
                webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            participants += Participant(
                id = "p${index + 1}",
                name = RoomParticipants.names[index],
                color = RoomParticipants.colors[index],
                role = RoomParticipants.roles[index],
                openingMessage = RoomParticipants.roles[index],
                profileName = "bnm_ai_room_profile_${index + 1}",
                webView = webView
            )

            webView.visibility = View.GONE
            webView.loadUrl("https://chatgpt.com/")
        }
    }

    private fun createManager(
        maxMessages: Int,
        timeoutSeconds: Int,
        stopWord: String,
        stopOnTimeout: Boolean
    ) {
        manager = TurnManager(
            participants = participants,
            maxMessages = maxMessages.coerceIn(1, 200),
            timeoutMs = timeoutSeconds.coerceIn(5, 600) * 1000L,
            stopWord = stopWord,
            stopOnTimeout = stopOnTimeout,
            transcriptProvider = {
                repository.all().joinToString("\n\n") {
                    "${it.participantName}: ${it.text}"
                }
            },
            onPrompt = { participant, prompt -> sendPrompt(participant, prompt) },
            onCancel = { participant -> cancelPrompt(participant) },
            onMessage = { participant, text ->
                repository.add(
                    RoomMessage(
                        turn = repository.all().size + 1,
                        participantId = participant.id,
                        participantName = participant.name,
                        color = participant.color,
                        text = text,
                        timestamp = System.currentTimeMillis(),
                        status = "complete"
                    )
                )
                adapter.render(repository.all())
            },
            onStatus = { participant, status ->
                participant.status = status
                if (status == ParticipantStatus.STOPPED ||
                    status == ParticipantStatus.ERROR ||
                    status == ParticipantStatus.WAITING) {
                    participant.sending = false
                }
                refreshStatuses()
            },
            onLog = { appendLog(it) },
            onFinished = { appendLog("انتهت الغرفة") }
        )
    }

    private fun askTopic(stopOnTimeout: Boolean) {
        val topicInput = EditText(this).apply {
            hint = "موضوع النقاش أو المهمة"
        }

        AlertDialog.Builder(this)
            .setTitle("ابدأ غرفة الذكاء")
            .setMessage("تأكد من تسجيل الدخول في الحسابات الخمسة من تبويب الحسابات.")
            .setView(topicInput)
            .setPositiveButton("ابدأ") { _, _ ->
                val topic = topicInput.text.toString().trim()
                if (topic.isBlank()) {
                    appendLog("لم تبدأ الغرفة: اكتب موضوعاً أولاً")
                    return@setPositiveButton
                }

                if (manager.isRunning()) manager.stop()
                repository.clear()
                adapter.render(emptyList())
                logText.text = ""

                createManager(
                    maxMessages = maxInput.text.toString().toIntOrNull() ?: 20,
                    timeoutSeconds = timeoutInput.text.toString().toIntOrNull() ?: 90,
                    stopWord = stopWordInput.text.toString().ifBlank { "انتهينا" },
                    stopOnTimeout = stopOnTimeout
                )

                showConversation()
                manager.start(topic)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun sendPrompt(participant: Participant, prompt: String) {
        val uri = runCatching { Uri.parse(participant.webView.url ?: "") }.getOrNull()
        if (uri?.scheme != "https" || uri.host != "chatgpt.com") {
            manager.onError(participant.id, "نافذة المشارك ليست على chatgpt.com")
            return
        }

        activeRequestId = UUID.randomUUID().toString()
        val token = activeRequestId

        participant.webView.evaluateJavascript(
            ConnectorScript.sendPrompt(prompt, token),
            null
        )
    }

    private fun cancelPrompt(participant: Participant) {
        participant.webView.evaluateJavascript(
            ConnectorScript.stopGeneration(),
            null
        )
        activeRequestId = ""
    }

    private fun handleBridge(
        participantId: String,
        type: String,
        text: String,
        requestId: String
    ) {
        val participant = participants.firstOrNull { it.id == participantId } ?: return

        if (type == "ready") {
            appendLog("${participant.name}: جاهز")
            return
        }

        if (requestId.isBlank() || requestId != activeRequestId) {
            if (type == "error" && requestId.isBlank()) {
                appendLog("${participant.name}: $text")
            }
            return
        }

        when (type) {
            "writing" -> manager.onWriting(participantId)
            "sent" -> manager.onSent(participantId)
            "complete" -> {
                activeRequestId = ""
                manager.onComplete(participantId, text)
            }
            "error" -> {
                activeRequestId = ""
                manager.onError(participantId, text)
            }
        }
    }

    private fun refreshStatuses() {
        statusText.text = participants.joinToString("   ") { participant ->
            val label = when (participant.status) {
                ParticipantStatus.WRITING -> "يكتب الآن"
                ParticipantStatus.WAITING -> "ينتظر"
                ParticipantStatus.STOPPED -> "متوقف"
                ParticipantStatus.ERROR -> "خطأ"
            }
            "${participant.name}: $label"
        }
    }

    private fun appendLog(message: String) {
        runOnUiThread { logText.append("• $message\n") }
    }

    private fun showConversation() {
        accountPanel.visibility = View.GONE
        conversationPanel.visibility = View.VISIBLE
        participants.forEach { it.webView.visibility = View.GONE }
    }

    private fun showAccounts() {
        conversationPanel.visibility = View.GONE
        accountPanel.visibility = View.VISIBLE
        showProfile(selectedProfile)
    }

    private fun showProfile(index: Int) {
        selectedProfile = index
        participants.forEachIndexed { i, participant ->
            participant.webView.visibility = if (i == index) View.VISIBLE else View.GONE
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage("مسح سجل غرفة الذكاء؟")
            .setPositiveButton("مسح") { _, _ ->
                if (manager.isRunning()) manager.stop()
                repository.clear()
                adapter.render(emptyList())
                logText.text = ""
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun export(kind: String) {
        exportType = kind
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (kind == "json") "application/json" else "text/plain"
            putExtra(
                Intent.EXTRA_TITLE,
                if (kind == "json") "ai-room.json" else "ai-room.txt"
            )
        }
        startActivityForResult(intent, 71)
    }

    @Deprecated("Deprecated Android callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 71 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val content = if (exportType == "json") {
                repository.exportJson()
            } else {
                repository.exportTxt()
            }

            runCatching {
                contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                appendLog("تم تصدير المحادثة")
            }.onFailure {
                appendLog("فشل التصدير: ${it.message}")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        participants.forEach { it.webView.onResume() }
        if (lifecyclePaused) {
            lifecyclePaused = false
            manager.resume()
        }
    }

    override fun onPause() {
        if (::manager.isInitialized && manager.isRunning()) {
            lifecyclePaused = true
            manager.pause()
        }
        participants.forEach { it.webView.onPause() }
        super.onPause()
    }

    override fun onDestroy() {
        if (::manager.isInitialized) manager.destroy()
        participants.forEach { participant ->
            runCatching {
                participant.webView.stopLoading()
                participant.webView.destroy()
            }
        }
        super.onDestroy()
    }
}
