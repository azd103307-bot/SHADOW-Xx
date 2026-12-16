package com.shadowx.airoom

import android.graphics.Color
import android.webkit.WebView

enum class ParticipantStatus { WRITING, WAITING, STOPPED, ERROR }

data class Participant(
    val id: String,
    val name: String,
    val color: Int,
    val role: String,
    val profileName: String,
    var webView: WebView? = null,
    var status: ParticipantStatus = ParticipantStatus.WAITING,
    var sending: Boolean = false,
    var enabled: Boolean = true,
    var lastUsedAt: Long = 0L,
    var lastMessage: String = "",
    var loggedIn: Boolean = false
)

object RoomParticipants {
    fun create(): List<Participant> = listOf(
        Participant(
            id = GeminiAdapter.participantId,
            name = GeminiAdapter.participantName,
            color = Color.rgb(66, 133, 244),
            role = "طوّر الرد السابق وأكمله بدقة، ولا تبدأ من الصفر.",
            profileName = GeminiAdapter.profileName
        )
    )
}

data class RoomMessage(
    val turn: Int,
    val participantId: String,
    val participantName: String,
    val color: Int,
    val text: String,
    val timestamp: Long,
    val status: String,
    val cycle: Int = 1
)
