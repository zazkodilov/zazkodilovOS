package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/** Временная заглушка для разделов, которые будут на следующих этапах. */
class StubScreen(ctx: Context, private val text: String, private val onBack: () -> Unit) : Screen(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init { setOnClickListener { onBack() } }

    override fun onClick(c: Char, dbl: Boolean) {
        if (c == 'U' && dbl) onBack()
    }

    override fun onLong(c: Char) {
        if (c == 'D') onBack()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        paint.color = Color.rgb(120, 120, 120)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = height * 0.1f
        c.drawText("$text — скоро", width / 2f, height / 2f, paint)
    }
}
