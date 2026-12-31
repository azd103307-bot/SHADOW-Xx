package com.shadowx.keyboard

enum class KeyAction { CHAR, SHIFT, BACKSPACE, ENTER, SPACE, LANG, SYMBOLS, ALPHA, EMOJI }

data class Key(
    val label: String,
    val action: KeyAction = KeyAction.CHAR,
    val weight: Float = 1f
)

object Layouts {
    private fun c(s: String, w: Float = 1f) = Key(s, KeyAction.CHAR, w)

    val latin: List<List<Key>> = listOf(
        "qwertyuiop".map { c(it.toString()) },
        "asdfghjkl".map { c(it.toString()) },
        listOf(Key("⇧", KeyAction.SHIFT, 1.5f)) +
            "zxcvbnm".map { c(it.toString()) } +
            Key("⌫", KeyAction.BACKSPACE, 1.5f),
        listOf(
            Key("؟123", KeyAction.SYMBOLS, 1.2f),
            Key("☺", KeyAction.EMOJI, 0.8f),
            Key("EN", KeyAction.LANG, 1.1f),
            c(","),
            Key("مسافة", KeyAction.SPACE, 3.0f),
            c("."),
            Key("⏎", KeyAction.ENTER, 1.2f)
        )
    )

    val arabic: List<List<Key>> = listOf(
        "ضصثقفغعهخحج".map { c(it.toString()) },
        "شسيبلا".map { c(it.toString()) } + "تنمك".map { c(it.toString()) },
        listOf(Key("⇧", KeyAction.SHIFT, 1.5f)) +
            "ظطذدزر".map { c(it.toString()) } +
            "وء".map { c(it.toString()) } +
            Key("⌫", KeyAction.BACKSPACE, 1.5f),
        listOf(
            Key("؟123", KeyAction.SYMBOLS, 1.2f),
            Key("☺", KeyAction.EMOJI, 0.8f),
            Key("ع", KeyAction.LANG, 1.1f),
            c("،"),
            Key("مسافة", KeyAction.SPACE, 3.0f),
            c("."),
            Key("⏎", KeyAction.ENTER, 1.2f)
        )
    )

    val symbols: List<List<Key>> = listOf(
        "1234567890".map { c(it.toString()) },
        "@#$%&*-+()".map { c(it.toString()) },
        listOf("!", "\"", "'", ":", ";", "/", "?").map { c(it) } +
            Key("⌫", KeyAction.BACKSPACE, 1.5f),
        listOf(
            Key("أبج", KeyAction.ALPHA, 1.2f),
            Key("☺", KeyAction.EMOJI, 0.8f),
            c(","),
            Key("مسافة", KeyAction.SPACE, 3.0f),
            c("."),
            Key("⏎", KeyAction.ENTER, 1.2f)
        )
    )

    val emoji: List<List<Key>> = listOf(
        "😀 😃 😄 😁 😆 😅 😂".split(" ").map { c(it) },
        "🤣 😊 😍 🥰 😘 😎 🤔".split(" ").map { c(it) },
        "😴 😢 😡 👍 👎 👏 🙏".split(" ").map { c(it) },
        "❤️ 🔥 ✨ 🎉 🌙 ☕ 🌹".split(" ").map { c(it) }
    )

    val emojiBottom: List<Key> = listOf(
        Key("أبج", KeyAction.ALPHA, 1.5f),
        Key("؟123", KeyAction.SYMBOLS, 1.5f),
        Key("⌫", KeyAction.BACKSPACE, 1.4f),
        Key("مسافة", KeyAction.SPACE, 3.1f),
        Key("⏎", KeyAction.ENTER, 1.5f)
    )
}
