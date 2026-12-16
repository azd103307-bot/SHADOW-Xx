package com.shadowx.airoom

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import java.util.UUID

/** Holds the single browser window and bridges it to the persistent turn manager. */
object GeminiRuntime {
    val participant: Participant = RoomParticipants.create().single()
    @Volatile var webView: WebView? = null
    @Volatile var manager: TurnManager? = null
    @Volatile var activity: AiRoomActivity? = null
    @Volatile var repository: RoomRepository? = null
    @Volatile var networkAvailable: Boolean = false
    val requestIds = mutableMapOf<String, String>()
    val queuedPrompts = mutableMapOf<String, String>()
    private val main = Handler(Looper.getMainLooper())

    fun dispatchPrompt(prompt: String) {
        main.post {
            queuedPrompts[participant.id] = prompt
            val view = webView ?: activity?.ensureWebViewForRuntime() ?: return@post
            if (runCatching { Uri.parse(view.url ?: "").host }.getOrNull() == GeminiAdapter.host &&
                view.progress >= 100) sendNow(view, prompt)
        }
    }

    private fun sendNow(view: WebView, prompt: String) {
        val id = requestIds.getOrPut(participant.id) { UUID.randomUUID().toString() }
        view.evaluateJavascript(ConnectorScript.send(GeminiAdapter.config(), prompt, id), null)
    }

    fun onGeminiPageReady(view: WebView, url: String) {
        if (runCatching { Uri.parse(url).host }.getOrNull() != GeminiAdapter.host) return
        view.evaluateJavascript(ConnectorScript.observer(GeminiAdapter.config()), null)
        participant.loggedIn = true
        queuedPrompts[participant.id]?.let { if (participant.sending) sendNow(view, it) }
        manager?.resumeRestored()
    }

    fun handleBridge(type: String, text: String, token: String) {
        main.post {
            if (type == "ready") return@post
            if (token.isBlank() || requestIds[participant.id] != token) {
                if (type == "error") activity?.appendRuntimeLog(text)
                return@post
            }
            when (type) {
                "writing" -> manager?.onWriting(participant.id)
                "sent" -> {
                    queuedPrompts.remove(participant.id)
                    manager?.onSent(participant.id)
                }
                "complete" -> {
                    requestIds.remove(participant.id)
                    manager?.onComplete(participant.id, text)
                }
                "not-ready", "error" -> {
                    requestIds.remove(participant.id)
                    manager?.onError(participant.id, text.ifBlank { "تعذر الإرسال إلى Gemini" })
                }
            }
        }
    }

    fun cancelCurrent() {
        val config = GeminiAdapter.config()
        webView?.evaluateJavascript(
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

    fun networkChanged(available: Boolean) {
        networkAvailable = available
        main.post {
            if (available) manager?.resumeForNetwork() else manager?.pauseForNetwork()
            activity?.onNetworkAvailabilityChanged(available)
        }
    }

    fun pageFailed(description: String) {
        main.post {
            activity?.appendRuntimeLog("تعذر تحميل صفحة جيمناي: $description")
            if (participant.sending && manager?.isRunning() == true) {
                manager?.onError(participant.id, description)
            }
        }
    }
}
