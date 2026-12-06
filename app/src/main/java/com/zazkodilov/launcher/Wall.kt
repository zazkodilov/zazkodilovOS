package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

/** Обои: 5 классических вариантов + 6-й «Material You» (цвета системы), диагональный градиент, свечение, мягкие «боке»-круги и виньетка */
class WallView(c: Context, private val style: Int, private val md3: Md3? = null) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    // тёмный угол, светлый акцент, глубокий низ
    private val pal = arrayOf(
        intArrayOf(0xFF1A237E.toInt(), 0xFF42A5F5.toInt(), 0xFF0D47A1.toInt()),
        intArrayOf(0xFF004D40.toInt(), 0xFF66BB6A.toInt(), 0xFF1B5E20.toInt()),
        intArrayOf(0xFF311B92.toInt(), 0xFFBA68C8.toInt(), 0xFF4A148C.toInt()),
        intArrayOf(0xFFBF360C.toInt(), 0xFFFFB74D.toInt(), 0xFFE65100.toInt()),
        intArrayOf(0xFF000000.toInt(), 0xFF2A2A2A.toInt(), 0xFF050505.toInt())
    )

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val m = md3
        val c = if (style == 5 && m != null) intArrayOf(m.wallB, m.primary, m.wallA) else pal[style.coerceIn(0, pal.size - 1)]

        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, w, h, c[0], c[2], Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)

        p.shader = RadialGradient(w * 0.3f, h * 0.25f, w * 0.9f, (c[1] and 0x00FFFFFF) or 0x99000000.toInt(), c[1] and 0x00FFFFFF, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)

        p.shader = null
        p.color = (c[1] and 0x00FFFFFF) or 0x1E000000
        cv.drawCircle(w * 0.80f, h * 0.18f, w * 0.30f, p)
        cv.drawCircle(w * 0.15f, h * 0.62f, w * 0.38f, p)
        cv.drawCircle(w * 0.75f, h * 0.88f, w * 0.26f, p)

        p.shader = RadialGradient(w / 2f, h / 2f, h * 0.75f, 0x00000000, 0x77000000, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        p.shader = null
    }
}
