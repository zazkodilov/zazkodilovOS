package com.zazkodilov.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.animation.LinearInterpolator
import kotlin.random.Random

/** hubMode = false: загрузка ОС (3 сек). hubMode = true: «вход в хаб…» (1.5 сек). */
class SplashScreen(ctx: Context, private val hubMode: Boolean, private val onDone: () -> Unit) : Screen(ctx) {
    private val word = "zazkodilovOS"
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var p = 0f
    private var cancelled = false
    private val dirX = FloatArray(word.length)
    private val dirY = FloatArray(word.length)
    private val anim: ValueAnimator

    private val red = Color.rgb(224, 49, 49)
    private val dim = Color.rgb(42, 42, 42)
    private val dimRed = Color.rgb(95, 22, 22)

    init {
        val rnd = Random(7)
        for (i in word.indices) {
            dirX[i] = rnd.nextFloat() * 2f - 1f
            dirY[i] = rnd.nextFloat() * 2f - 1f
        }
        anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (hubMode) 1500L else 3000L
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
        if (hubMode) drawHub(c, w, h) else drawBoot(c, w, h)
    }

    private fun drawBoot(c: Canvas, w: Float, h: Float) {
        paint.shader = null
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = 100f
        val full = paint.measureText(word)
        paint.textSize = 100f * (w * 0.84f / full)
        val tw = paint.measureText(word)
        var x = (w - tw) / 2f
        val y = h / 2f + paint.textSize * 0.3f
        for (i in word.indices) {
            val s = word[i].toString()
            val cw = paint.measureText(s)
            val lightAt = i / 12f * 0.55f
            var dx = 0f
            var dy = 0f
            var a = 1f
            var col = red
            if (p < lightAt) {
                col = dim
            } else if (i >= 10 && p > 0.6f && p < 0.85f) {
                col = if (((p - 0.6f) / 0.04f).toInt() % 2 == 0) red else dimRed
            }
            if (p > 0.85f) {
                val sp = (p - 0.85f) / 0.15f
                dx = dirX[i] * sp * w * 0.5f
                dy = dirY[i] * sp * h * 0.5f
                a = 1f - sp
            }
            paint.color = col
            paint.alpha = (255 * a).toInt()
            c.drawText(s, x + dx, y + dy, paint)
            x += cw
        }
        paint.alpha = 255
    }

    private fun drawHub(c: Canvas, w: Float, h: Float) {
        val title = "вход в хаб…"
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = h * 0.16f
        var tw = paint.measureText(title)
        if (tw > w * 0.8f) {
            paint.textSize = paint.textSize * (w * 0.8f / tw)
            tw = paint.measureText(title)
        }
        val x = (w - tw) / 2f
        val y = h * 0.48f
        paint.shader = LinearGradient(
            x, 0f, x + tw, 0f,
            intArrayOf(Color.rgb(255, 159, 67), Color.rgb(255, 99, 132), Color.rgb(155, 89, 255), Color.rgb(64, 160, 255)),
            null, Shader.TileMode.CLAMP
        )
        paint.alpha = (255 * minOf(1f, p * 4f)).toInt()
        c.drawText(title, x, y, paint)
        paint.shader = null
        paint.alpha = 255

        paint.textSize = h * 0.07f
        val bw = paint.measureText(word)
        var bx = (w - bw) / 2f
        val by = h * 0.88f
        for (i in word.indices) {
            val s = word[i].toString()
            paint.color = if (p >= i / 12f * 0.7f) red else dim
            c.drawText(s, bx, by, paint)
            bx += paint.measureText(s)
        }
    }
}
