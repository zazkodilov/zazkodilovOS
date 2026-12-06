package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** ЖК-дисплей старого калькулятора: серо-зелёный фон, тёмные 7-сегментные цифры, запятая и знаки действий */
class LcdView(c: Context) : View(c) {
    var text: String = ""
        set(v) { field = v; invalidate() }

    private val bg = Paint().apply { color = 0xFFB4BFA9.toInt() }
    private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0xFF3A4A2A.toInt()
    }
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E2B14.toInt() }
    private val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1E1E2B14 }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1E2B14.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }

    private val n = 12
    private val map = mapOf(
        '0' to 63, '1' to 6, '2' to 91, '3' to 79, '4' to 102,
        '5' to 109, '6' to 125, '7' to 7, '8' to 127, '9' to 111, '-' to 64
    )

    private class Cell(val ch: Char, var dot: Boolean = false)

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()

        val r = RectF(2f, 2f, w - 2f, h - 2f)
        cv.drawRoundRect(r, h * 0.08f, h * 0.08f, bg)
        frame.strokeWidth = h * 0.04f
        cv.drawRoundRect(r, h * 0.08f, h * 0.08f, frame)

        // Разбираем строку на ячейки: запятая «прилипает» к предыдущей цифре
        val cells = ArrayList<Cell>()
        for (ch in text) {
            if (ch == ',' && cells.isNotEmpty()) cells.last().dot = true else cells.add(Cell(ch))
        }
        val shown = cells.takeLast(n)
        val firstIdx = n - shown.size

        val pad = w * 0.05f
        val cw = (w - pad * 2) / n
        val dh = min(h * 0.6f, cw * 1.9f)
        val dw = cw * 0.6f
        val t = dw * 0.18f
        val y0 = (h - dh) / 2f
        val ym = y0 + dh / 2f

        cv.save()
        cv.skew(-0.12f, 0f)
        cv.translate(h * 0.06f, 0f)
        stroke.strokeWidth = t

        for (i in 0 until n) {
            val x0 = pad + i * cw + (cw - dw) / 2f
            val cell = if (i >= firstIdx) shown[i - firstIdx] else null
            val m = if (cell != null) (map[cell.ch] ?: 0) else 0

            val segs = arrayOf(
                RectF(x0 + t, y0, x0 + dw - t, y0 + t),
                RectF(x0 + dw - t, y0 + t * 0.8f, x0 + dw, ym - t * 0.3f),
                RectF(x0 + dw - t, ym + t * 0.3f, x0 + dw, y0 + dh - t * 0.8f),
                RectF(x0 + t, y0 + dh - t, x0 + dw - t, y0 + dh),
                RectF(x0, ym + t * 0.3f, x0 + t, y0 + dh - t * 0.8f),
                RectF(x0, y0 + t * 0.8f, x0 + t, ym - t * 0.3f),
                RectF(x0 + t, ym - t / 2, x0 + dw - t, ym + t / 2)
            )
            for (k in 0..6) cv.drawRoundRect(segs[k], t / 2, t / 2, if (((m shr k) and 1) == 1) on else off)

            if (cell != null) {
                val cx = x0 + dw / 2f
                when (cell.ch) {
                    '×' -> {
                        val a = dw * 0.32f; val b = dh * 0.22f
                        cv.drawLine(cx - a, ym - b, cx + a, ym + b, stroke)
                        cv.drawLine(cx - a, ym + b, cx + a, ym - b, stroke)
                    }
                    '÷' -> {
                        val a = dw * 0.32f
                        cv.drawLine(cx - a, ym, cx + a, ym, stroke)
                        cv.drawCircle(cx, ym - dh * 0.22f, t * 0.55f, on)
                        cv.drawCircle(cx, ym + dh * 0.22f, t * 0.55f, on)
                    }
                    '+' -> {
                        val a = dw * 0.32f
                        cv.drawLine(cx - a, ym, cx + a, ym, stroke)
                        cv.drawLine(cx, ym - a, cx, ym + a, stroke)
                    }
                    '=' -> {
                        val a = dw * 0.32f
                        cv.drawLine(cx - a, ym - t * 0.9f, cx + a, ym - t * 0.9f, stroke)
                        cv.drawLine(cx - a, ym + t * 0.9f, cx + a, ym + t * 0.9f, stroke)
                    }
                }
                if (cell.dot) cv.drawCircle(x0 + dw + t * 0.9f, y0 + dh - t * 0.3f, t * 0.65f, on)
            }
        }
        cv.restore()
    }
}
