package com.shadowx.keyboard

import android.content.Context

object Prefs {
    private const val FILE = "kb_prefs"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun theme(c: Context) = sp(c).getInt("theme", 0)
    fun setTheme(c: Context, v: Int) = sp(c).edit().putInt("theme", v).apply()

    fun vibrate(c: Context) = sp(c).getBoolean("vibrate", true)
    fun setVibrate(c: Context, v: Boolean) = sp(c).edit().putBoolean("vibrate", v).apply()

    fun sound(c: Context) = sp(c).getBoolean("sound", false)
    fun setSound(c: Context, v: Boolean) = sp(c).edit().putBoolean("sound", v).apply()

    fun suggestions(c: Context) = sp(c).getBoolean("suggest", true)
    fun setSuggestions(c: Context, v: Boolean) = sp(c).edit().putBoolean("suggest", v).apply()

    fun keyHeight(c: Context) = sp(c).getInt("height", 54)
    fun setKeyHeight(c: Context, v: Int) = sp(c).edit().putInt("height", v).apply()

    fun blueLetters(c: Context) = sp(c).getBoolean("blueLetters", true)
    fun setBlueLetters(c: Context, v: Boolean) = sp(c).edit().putBoolean("blueLetters", v).apply()

    fun bgColor(c: Context) = sp(c).getInt("bgColor", 0)
    fun setBgColor(c: Context, v: Int) = sp(c).edit().putInt("bgColor", v).apply()

    fun transLang(c: Context) = sp(c).getString("transLang", "en") ?: "en"
    fun setTransLang(c: Context, v: String) = sp(c).edit().putString("transLang", v).apply()
}
