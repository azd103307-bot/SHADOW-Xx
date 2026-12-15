package com.shadowx.mushaf
import android.os.Handler
import android.os.Looper

class TurnManager(
    participants: List<Participant>,
    private val limit: Int,
    private val wait: Long,
    private val stopWord: String,
    private val transcript: () -> String,
    private val prompt: (Participant, String) -> Unit,
    private val cancel: (Participant) -> Unit,
    private val message: (Participant, String) -> Unit,
    private val status: (Participant, ParticipantStatus) -> Unit,
    private val log: (String) -> Unit,
    private val finished: () -> Unit
) {
    private val providerOrder = listOf("chatgpt", "deepseek", "gemini", "meta", "manus", "grok", "perplexity")
    private val sequence = participants.filter { it.enabled }.sortedWith(
        compareBy<Participant> {
            providerOrder.indexOf(it.site.id).let { rank -> if (rank < 0) Int.MAX_VALUE else rank }
        }.thenBy { it.id.substringAfterLast('-').toIntOrNull() ?: 1 }
    )
    private val h = Handler(Looper.getMainLooper())
    private var index = 0
    private var retry = 0
    private var active = false
    private var paused = false
    private var stopped = false
    private var topic = ""
    private var currentPrompt = ""
    private var pending: Pair<String, String>? = null
    private var previousAnswer = ""

    private fun current() = sequence.getOrNull(index)
    fun isRunning() = active && !stopped

    fun start(value: String) {
        if (active || sequence.isEmpty()) return
        topic = value
        index = 0
        retry = 0
        previousAnswer = ""
        active = true
        paused = false
        stopped = false
        send("الموضوع: $topic\nأنت المشارك الأول. قدّم الرد الأول بشكل كامل.")
    }

    fun pause() {
        if (!active || paused || stopped) return
        paused = true
        h.removeCallbacks(timeout)
    }

    fun resume() {
        if (!active || !paused || stopped) return
        paused = false
        val result = pending
        if (result != null) {
            pending = null
            complete(result.first, result.second)
        } else if (current()?.sending == true) {
            h.postDelayed(timeout, wait)
        } else {
            send(currentPrompt)
        }
    }

    fun stop() {
        if (stopped) return
        current()?.let { if (it.sending) cancel(it); it.sending = false }
        stopped = true
        active = false
        paused = false
        h.removeCallbacks(timeout)
        sequence.forEach { it.sending = false; status(it, ParticipantStatus.STOPPED) }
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
        if (paused) { pending = id to text; return }
        complete(id, text)
    }

    private fun complete(id: String, text: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return
        h.removeCallbacks(timeout)
        participant.sending = false
        previousAnswer = text
        message(participant, text)
        status(participant, ParticipantStatus.WAITING)
        if (stopWord.isNotBlank() && text.contains(stopWord, true)) {
            log("توقف التسلسل عند كلمة الإيقاف.")
            finish()
            return
        }
        index++
        retry = 0
        val next = current()
        if (next == null) {
            finish()
            return
        }
        send(
            "الموضوع: $topic\n" +
            "الرد السابق من ${participant.name}:\n$previousAnswer\n\n" +
            "تعليماتك: طوّر هذا الرد وأكمله ولا تعده من الصفر. حافظ على الأفكار الصحيحة، وسدّ النواقص، وصحّح الأخطاء، وأضف ما يلزم فقط.\n" +
            "أنت الآن: ${next.name}.\n" +
            "سجل المراحل السابقة:\n${transcript()}"
        )
    }

    fun onError(id: String, error: String) {
        val participant = current() ?: return
        if (!active || paused || stopped || participant.id != id) return
        h.removeCallbacks(timeout)
        participant.sending = false
        cancel(participant)
        if (retry++ < 1) {
            log("إعادة محاولة ${participant.name}: $error")
            send(currentPrompt)
        } else {
            status(participant, ParticipantStatus.ERROR)
            log("تجاوز ${participant.name} بعد فشل المحاولتين.")
            index++
            retry = 0
            val next = current()
            if (next == null) finish() else send(
                "الموضوع: $topic\nالرد السابق:\n$previousAnswer\n\n" +
                "تعليماتك: طوّر هذا الرد وأكمله ولا تعده من الصفر.\n" +
                "سجل المراحل السابقة:\n${transcript()}"
            )
        }
    }

    private val timeout = Runnable {
        val participant = current() ?: return@Runnable
        participant.sending = false
        cancel(participant)
        status(participant, ParticipantStatus.ERROR)
        log("انتهت مهلة ${participant.name}")
        index++
        retry = 0
        val next = current()
        if (next == null) finish() else send(
            "الموضوع: $topic\nالرد السابق:\n$previousAnswer\n\n" +
            "تعليماتك: طوّر هذا الرد وأكمله ولا تعده من الصفر.\n" +
            "سجل المراحل السابقة:\n${transcript()}"
        )
    }

    private fun send(value: String) {
        if (!active || paused || stopped) return
        val participant = current() ?: return finish()
        if (participant.sending) { log("منع الإرسال المزدوج"); return }
        currentPrompt = value
        participant.sending = true
        status(participant, ParticipantStatus.WAITING)
        h.removeCallbacks(timeout)
        h.postDelayed(timeout, wait)
        prompt(participant, value)
    }

    private fun finish() {
        h.removeCallbacks(timeout)
        active = false
        paused = false
        stopped = true
        current()?.sending = false
        log("اكتمل تسلسل التطوير.")
        finished()
    }

    fun destroy() { h.removeCallbacksAndMessages(null) }
}
