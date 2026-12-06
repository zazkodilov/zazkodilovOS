package com.zazkodilov.launcher

import android.content.Context
import android.os.Build
import androidx.core.graphics.ColorUtils

/**
 * Material You (Material 3), тёмная схема.
 * На Android 12+ цвета берутся из системной палитры (подстраиваются под обои телефона),
 * на более старых — базовая фиолетовая палитра Material 3.
 */
class Md3(ctx: Context) {
    val isDynamic: Boolean = Build.VERSION.SDK_INT >= 31

    val primary: Int
    val onPrimary: Int
    val primaryContainer: Int
    val onPrimaryContainer: Int
    val secondaryContainer: Int
    val onSecondaryContainer: Int
    val surface: Int
    val surfaceContainer: Int
    val surfaceContainerHigh: Int
    val onSurface: Int
    val onSurfaceVariant: Int
    val outline: Int
    val wallA: Int
    val wallB: Int
    val error: Int = 0xFFF2B8B5.toInt()

    init {
        if (isDynamic) {
            fun c(id: Int) = ctx.getColor(id)
            primary = c(android.R.color.system_accent1_200)
            onPrimary = c(android.R.color.system_accent1_800)
            primaryContainer = c(android.R.color.system_accent1_700)
            onPrimaryContainer = c(android.R.color.system_accent1_100)
            secondaryContainer = c(android.R.color.system_accent2_700)
            onSecondaryContainer = c(android.R.color.system_accent2_100)
            val n900 = c(android.R.color.system_neutral1_900)
            val n800 = c(android.R.color.system_neutral1_800)
            val n1000 = c(android.R.color.system_neutral1_1000)
            surface = ColorUtils.blendARGB(n1000, n900, 0.6f)
            surfaceContainer = ColorUtils.blendARGB(n900, n800, 0.25f)
            surfaceContainerHigh = ColorUtils.blendARGB(n900, n800, 0.7f)
            onSurface = c(android.R.color.system_neutral1_100)
            onSurfaceVariant = c(android.R.color.system_neutral2_200)
            outline = c(android.R.color.system_neutral2_400)
            wallA = c(android.R.color.system_accent1_800)
            wallB = c(android.R.color.system_accent2_900)
        } else {
            primary = 0xFFD0BCFF.toInt()
            onPrimary = 0xFF381E72.toInt()
            primaryContainer = 0xFF4F378B.toInt()
            onPrimaryContainer = 0xFFEADDFF.toInt()
            secondaryContainer = 0xFF4A4458.toInt()
            onSecondaryContainer = 0xFFE8DEF8.toInt()
            surface = 0xFF141218.toInt()
            surfaceContainer = 0xFF211F26.toInt()
            surfaceContainerHigh = 0xFF2B2930.toInt()
            onSurface = 0xFFE6E0E9.toInt()
            onSurfaceVariant = 0xFFCAC4D0.toInt()
            outline = 0xFF938F99.toInt()
            wallA = 0xFF381E72.toInt()
            wallB = 0xFF1D192B.toInt()
        }
    }

    val ripple: Int get() = a(onSurface, 0.12f)

    companion object {
        /** Цвет с заданной прозрачностью (0..1) */
        fun a(color: Int, f: Float): Int = (color and 0x00FFFFFF) or ((f.coerceIn(0f, 1f) * 255f).toInt() shl 24)
    }
}
