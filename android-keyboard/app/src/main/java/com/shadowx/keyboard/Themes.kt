package com.shadowx.keyboard

data class KbTheme(
    val name: String,
    val bg: Int,
    val keyTop: Int,
    val keyBottom: Int,
    val specTop: Int,
    val specBottom: Int,
    val text: Int,
    val specText: Int,
    val accent: Int,
    val stripBg: Int,
    val stripText: Int,
    val shadow: Int,
    val pressedText: Int
)

object Themes {
    val all = listOf(
        KbTheme(
            "داكن",
            0xFF0F1117.toInt(), 0xFF2A2F3A.toInt(), 0xFF1E222B.toInt(),
            0xFF3A4150.toInt(), 0xFF262B36.toInt(),
            0xFFF2F5FA.toInt(), 0xFFB9C3D6.toInt(), 0xFF4D8DFF.toInt(),
            0xFF151922.toInt(), 0xFF9AA6BC.toInt(), 0x66000000, 0xFFFFFFFF.toInt()
        ),
        KbTheme(
            "فاتح",
            0xFFE9EDF4.toInt(), 0xFFFFFFFF.toInt(), 0xFFE4E8F0.toInt(),
            0xFFCAD2E0.toInt(), 0xFFB4BFD2.toInt(),
            0xFF1B1F27.toInt(), 0xFF2C3442.toInt(), 0xFF2F6FE4.toInt(),
            0xFFDDE3EC.toInt(), 0xFF55607A.toInt(), 0x33000000, 0xFFFFFFFF.toInt()
        ),
        KbTheme(
            "أزرق",
            0xFF071B2E.toInt(), 0xFF15406B.toInt(), 0xFF0E2C4D.toInt(),
            0xFF1D5588.toInt(), 0xFF123A60.toInt(),
            0xFFFFFFFF.toInt(), 0xFFBBD9F7.toInt(), 0xFF19A7FF.toInt(),
            0xFF0A2238.toInt(), 0xFF8FC3EA.toInt(), 0x66000000, 0xFFFFFFFF.toInt()
        ),
        KbTheme(
            "ذهبي",
            0xFF1A140A.toInt(), 0xFF3B2F16.toInt(), 0xFF261F0E.toInt(),
            0xFF5A4720.toInt(), 0xFF3A2D12.toInt(),
            0xFFFFF3D0.toInt(), 0xFFE6CE8E.toInt(), 0xFFD9A527.toInt(),
            0xFF241C0D.toInt(), 0xFFC7AE73.toInt(), 0x66000000, 0xFF1A140A.toInt()
        )
    )

    fun get(index: Int): KbTheme = all[index.coerceIn(0, all.size - 1)]
}
