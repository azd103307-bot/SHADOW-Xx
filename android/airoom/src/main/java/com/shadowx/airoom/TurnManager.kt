package com.shadowx.airoom

import android.os.Handler
import android.os.Looper
import org.json.JSONObject

class TurnManager(
    participants: List<Participant>,
    private val wait: Long,
    private val stopWord: String,
    private val prompt: (Participant, String) -> Unit,
    private val cancel: (Participant) -> Unit,
    private val message: (Participant, String, Int) -> Unit,
    private val status: (Participant, ParticipantStatus) -> Unit,
    private val log: (String) -> Unit,
    private val persistState: (String?) -> Unit,
    private val finished: () -> Unit
) {
    private val sequence = participants.filter { it.enabled }
        .sortedBy { it.id.substringAfterLast('-').toIntOrNull() ?: Int.MAX_VALUE }
    private val handler = Handler(Looper.getMainLooper())

    private var index = 0
    private var cycle = 1
    private var turn = 0
    private var retryCount = 0
    private var active = false
    private var userPaused = false
    private var waitingForNetwork = false
    private var stopped = false
    private var topic = ""
    private var currentPrompt = ""
    private var pending: Pair<String, String>? = null
    private var previousAnswer = ""
    private var previousAuthor = "المستخدم"
    private var restoredAwaitingPage = false

    private fun current(): Participant? = sequence.getOrNull(index)
    fun isRunning(): Boolean = active && !stopped

    private fun checkpoint() {
        if (!active || stopped) {
            persistState(null)
            return
        }
        val json = JSONObject()
            .put("active", active)
            .put("userPaused", userPaused)
            .put("waitingForNetwork", waitingForNetwork)
            .put("topic", topic)
            .put("currentPrompt", currentPrompt)
            .put("previousAnswer", previousAnswer)
            .put("previousAuthor", previousAuthor)
            .put("cycle", cycle)
            .put("turn", turn)
            .put("retryCount", retryCount)
            .put("index", index)
            .put("waitMillis", wait)
            .put("stopWord", stopWord)
            .put("pendingText", pending?.second ?: "")
        persistState(json.toString())
    }

    fun restore(saved: String?) {
        if (saved.isNullOrBlank() || sequence.isEmpty()) return
        runCatching {
            val json = JSONObject(saved)
            if (!json.optBoolean("active", false)) return
            topic = json.optString("topic")
            currentPrompt = json.optString("currentPrompt")
            previousAnswer = json.optString("previousAnswer", topic)
            previousAuthor = json.optString("previousAuthor", "المستخدم")
            cycle = json.optInt("cycle", 1).coerceAtLeast(1)
            turn = json.optInt("turn", 0).coerceAtLeast(0)
            retryCount = json.optInt("retryCount", 0).coerceIn(0, 3)
            index = json.optInt("index", 0).coerceIn(0, sequence.lastIndex)
            userPaused = json.optBoolean("userPaused", false)
            waitingForNetwork = json.optBoolean("waitingForNetwork", false)
            stopped = false
            active = true
            val pendingText = json.optString("pendingText")
            pending = if (pendingText.isNotBlank()) current()?.id?.let { it to pendingText } else null
            current()?.sending = false
            restoredAwaitingPage = true
            checkpoint()
        }
    }

    fun resumeRestored() {
        if (!active || stopped || !restoredAwaitingPage) return
        restoredAwaitingPage = false
        if (userPaused || waitingForNetwork) {
            checkpoint()
            return
        }
        val result = pending
        if (result != null) {
            pending = null
            complete(result.first, result.second)
        } else if (currentPrompt.isNotBlank()) {
            scheduleRetry(10_000L)
        } else {
            send(firstPrompt())
        }
    }

    fun start(value: String) {
        if (active || sequence.isEmpty()) return
        topic = value
        index = 0
        cycle = 1
        turn = 0
        retryCount = 0
        previousAnswer = value
        previousAuthor = "المستخدم"
        pending = null
        active = true
        userPaused = false
        waitingForNetwork = !GeminiRuntime.networkAvailable
        stopped = false
        currentPrompt = firstPrompt()
        checkpoint()
        if (waitingForNetwork) {
            current()?.let { status(it, ParticipantStatus.WAITING) }
            log("بانتظار الشبكة")
        } else {
            send(currentPrompt)
        }
    }

    fun pause() {
        if (!active || userPaused || stopped) return
        userPaused = true
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
        checkpoint()
    }

    fun resume() {
        if (!active || !userPaused || stopped) return
        userPaused = false
        if (waitingForNetwork) {
            checkpoint()
            return
        }
        val result = pending
        if (result != null) {
            pending = null
            complete(result.first, result.second)
        } else if (current()?.sending == true) {
            armTimeout()
        } else if (currentPrompt.isNotBlank()) {
            scheduleRetry(10_000L)
        } else {
            send(firstPrompt())
        }
        checkpoint()
    }

    fun pauseForNetwork() {
        if (!active || waitingForNetwork || stopped) return
        waitingForNetwork = true
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
        checkpoint()
        current()?.let { status(it, ParticipantStatus.WAITING) }
        log("بانتظار الشبكة")
    }

    fun resumeForNetwork() {
        if (!active || !waitingForNetwork || stopped) return
        waitingForNetwork = false
        checkpoint()
        if (userPaused) return
        val result = pending
        if (result != null) {
            pending = null
            complete(result.first, result.second)
        } else if (current()?.sending == true) {
            armTimeout()
        } else if (currentPrompt.isNotBlank()) {
            scheduleRetry(10_000L)
        } else {
            send(firstPrompt())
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
        userPaused = false
        waitingForNetwork = false
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
        sequence.forEach { it.sending = false; status(it, ParticipantStatus.STOPPED) }
        persistState(null)
        log("تم الإيقاف النهائي بعد $turn رد، عند الدورة $cycle.")
        finished()
    }

    fun onSent(id: String) {
        current()?.takeIf { it.id == id && active && !userPaused && !waitingForNetwork && !stopped }?.let {
            it.sending = true
            status(it, ParticipantStatus.WRITING)
            checkpoint()
            armTimeout()
        }
    }

    fun onWriting(id: String) {
        current()?.takeIf { it.id == id && active && !userPaused && !waitingForNetwork && !stopped }?.let {
            status(it, ParticipantStatus.WRITING)
        }
    }

    fun onComplete(id: String, text: String) {
        if (!active || stopped || current()?.id != id || text.isBlank()) return
        if (userPaused || waitingForNetwork) {
            pending = id to text
            checkpoint()
            return
        }
        complete(id, text)
    }

    private fun complete(id: String, text: String) {
        val participant = current() ?: return
        if (!active || userPaused || waitingForNetwork || stopped || participant.id != id) return
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
        participant.sending = false
        turn++
        message(participant, text, cycle)
        previousAnswer = text
        previousAuthor = participant.name
        retryCount = 0
        status(participant, ParticipantStatus.WAITING)

        if (stopWord.isNotBlank() && text.contains(stopWord, ignoreCase = true)) {
            log("تم العثور على كلمة الإيقاف في رد ${participant.name}.")
            finish()
            return
        }
        advance()
        checkpoint()
        val next = current() ?: return finish()
        send(developmentPrompt(next))
    }

    fun onError(id: String, error: String) {
        val participant = current() ?: return
        if (!active || userPaused || waitingForNetwork || stopped || participant.id != id) return
        handler.removeCallbacks(timeout)
        participant.sending = false
        cancel(participant)
        if (retryCount < 3) {
            retryCount++
            log("فشل الإرسال: $error — إعادة المحاولة $retryCount/3 بعد ١٠ ثوانٍ.")
            status(participant, ParticipantStatus.WAITING)
            checkpoint()
            scheduleRetry(10_000L)
        } else {
            status(participant, ParticipantStatus.ERROR)
            log("توقف الدور بعد ثلاث محاولات فاشلة: $error")
            finish()
        }
    }

    private fun scheduleRetry(delay: Long) {
        handler.removeCallbacks(retryTask)
        checkpoint()
        handler.postDelayed(retryTask, delay)
    }

    private val retryTask = Runnable {
        if (!active || userPaused || waitingForNetwork || stopped) return@Runnable
        val participant = current() ?: return@Runnable finish()
        if (participant.sending) return@Runnable
        send(currentPrompt)
    }

    private fun armTimeout() {
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, wait)
    }

    private val timeout = Runnable {
        val participant = current() ?: return@Runnable
        if (!active || userPaused || waitingForNetwork || stopped) return@Runnable
        participant.sending = false
        cancel(participant)
        onError(participant.id, "انتهت مهلة الرد")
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
        if (!active || userPaused || waitingForNetwork || stopped) return
        val participant = current() ?: return finish()
        if (participant.sending) return
        currentPrompt = value
        participant.sending = true
        status(participant, ParticipantStatus.WAITING)
        checkpoint()
        armTimeout()
        prompt(participant, value)
    }

    private fun finish() {
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
        active = false
        userPaused = false
        waitingForNetwork = false
        stopped = true
        current()?.sending = false
        persistState(null)
        log("انتهى تسلسل التطوير.")
        finished()
    }

    fun destroy() {
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(retryTask)
    }
}
