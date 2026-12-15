package com.shadowx.mushaf
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

object SiteAdapter {
    data class Site(
        val id: String,
        val name: String,
        val url: String,
        val host: String,
        val sessions: Int,
        val input: List<String>,
        val send: List<String>,
        val response: List<String>,
        val stop: List<String>,
        val colors: List<Int>,
        val inputMethod: String = "native"
    ) {
        val origin: String get() = "https://$host"
    }

    private fun colors(a: Int, b: Int, c: Int) = listOf(a, b, c, a)

    // ChatGPT is the only provider in this room. Existing on-device session files
    // are deliberately left untouched; the first five profile names remain stable.
    val sites = listOf(
        Site(
            "chatgpt",
            "ChatGPT",
            "https://chatgpt.com/",
            "chatgpt.com",
            10,
            listOf("#prompt-textarea", "textarea", "[contenteditable=true]"),
            listOf("[data-testid=send-button]", "button[aria-label*=Send]", "button[aria-label*=إرسال]"),
            listOf("[data-message-author-role=assistant]", "[data-testid*=conversation-turn]"),
            listOf("[data-testid=stop-button]", "button[aria-label*=Stop]"),
            colors(Color.rgb(16, 185, 129), Color.rgb(5, 150, 105), Color.rgb(52, 211, 153))
        )
    )

    fun config(site: Site): String = JSONObject()
        .put("input", JSONArray(site.input))
        .put("send", JSONArray(site.send))
        .put("response", JSONArray(site.response))
        .put("stop", JSONArray(site.stop))
        .put("method", site.inputMethod)
        .toString()
}
