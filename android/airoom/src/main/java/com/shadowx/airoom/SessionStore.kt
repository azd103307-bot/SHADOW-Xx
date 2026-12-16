package com.shadowx.airoom

import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.util.Base64
import org.json.JSONObject
import java.io.File

/** One saved browser session for the single Gemini 1 account. */
class SessionStore(context: Context) {
    private val sessionFile = File(context.filesDir, "gemini-account-1-session.json")

    fun save(participant: Participant, state: Bundle, url: String?) {
        runCatching {
            val parcel = Parcel.obtain()
            parcel.writeBundle(state)
            val bytes = parcel.marshall()
            parcel.recycle()

            participant.loggedIn = url?.contains(GeminiAdapter.host, ignoreCase = true) == true &&
                !url.contains("accounts.google.com", ignoreCase = true)

            sessionFile.writeText(
                JSONObject()
                    .put("profile", participant.profileName)
                    .put("state", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    .put("lastMessage", participant.lastMessage)
                    .put("loggedIn", participant.loggedIn)
                    .put("url", url?.takeIf { it.isNotBlank() } ?: GeminiAdapter.url)
                    .toString(),
                Charsets.UTF_8
            )
        }
    }

    fun restore(participant: Participant): Bundle? = runCatching {
        if (!sessionFile.exists()) return null
        val saved = JSONObject(sessionFile.readText())
        if (saved.optString("profile") != participant.profileName) return null

        participant.lastMessage = saved.optString("lastMessage")
        participant.loggedIn = saved.optBoolean("loggedIn")
        val bytes = Base64.decode(saved.optString("state"), Base64.DEFAULT)
        val parcel = Parcel.obtain()
        parcel.unmarshall(bytes, 0, bytes.size)
        parcel.setDataPosition(0)
        val state = parcel.readBundle(javaClass.classLoader)
        parcel.recycle()
        state
    }.getOrNull()

    fun url(participant: Participant): String = runCatching {
        if (sessionFile.exists()) {
            JSONObject(sessionFile.readText()).optString("url").ifBlank { GeminiAdapter.url }
        } else {
            GeminiAdapter.url
        }
    }.getOrDefault(GeminiAdapter.url)
}
