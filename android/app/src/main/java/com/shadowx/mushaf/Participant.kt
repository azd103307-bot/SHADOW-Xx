package com.shadowx.mushaf

import android.graphics.Color
import android.webkit.WebView

enum class ParticipantStatus { WRITING, WAITING, STOPPED, ERROR }

data class Participant(
    val id: String,
    val name: String,
    val color: Int,
    val role: String,
    val openingMessage: String,
    val profileName: String,
    val webView: WebView,
    var status: ParticipantStatus = ParticipantStatus.WAITING,
    var sending: Boolean = false
)

data class RoomMessage(
    val turn: Int,
    val participantId: String,
    val participantName: String,
    val color: Int,
    val text: String,
    val timestamp: Long,
    val status: String
)

object RoomParticipants {
    val names = listOf("المقترح", "المعترض", "الحَكَم", "الملخّص", "كاتب النتيجة")
    val colors = listOf(
        Color.rgb(48,112,76), Color.rgb(44,111,150), Color.rgb(165,112,43),
        Color.rgb(119,85,155), Color.rgb(158,76,91)
    )
    val roles = listOf(
        "أنت المقترح. قدم حلاً أولياً واضحاً مع أسبابه.",
        "أنت المعترض. افحص المقترح وابحث عن نقاط الضعف والمخاطر والبدائل.",
        "أنت الحكم. قارن الآراء بحياد وميّز الحقائق عن الافتراضات.",
        "أنت الملخص. لخص نقاط الاتفاق والاختلاف وما تم التوصل إليه.",
        "أنت كاتب النتيجة النهائية. اكتب خلاصة عملية وتوصية واضحة."
    )
}
