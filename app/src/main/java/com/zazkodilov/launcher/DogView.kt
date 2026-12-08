package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * Зацикленная анимация собаки (кадры лежат в папка assets/dog, файлы .webp, всего ~140 КБ).
 * Кадры грузятся в фоне при появлении на экране; в конце ролика собака «позирует» ~0,8 с, потом всё сначала.
 */
class DogView(c: Context) : View(c) {
    private var frames: List<Bitmap> = emptyList()
    private var idx = 0
    private var hold = 0
    private var running = false
    private val stepMs = 100L
    private val holdFrames = 8

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clip = Path()
    private val dst = RectF()

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            if (frames.isNotEmpty()) {
                if (idx >= frames.size - 1) {
                    hold++
                    if (hold >= holdFrames) { hold = 0; idx = 0 }
                } else idx++
                invalidate()
            }
            postDelayed(this, stepMs)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        if (frames.isEmpty()) {
            val ctx = context.applicationContext
            Thread {
                val list = ArrayList<Bitmap>()
                try {
                    val names = ctx.assets.list("dog")?.sorted() ?: emptyList()
                    for (n in names) {
                        ctx.assets.open("dog/$n").use { s -> BitmapFactory.decodeStream(s)?.let { list.add(it) } }
                    }
                } catch (e: Exception) { }
                post { if (running) { frames = list; idx = 0; invalidate() } }
            }.start()
        }
        postDelayed(tick, stepMs)
    }

    override fun onDetachedFromWindow() {
        running = false
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(cv: Canvas) {
        val f = frames.getOrNull(idx) ?: return
        dst.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = width * 0.18f
        clip.reset(); clip.addRoundRect(dst, r, r, Path.Direction.CW)
        cv.save()
        cv.clipPath(clip)
        cv.drawBitmap(f, null, dst, paint)
        cv.restore()
    }
}
