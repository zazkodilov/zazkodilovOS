package com.zazkodilov.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/** Заставка админ-меню: пиксельная собака делает сальто и подпись ADMIN MENU. */
class DogScreen(ctx: Context, private val onDone: () -> Unit) : Screen(ctx) {
    private var p = 0f
    private var cancelled = false
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val anim: ValueAnimator

    init {
        anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 1100L
        anim.interpolator = LinearInterpolator()
        anim.addUpdateListener {
            p = it.animatedValue as Float
            invalidate()
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled) onDone()
            }
        })
    }

    override fun enter() { anim.start() }

    override fun leave() {
        cancelled = true
        anim.cancel()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        val w = width.toFloat()
        val h = height.toFloat()
        val cell = minOf(w / (PixelDog.COLS * 1.5f), h * 0.5f / PixelDog.ROWS)
        val jump = sin(PI * p).toFloat() * h * 0.12f
        c.save()
        c.translate(w / 2f, h * 0.40f - jump)
        c.rotate(360f * p)
        PixelDog.draw(c, 0f, 0f, cell)
        c.restore()

        txt.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        txt.textSize = h * 0.10f
        txt.textAlign = Paint.Align.CENTER
        txt.color = Color.rgb(46, 125, 50)
        txt.alpha = (255 * minOf(1f, p * 3f)).toInt()
        c.drawText("ADMIN MENU", w / 2f, h * 0.84f, txt)
    }
}
