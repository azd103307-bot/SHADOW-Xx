package com.shadowx.mushaf

import android.os.Handler
import android.os.Looper

class TurnManager(
    private val participants: List<Participant>,
    private val maxMessages: Int,
    private val timeoutMs: Long,
    private val stopWord: String,
    private val stopOnTimeout: Boolean,
    private val transcriptProvider: () -> String,
    private val onPrompt: (Participant, String) -> Unit,
    private val onCancel: (Participant) -> Unit,
    private val onMessage: (Participant, String) -> Unit,
    private val onStatus: (Participant, ParticipantStatus) -> Unit,
    private val onLog: (String) -> Unit,
    private val onFinished: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var index = 0
    private var completedTurns = 0
    private var retryCount = 0
    private var active = false
    private var paused = false
    private var stopped = false
    private var topic = ""
    private var currentPrompt = ""
    private var pendingCompletion: Pair<String, String>? = null

    private val timeoutRunnable = Runnable {
        val participant = current() ?: return@Runnable
        onLog("انتهت مهلة الدور لدى ${participant.name}")
        participant.sending = false
        onCancel(participant)
        onStatus(participant, ParticipantStatus.ERROR)

        if (stopOnTimeout) {
            onLog("إعداد المهلة: إيقاف الغرفة عند انتهاء الوقت")
            stop()
        } else {
            completedTurns++
            advanceAfterFailure()
        }
    }

    fun current(): Participant? = participants.getOrNull(index)
    fun isRunning(): Boolean = active && !stopped
    fun isPaused(): Boolean = paused

    fun start(topicText: String) {
        if (active || participants.isEmpty()) return
        topic = topicText
        index = 0
        completedTurns = 0
        retryCount = 0
        pendingCompletion = null
        active = true
        paused = false
        stopped = false

        val first = participants[0]
        sendCurrent(
            "ابدأ غرفة الذكاء حول الموضوع التالي: $topic\n\n" +
                "دورك: ${first.role}\n" +
                "${first.openingMessage}"
        )
    }

    fun pause() {
        if (!active || paused || stopped) return
        paused = true
        handler.removeCallbacks(timeoutRunnable)
        onLog("تم إيقاف الغرفة مؤقتاً")
    }

    fun resume() {
        if (!active || !paused || stopped) return
        paused = false

        val pending = pendingCompletion
        if (pending != null) {
            pendingCompletion = null
            handleComplete(pending.first, pending.second)
        } else if (current()?.sending == true) {
            handler.removeCallbacks(timeoutRunnable)
            handler.postDelayed(timeoutRunnable, timeoutMs)
            onLog("استؤنف الدور الجاري دون إعادة إرساله")
        } else {
            sendCurrent(currentPrompt)
        }
    }

    fun stop() {
        if (stopped) return
        current()?.let {
            if (it.sending) onCancel(it)
            it.sending = false
        }
        stopped = true
        active = false
        paused = false
        handler.removeCallbacks(timeoutRunnable)

        participants.forEach {
            it.sending = false
            onStatus(it, ParticipantStatus.STOPPED)
        }
        onFinished()
    }

    fun onSent(id: String) {
        current()?.takeIf { it.id == id && active && !paused && !stopped }?.let {
            it.sending = true
            onStatus(it, ParticipantStatus.WRITING)
        }
    }

    fun onWriting(id: String) {
        current()?.takeIf { it.id == id && active && !paused && !stopped }?.let {
            onStatus(it, ParticipantStatus.WRITING)
        }
    }

    fun onComplete(id: String, text: String) {
        val participant = current() ?: return
        if (!active || stopped || participant.id != id || text.isBlank()) return

        if (paused) {
            pendingCompletion = id to text
            return
        }

        handleComplete(id, text)
    }

    private fun handleComplete(id: String, text: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return

        handler.removeCallbacks(timeoutRunnable)
        participant.sending = false
        completedTurns++

        onMessage(participant, text)
        onStatus(participant, ParticipantStatus.WAITING)

        if (stopWord.isNotBlank() && text.contains(stopWord, ignoreCase = true)) {
            onLog("تم العثور على كلمة الإيقاف: $stopWord")
            stop()
            return
        }

        if (completedTurns >= maxMessages) {
            onLog("وصلت الغرفة إلى حد الأدوار: $maxMessages")
            stop()
            return
        }

        index = (index + 1) % participants.size
        retryCount = 0

        val next = current() ?: return
        val prompt = buildString {
            append("الموضوع: ").append(topic).append("\n\n")
            append("دورك: ").append(next.role).append("\n\n")
            append("سجل الحوار حتى الآن:\n")
            append(transcriptProvider())
            append("\n\nأضف مساهمتك التالية.")
        }

        sendCurrent(prompt)
    }

    fun onError(id: String, error: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return

        handler.removeCallbacks(timeoutRunnable)
        participant.sending = false
        onCancel(participant)

        if (retryCount < 1) {
            retryCount++
            onLog("إعادة محاولة واحدة لـ ${participant.name}: $error")
            sendCurrent(currentPrompt)
        } else {
            onLog("فشل ${participant.name} بعد محاولتين: $error")
            onStatus(participant, ParticipantStatus.ERROR)
            completedTurns++
            advanceAfterFailure()
        }
    }

    private fun advanceAfterFailure() {
        handler.removeCallbacks(timeoutRunnable)

        if (!active || paused || stopped) return

        if (completedTurns >= maxMessages) {
            stop()
            return
        }

        index = (index + 1) % participants.size
        retryCount = 0

        val next = current() ?: return
        val prompt =
            "الموضوع: $topic\n\nدورك: ${next.role}\n\n" +
            "تعذر إكمال الدور السابق. تابع بالاعتماد على سجل الحوار:\n" +
            transcriptProvider()

        sendCurrent(prompt)
    }

    private fun sendCurrent(prompt: String) {
        if (!active || paused || stopped) return

        val participant = current() ?: run {
            stop()
            return
        }

        if (participant.sending) {
            onLog("منع إرسال مزدوج إلى ${participant.name}: الدور السابق لم ينته")
            return
        }

        currentPrompt = prompt
        participant.sending = true
        onStatus(participant, ParticipantStatus.WAITING)

        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, timeoutMs)

        onPrompt(participant, prompt)
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
    }
}
