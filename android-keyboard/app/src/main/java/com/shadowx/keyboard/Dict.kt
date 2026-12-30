package com.shadowx.keyboard

object Dict {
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

    val ALL: List<String> = (EN + AR).distinct()

    fun suggest(prefix: String, max: Int = 3): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val q = prefix.lowercase()
        return ALL.filter { it.lowercase().startsWith(q) && !it.equals(prefix, ignoreCase = true) }
            .sortedBy { it.length }
            .take(max)
    }
}
