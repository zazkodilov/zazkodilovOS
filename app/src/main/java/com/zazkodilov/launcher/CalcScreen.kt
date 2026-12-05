package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random

class CalcScreen(ctx: Context, private val nav: Nav) : Screen(ctx) {
    override val useSeq: Boolean = true

    private var expr = ""
    private var ans = ""
    private var showAns = false
    private val border = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val area = RectF()

    override fun onSeq(s: String) {
        when (s) {
            "U" -> newExample()
            "D" -> if (expr.isNotEmpty()) { showAns = true; invalidate() }
            "UU" -> nav.hubLoading()
            "UUDD" -> nav.pin()
        }
    }

    private fun fmt(v: BigDecimal): String = v.stripTrailingZeros().toPlainString().replace('.', ',')

    private fun newExample() {
        val a = BigDecimal(Random.nextInt(11, 999)).movePointLeft(3)
        val b = BigDecimal(Random.nextInt(11, 99)).movePointLeft(2)
        if (Random.nextBoolean()) {
            expr = fmt(a) + " × " + fmt(b)
            ans = fmt(a.multiply(b))
        } else {
            expr = fmt(a) + " : " + fmt(b)
            ans = fmt(a.divide(b, 3, RoundingMode.HALF_UP))
        }
        showAns = false
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Lcd.BG)
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = w * 0.04f

        border.style = Paint.Style.STROKE
        border.color = Color.argb(70, 28, 36, 23)
        border.strokeWidth = maxOf(2f, h * 0.012f)
        val bw = border.strokeWidth / 2f
        c.drawRect(bw, bw, w - bw, h - bw, border)

        txt.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        txt.textSize = h * 0.11f
        txt.color = Lcd.INK
        txt.textAlign = Paint.Align.RIGHT
        c.drawText(expr, w - pad * 1.5f, h * 0.22f, txt)

        area.set(pad, h * 0.30f, w - pad, h * 0.92f)
        Lcd.drawText(c, if (showAns) ans else "0,", area)
    }
}
