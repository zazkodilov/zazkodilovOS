package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF

/** PIN вводится кнопками на «дисплее калькулятора»: Vol+ = следующая цифра, Vol- = принять цифру. */
class PinScreen(
    ctx: Context,
    private val onDone: (String) -> Unit,
    private val onCancel: () -> Unit
) : Screen(ctx) {
    private var entered = ""
    private var digit = 0
    private val area = RectF()

    override fun onClick(c: Char, dbl: Boolean) {
        if (c == 'U') {
            digit = (digit + 1) % 10
            invalidate()
        } else {
            entered += digit.toString()
            digit = 0
            if (entered.length >= 4) onDone(entered) else invalidate()
        }
    }

    override fun onLong(c: Char) {
        if (c == 'D') onCancel()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Lcd.BG)
        val w = width.toFloat()
        val h = height.toFloat()
        area.set(w * 0.04f, h * 0.30f, w * 0.96f, h * 0.92f)
        Lcd.drawText(c, "-".repeat(entered.length) + digit.toString(), area)
    }
}
