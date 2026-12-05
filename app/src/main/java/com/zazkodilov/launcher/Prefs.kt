package com.zazkodilov.launcher

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val DEFAULT_PROMPT =
        "Реши всё по порядку, без воды, как можно короче и только ответы. Формат: 1) ответ 2) ответ 3) ответ"

    private fun sp(c: Context): SharedPreferences = c.getSharedPreferences("z", Context.MODE_PRIVATE)

    fun pin(c: Context): String = sp(c).getString("pin", "1234") ?: "1234"
    fun setPin(c: Context, v: String) { sp(c).edit().putString("pin", v).apply() }

    fun key(c: Context): String = sp(c).getString("gemini_key", "") ?: ""
    fun setKey(c: Context, v: String) { sp(c).edit().putString("gemini_key", v).apply() }

    fun prompt(c: Context): String = sp(c).getString("prompt", DEFAULT_PROMPT) ?: DEFAULT_PROMPT
    fun setPrompt(c: Context, v: String) { sp(c).edit().putString("prompt", v).apply() }

    fun wall(c: Context): Int = sp(c).getInt("wall", 0)
    fun setWall(c: Context, v: Int) { sp(c).edit().putInt("wall", v).apply() }

    // 0 = горизонтально, 1 = вертикально, 2 = авто
    fun orient(c: Context): Int = sp(c).getInt("orient", 0)
    fun setOrient(c: Context, v: Int) { sp(c).edit().putInt("orient", v).apply() }
}
