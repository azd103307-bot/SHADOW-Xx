package com.shadowx.mushaf

import android.os.Handler
import android.os.Looper

class TurnManager(
    participants: List<Participant>,
    private val wait: Long,
    private val stopWord: String,
    private val prompt: (Participant, String) -> Unit,
    private val cancel: (Participant) -> Unit,
    private val message: (Participant, String, Int) -> Unit,
    private val status: (Participant, ParticipantStatus) -> Unit,
    private val log: (String) -> Unit,
    private val finished: () -> Unit
) {
    private val sequence = participants
        .filter { it.enabled }
        .sortedBy { it.id.substringAfterLast('-').toIntOrNull() ?: Int.MAX_VALUE }

    private val handler = Handler(Looper.getMainLooper())
    private var index = 0
    private var cycle = 1
    private var turn = 0
    private var retry = 0
    private var active = false
    private var paused = false
    private var stopped = false
    private var topic = ""
    private var currentPrompt = ""
    private var pending: Pair<String, String>? = null
    private var previousAnswer = ""
    private var previousAuthor = "المستخدم"

    private fun current(): Participant? = sequence.getOrNull(index)

    fun isRunning(): Boolean = active && !stopped

    fun start(value: String) {
        if (active || sequence.isEmpty()) return
        topic = value
        index = 0
        cycle = 1
        turn = 0
        retry = 0
        previousAnswer = value
        previousAuthor = "المستخدم"
        pending = null
        active = true
        paused = false
        stopped = false
        send(firstPrompt())
    }

    fun pause() {
        if (!active || paused || stopped) return
        paused = true
        handler.removeCallbacks(timeout)
    }

    fun resume() {
        if (!active || !paused || stopped) return
        paused = false
        val result = pending
        if (result != null) {
            pending = null
            complete(result.first, result.second)
        } else if (current()?.sending == true) {
            handler.postDelayed(timeout, wait)
        } else {
            send(currentPrompt)
        }
    }

    fun stop() {
        if (stopped) return
        current()?.let {
            if (it.sending) cancel(it)
            it.sending = false
        }
        stopped = true
        active = false
        paused = false
        handler.removeCallbacks(timeout)
        sequence.forEach {
            it.sending = false
            status(it, ParticipantStatus.STOPPED)
        }
        log("تم الإيقاف النهائي بعد $turn رد، عند الدورة $cycle.")
        finished()
    }

    fun onSent(id: String) {
        current()?.takeIf { it.id == id && active && !paused && !stopped }?.let {
            it.sending = true
            status(it, ParticipantStatus.WRITING)
        }
    }

    fun onWriting(id: String) {
        current()?.takeIf { it.id == id && active && !paused && !stopped }?.let {
            status(it, ParticipantStatus.WRITING)
        }
    }

    fun onComplete(id: String, text: String) {
        if (!active || stopped || current()?.id != id || text.isBlank()) return
        if (paused) {
            pending = id to text
            return
        }
        complete(id, text)
    }

    private fun complete(id: String, text: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return

        handler.removeCallbacks(timeout)
        participant.sending = false
        turn++
        message(participant, text, cycle)
        previousAnswer = text
        previousAuthor = participant.name
        status(participant, ParticipantStatus.WAITING)

        if (stopWord.isNotBlank() && text.contains(stopWord, ignoreCase = true)) {
            log("تم العثور على كلمة الإيقاف في رد ${participant.name}.")
            finish()
            return
        }

        advance()
        val next = current() ?: return finish()
        send(developmentPrompt(next))
    }

    fun onError(id: String, error: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return

        handler.removeCallbacks(timeout)
        participant.sending = false
        cancel(participant)

        if (retry++ < 1) {
            log("إعادة محاولة ${participant.name}: $error")
            send(currentPrompt)
            return
        }

        status(participant, ParticipantStatus.ERROR)
        log("تجاوز ${participant.name} بعد فشل المحاولتين: $error")
        retry = 0
        advance()
        val next = current() ?: return finish()
        send(developmentPrompt(next))
    }

    private val timeout = Runnable {
        val participant = current() ?: return@Runnable
        participant.sending = false
        cancel(participant)
        status(participant, ParticipantStatus.ERROR)
        log("انتهت مهلة ${participant.name} في الدورة $cycle.")
        retry = 0
        advance()
        val next = current() ?: return@Runnable finish()
        send(developmentPrompt(next))
    }

    private fun advance() {
        index++
        if (index >= sequence.size) {
            index = 0
            cycle++
            log("اكتملت الدورة ${cycle - 1}. بدأت الدورة $cycle.")
        }
    }

    private fun firstPrompt(): String =
        "موضوعي: $topic\n\n" +
        "تعليماتك: طوّر هذا وأكمله. قدّم أول نسخة كاملة ودقيقة، ولا تكتفِ بإعادة كتابة الموضوع."

    private fun developmentPrompt(next: Participant): String =
        "الموضوع الأصلي: $topic\n\n" +
        "آخر رد كامل من $previousAuthor:\n$previousAnswer\n\n" +
        "أنت الآن ${next.name}، في الدورة $cycle.\n" +
        "تعليماتك: طوّر هذا وأكمله، ولا تعده من الصفر. احتفظ بالأفكار الصحيحة، وأكمل النواقص، وصحح الأخطاء، ثم أخرج النص الكامل بعد تطويره."

    private fun send(value: String) {
        if (!active || paused || stopped) return
        val participant = current() ?: return finish()
        if (participant.sending) {
            log("منع الإرسال المزدوج إلى ${participant.name}.")
            return
        }

        currentPrompt = value
        participant.sending = true
        status(participant, ParticipantStatus.WAITING)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, wait)
        prompt(participant, value)
    }

    private fun finish() {
        handler.removeCallbacks(timeout)
        active = false
        paused = false
        stopped = true
        current()?.sending = false
        log("انتهى تسلسل التطوير.")
        finished()
    }

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
    }
}
