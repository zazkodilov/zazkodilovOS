package com.zazkodilov.launcher

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader

object Wallpapers {
    private fun rgb(r: Int, g: Int, b: Int): Int = Color.rgb(r, g, b)

    private val sets = arrayOf(
        intArrayOf(rgb(255, 183, 140), rgb(244, 114, 140), rgb(123, 97, 216)),
        intArrayOf(rgb(94, 190, 240), rgb(51, 115, 214), rgb(30, 45, 120)),
        intArrayOf(rgb(255, 207, 120), rgb(255, 129, 98), rgb(150, 60, 130)),
        intArrayOf(rgb(150, 214, 150), rgb(52, 150, 110), rgb(20, 70, 70)),
        intArrayOf(rgb(70, 60, 130), rgb(30, 28, 70), rgb(10, 10, 30))
    )
    val count: Int = sets.size

    fun shader(idx: Int, w: Float, h: Float): Shader =
        LinearGradient(0f, 0f, w * 0.4f, h, sets[idx % count], null, Shader.TileMode.CLAMP)
}
