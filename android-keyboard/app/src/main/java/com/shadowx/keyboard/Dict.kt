package com.shadowx.keyboard

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Dict {
    private const val URL_AR =
        "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/ar/ar_50k.txt"

    val AR = listOf(
        "سلام", "سلام عليكم", "عليكم", "مرحبا", "أهلا", "كيف", "كيف حالك", "الحمد", "الحمد لله",
        "شكرا", "عفوا", "نعم", "لا", "إن", "ان", "الله", "الله أكبر", "سبحان", "سبحان الله",
        "بسم", "بسم الله", "الرحمن", "الرحيم", "صلاة", "جمعة", "رمضان", "عيد", "مبارك",
        "اليوم", "غدا", "الآن", "بكرة", "وقت", "ساعة", "دقيقة", "ممكن", "لو", "من", "فضل",
        "في", "على", "من", "إلى", "عن", "أن", "هذا", "هذه", "ذلك", "الذي", "التي", "ما",
        "لماذا", "متى", "أين", "وين", "إيش", "ايش", "كيفك", "تمام", "خير", "بخير", "إن شاء الله",
        "ما شاء الله", "الله يبارك", "بإذن", "مع", "السلامة", "الله معك", "تسلم", "يعطيك", "العافية",
        "أهلا وسهلا", "أنا", "أنت", "نحن", "هو", "هي", "حب", "خيرك", "صباح", "الخير", "مساء",
        "الرسول", "محمد", "النبي", "القرآن", "قرآن", "دعاء", "توبة", "حلال", "حرام", "الحق",
        "طلب", "رسالة", "رقم", "هاتف", "واتساب", "صورة", "فيديو", "تطبيق", "موقع", "رابط"
    )

    val EN = listOf(
        "hello", "hi", "hey", "thanks", "thank you", "please", "sorry", "yes", "no", "okay",
        "good", "great", "nice", "fine", "morning", "evening", "night", "today", "tomorrow",
        "now", "later", "time", "how", "why", "what", "when", "where", "who", "which",
        "this", "that", "these", "those", "here", "there", "and", "but", "because", "with",
        "for", "from", "about", "want", "need", "like", "love", "know", "think", "see",
        "one", "two", "three", "people", "world", "chat", "message", "phone", "number",
        "app", "site", "link", "photo", "video", "good morning", "good night", "how are you",
        "welcome", "sure", "maybe", "really", "always", "never", "today", "please"
    )

    @Volatile private var words: List<String> = emptyList()
    @Volatile private var keys: List<String> = emptyList()
    @Volatile private var loaded = false

    private val wordRe = Regex("^[\\u0621-\\u063A\\u0641-\\u064A\\u0671-\\u06D3]+$")

    private fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                in '\u064B'..'\u065F' -> {}
                '\u0640' -> {}
                else -> sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val f = File(context.filesDir, "dict_ar.txt")
        Thread {
            try {
                if (!f.exists() || f.length() < 1000) download(f)
                if (f.exists() && f.length() > 1000) readFile(f)
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun download(f: File) {
        val tmp = File(f.parentFile, "dict_ar.tmp")
        val conn = URL(URL_AR).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 40000
        conn.inputStream.use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
        if (tmp.length() > 1000) {
            if (f.exists()) f.delete()
            tmp.renameTo(f)
        } else {
            tmp.delete()
        }
    }

    private fun readFile(f: File) {
        try {
            val list = ArrayList<String>(50000)
            val keyList = ArrayList<String>(50000)
            f.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val w = line.trim().substringBefore(' ').trim()
                    if (w.length < 2 || !wordRe.matches(w)) continue
                    list.add(w)
                    keyList.add(norm(w))
                }
            }
            if (list.isNotEmpty()) {
                words = list
                keys = keyList
            }
        } catch (_: Exception) {
        }
    }

    fun suggest(prefix: String, max: Int = 3): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val q = norm(prefix)
        val out = ArrayList<String>(max)
        val w = words
        val k = keys
        for (i in w.indices) {
            if (out.size >= max) break
            if (k[i].startsWith(q) && !w[i].equals(prefix, ignoreCase = true)) out.add(w[i])
        }
        for (s in EN + AR) {
            if (out.size >= max) break
            if (norm(s).startsWith(q) && !s.equals(prefix, ignoreCase = true) && !out.contains(s)) out.add(s)
        }
        return out
    }
}
