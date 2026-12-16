package com.shadowx.airoom

import org.json.JSONArray
import org.json.JSONObject

/** The only supported participant and website in the standalone room. */
object GeminiAdapter {
    const val participantId = "gemini-1"
    const val participantName = "جيمناي ١"
    const val host = "gemini.google.com"
    const val origin = "https://gemini.google.com"
    const val url = "https://gemini.google.com/app"
    const val profileName = "gemini_room_account_1"

    private val input = JSONArray()
        .put("rich-textarea [contenteditable='true']")
        .put("rich-textarea .ql-editor")
        .put(".ql-editor")
        .put("rich-textarea")
        .put("[contenteditable='true']")

    private val send = JSONArray()
        .put("button[aria-label*='Send']")
        .put("button[aria-label*='send']")
        .put("button[aria-label*='إرسال']")
        .put("button[aria-label*='Submit']")

    private val response = JSONArray()
        .put("model-response-text")
        .put("message-content")

    private val stop = JSONArray()
        .put("button[aria-label*='Stop']")
        .put("button[aria-label*='stop']")
        .put("button[aria-label*='إيقاف']")
        .put("button[aria-label*='إيقاف التوليد']")

    fun config(): String = JSONObject()
        .put("input", input)
        .put("send", send)
        .put("response", response)
        .put("stop", stop)
        .toString()
}
