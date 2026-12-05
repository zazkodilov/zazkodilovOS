package com.zazkodilov.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/** Рисует 7-сегментные цифры как на старом ЖК-калькуляторе. */
object Lcd {
    val BG: Int = Color.rgb(143, 155, 124)
    val INK: Int = Color.rgb(28, 36, 23)
    val GHOST: Int = Color.argb(34, 28, 36, 23)

    private val MASKS = mapOf(
        '0' to 63, '1' to 6, '2' to 91, '3' to 79, '4' to 102,
        '5' to 109, '6' to 125, '7' to 7, '8' to 127, '9' to 111, '-' to 64
    )
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawText(c: Canvas, text: String, area: RectF, cells: Int = 8) {
        val digits = ArrayList<Char>()
        val dots = ArrayList<Boolean>()
        for (ch in text) {
            if ((ch == ',' || ch == '.') && digits.isNotEmpty()) {
                dots[dots.size - 1] = true
            } else {
                digits.add(ch)
                dots.add(false)
            }
        }
        val cellW = area.width() / cells
        var dh = minOf(area.height(), cellW * 1.75f)
        var dw = dh * 0.52f
        if (dw > cellW * 0.78f) { dw = cellW * 0.78f; dh = dw / 0.52f }
        val th = dw * 0.17f
        val y = area.centerY() - dh / 2f
        val start = cells - digits.size

        c.save()
        c.translate(area.centerX(), area.centerY())
        c.skew(-0.12f, 0f)
        c.translate(-area.centerX(), -area.centerY())
        for (i in 0 until cells) {
            val x = area.left + i * cellW + (cellW - dw) / 2f - cellW * 0.05f
            digit(c, x, y, dw, dh, th, 127, GHOST)
            dot(c, x, y, dw, dh, th, GHOST)
            val k = i - start
            if (k >= 0 && k < digits.size) {
                val mask = MASKS[digits[k]] ?: 0
                digit(c, x, y, dw, dh, th, mask, INK)
                if (dots[k]) dot(c, x, y, dw, dh, th, INK)
            }
        }
        c.restore()
    }

    private fun dot(c: Canvas, x: Float, y: Float, w: Float, h: Float, t: Float, color: Int) {
        p.color = color
        c.drawCircle(x + w + t * 0.9f, y + h - t * 0.4f, t * 0.55f, p)
    }

    private fun seg(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        c.drawRoundRect(l, t, r, b, rad, rad, p)
    }

    private fun digit(c: Canvas, x: Float, y: Float, w: Float, h: Float, t: Float, mask: Int, color: Int) {
        p.color = color
        val g = t * 0.12f
        val r = t * 0.35f
        val hm = y + h / 2f
        if ((mask and 1) != 0) seg(c, x + t / 2 + g, y, x + w - t / 2 - g, y + t, r)
        if ((mask and 2) != 0) seg(c, x + w - t, y + t / 2 + g, x + w, hm - g, r)
        if ((mask and 4) != 0) seg(c, x + w - t, hm + g, x + w, y + h - t / 2 - g, r)
        if ((mask and 8) != 0) seg(c, x + t / 2 + g, y + h - t, x + w - t / 2 - g, y + h, r)
        if ((mask and 16) != 0) seg(c, x, hm + g, x + t, y + h - t / 2 - g, r)
        if ((mask and 32) != 0) seg(c, x, y + t / 2 + g, x + t, hm - g, r)
        if ((mask and 64) != 0) seg(c, x + t / 2 + g, hm - t / 2, x + w - t / 2 - g, hm + t / 2, r)
    }
}
