package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** Обои в стиле iPhone: 5 вариантов */
class WallView(c: Context, private val style: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()

        when (style) {
            0 -> { // Синий
                cv.drawColor(0xFF0D47A1.toInt())
                p.shader = RadialGradient(w * 0.3f, h * 0.3f, w * 0.8f,
                    0xFF42A5F5.toInt(), 0xFF0D47A1.toInt(), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p)
            }
            1 -> { // Зелёный
                cv.drawColor(0xFF1B5E20.toInt())
                p.shader = RadialGradient(w * 0.7f, h * 0.7f, w * 0.8f,
                    0xFF66BB6A.toInt(), 0xFF1B5E20.toInt(), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p)
            }
            2 -> { // Фиолетовый
                cv.drawColor(0xFF4A148C.toInt())
                p.shader = RadialGradient(w * 0.5f, h * 0.2f, w * 0.9f,
                    0xFFAB47BC.toInt(), 0xFF4A148C.toInt(), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p)
            }
            3 -> { // Оранжевый
                cv.drawColor(0xFFE65100.toInt())
                p.shader = RadialGradient(w * 0.2f, h * 0.8f, w * 0.8f,
                    0xFFFFA726.toInt(), 0xFFE65100.toInt(), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p)
            }
            else -> { // Чёрный
                cv.drawColor(0xFF000000.toInt())
                p.shader = RadialGradient(w * 0.5f, h * 0.5f, w * 0.6f,
                    0xFF1A1A1A.toInt(), 0xFF000000.toInt(), Shader.TileMode.CLAMP)
                cv.drawRect(0f, 0f, w, h, p)
            }
        }
        p.shader = null
    }
}
