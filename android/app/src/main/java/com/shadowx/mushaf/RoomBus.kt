package com.shadowx.mushaf

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

class RoomBus(
    private val onEvent: (String, String, String, String) -> Unit
) {
    fun attach(webView: WebView, participantId: String) {
        check(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            "إصدار Android System WebView لا يدعم WebMessageListener"
        }

        WebViewCompat.addWebMessageListener(
            webView,
            "BnmRoom",
            setOf("https://chatgpt.com")
        ) { _, message, sourceOrigin, isMainFrame, _ ->

            val trusted =
                sourceOrigin.scheme == "https" &&
                sourceOrigin.host == "chatgpt.com" &&
                (sourceOrigin.port == -1 || sourceOrigin.port == 443)

            if (!isMainFrame || !trusted) return@addWebMessageListener

            try {
                val raw = message.data
                if (raw.isNullOrBlank()) return@addWebMessageListener
                val data = JSONObject(raw)
                onEvent(
                    participantId,
                    data.optString("type"),
                    data.optString("text"),
                    data.optString("requestId")
                )
            } catch (error: Exception) {
                onEvent(
                    participantId,
                    "error",
                    "تعذر تحليل رسالة الجسر: ${error.message}",
                    ""
                )
            }
        }
    }
}
