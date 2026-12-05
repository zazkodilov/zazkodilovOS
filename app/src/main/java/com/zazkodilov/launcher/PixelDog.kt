package com.zazkodilov.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

object PixelDog {
    private val rows = arrayOf(
        "................",
        "............d...",
        "...........dbd..",
        "..........dbbbb.",
        "b.........dbwkbb",
        "b..bbbbbbbbbbbbk",
        ".bbbbbbbbbbbbpp.",
        "..bbbbbbbbbbbb..",
        "..bbbbbbbbbbb...",
        "..bb.bb..bb.bb..",
        "..dd.dd..dd.dd..",
        "................"
    )
    const val COLS = 16
    val ROWS = rows.size
    private val p = Paint()

    private fun color(ch: Char): Int = when (ch) {
        'b' -> Color.rgb(217, 160, 102)
        'd' -> Color.rgb(138, 90, 43)
        'k' -> Color.BLACK
        'w' -> Color.WHITE
        'p' -> Color.rgb(229, 115, 147)
        else -> 0
    }

    /** Рисует собаку с центром в (cx, cy), cell — размер одного «пикселя». */
    fun draw(c: Canvas, cx: Float, cy: Float, cell: Float) {
        val x0 = cx - COLS * cell / 2f
        val y0 = cy - ROWS * cell / 2f
        for (y in rows.indices) {
            for (x in 0 until COLS) {
                val col = color(rows[y][x])
                if (col == 0) continue
                p.color = col
                c.drawRect(x0 + x * cell, y0 + y * cell, x0 + (x + 1) * cell + 0.5f, y0 + (y + 1) * cell + 0.5f, p)
            }
        }
    }
}
