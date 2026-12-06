package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.random.Random

abstract class GameView(c: Context) : View(c) {
    var onExit: (() -> Unit)? = null
    var paused = false
    protected val h = android.os.Handler(android.os.Looper.getMainLooper())
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    protected var t = 0
    protected var score = 0
    protected var dead = false
    protected val W = 80f
    protected val H = 60f
    protected open val skyTop = 0xFF87CEEB.toInt()
    protected open val skyBot = 0xFFE0F7FA.toInt()
    protected open val night = false

    protected val tick = object : Runnable {
        override fun run() { if (!paused && !dead) { t++; update(); invalidate() }; postDelayed(this, 50) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    open fun onKey(up: Boolean) { act(up) }
    open fun touch(x: Float, y: Float, down: Boolean) {}
    protected abstract fun act(up: Boolean)
    protected abstract fun update()
    protected abstract fun drawGame(cv: Canvas)

    fun pause() { paused = !paused; invalidate() }
    protected fun die() { dead = true; invalidate() }
    protected fun clear() { t = 0; score = 0; dead = false; paused = false }

    protected fun ground(cv: Canvas) {
        p.color = 0xFF8D6E63.toInt()
        cv.drawRect(0f, H - 12, W, H, p)
        p.color = 0xFF6D4C41.toInt()
        for (i in 0..16) cv.drawRect(i * 5f, H - 12, i * 5f + 2, H, p)
    }

    protected fun hearts(cv: Canvas, n: Int) {
        p.color = 0xFFFF1744.toInt()
        for (i in 0 until n) cv.drawCircle(6f + i * 8f, 6f, 2.5f, p)
    }

    override fun onDraw(cv: Canvas) {
        val sx = width / W; val sy = height / H
        cv.save(); cv.scale(sx, sy)

        // Небо
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, H, skyTop, skyBot, android.graphics.Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        p.shader = null

        // Облака или звёзды
        if (night) {
            p.color = Color.WHITE
            for (i in 0..20) if ((t / 3 + i) % 7 == 0) cv.drawCircle(i * 4f, (i * 13) % 30f, 0.5f, p)
        } else {
            p.color = 0xCCFFFFFF.toInt()
            for (i in 0..3) cv.drawCircle(((t / 2 + i * 25) % 100).toFloat(), 8f + i * 6, 4f, p)
        }

        drawGame(cv)

        // Счёт
        p.color = Color.WHITE; p.textSize = 6f
        cv.drawText("$score", 2f, 8f, p)

        if (paused) {
            p.color = 0xAA000000.toInt(); cv.drawRect(0f, 0f, W, H, p)
            p.color = Color.WHITE; p.textSize = 8f
            cv.drawText("ПАУЗА", W / 2 - 12, H / 2, p)
            p.textSize = 4f
            cv.drawText("Vol+ удержать = продолжить", W / 2 - 25, H / 2 + 8, p)
        }

        if (dead) {
            p.color = 0xAA000000.toInt(); cv.drawRect(0f, 0f, W, H, p)
            p.color = Color.WHITE; p.textSize = 8f
            cv.drawText("GAME OVER", W / 2 - 18, H / 2, p)
            p.textSize = 4f
            cv.drawText("Счёт: $score", W / 2 - 10, H / 2 + 8, p)
            cv.drawText("Касание = заново", W / 2 - 14, H / 2 + 14, p)
        }

        cv.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / width * W; val y = e.y / height * H
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { if (dead) { clear() } else touch(x, y, true) }
            MotionEvent.ACTION_MOVE -> touch(x, y, false)
        }
        return true
    }
}

class Spr(val rows: Array<String>, val pal: Map<Char, Int>) {
    fun draw(cv: Canvas, p: Paint, x: Float, y: Float) {
        for ((r, row) in rows.withIndex()) for ((c, ch) in row.withIndex()) {
            pal[ch]?.let { p.color = it; cv.drawRect(x + c, y + r, x + c + 1, y + r + 1, p) }
        }
    }
}

/** СЛОТЫ: 3 барабана, сенсорное управление */
class SlotsView(c: Context) : GameView(c) {
    private var credits = 100
    private var bet = 10
    private var spinning = false
    private var spinT = 0
    private val symbols = listOf("🍒", "🍋", "🍊", "🍇", "⭐", "💎", "7️⃣")
    private var reels = listOf(0, 1, 2)
    private var msg = "Нажми для спина"

    override val skyTop = 0xFF1B5E20.toInt()
    override val skyBot = 0xFF0D3B12.toInt()

    override fun act(up: Boolean) {}
    override fun update() {
        if (spinning) {
            spinT++
            if (spinT % 5 == 0) reels = reels.map { Random.nextInt(symbols.size) }
            if (spinT > 30) {
                spinning = false
                reels = reels.map { Random.nextInt(symbols.size) }
                checkWin()
            }
        }
    }

    private fun checkWin() {
        val (a, b, c) = reels
        credits -= bet
        when {
            a == b && b == c -> {
                val win = when (symbols[a]) {
                    "7️⃣" -> bet * 50
                    "💎" -> bet * 20
                    "⭐" -> bet * 10
                    else -> bet * 5
                }
                credits += win
                msg = "ДЖЕКПОТ! +$win"
            }
            a == b || b == c || a == c -> {
                credits += bet * 2
                msg = "Пара! +${bet * 2}"
            }
            else -> msg = "Проигрыш"
        }
        if (credits <= 0) { credits = 100; msg = "+100 кредитов!" }
    }

    override fun touch(x: Float, y: Float, down: Boolean) {
        if (down && !spinning) { spinning = true; spinT = 0 }
    }

    override fun drawGame(cv: Canvas) {
        // Рамка автомата
        p.color = 0xFF5D4037.toInt()
        cv.drawRoundRect(RectF(10f, 8f, 70f, 50f), 4f, 4f, p)
        p.color = 0xFF3E2723.toInt()
        cv.drawRoundRect(RectF(12f, 10f, 68f, 40f), 3f, 3f, p)

        // Барабаны
        for (i in 0..2) {
            val x = 18f + i * 16f
            p.color = Color.WHITE
            cv.drawRoundRect(RectF(x, 14f, x + 12f, 36f), 2f, 2f, p)
            p.color = Color.BLACK
            p.textSize = 10f
            cv.drawText(symbols[reels[i]], x + 2, 28f, p)
        }

        // Инфо
        p.color = Color.YELLOW; p.textSize = 5f
        cv.drawText("Кредиты: $credits", 15f, 45f, p)
        cv.drawText("Ставка: $bet", 50f, 45f, p)

        p.color = Color.WHITE; p.textSize = 4f
        cv.drawText(msg, 20f, 55f, p)

        // Кнопка спина
        p.color = if (spinning) 0xFF666666.toInt() else 0xFFFF1744.toInt()
        cv.drawCircle(40f, 55f, 4f, p)
        p.color = Color.WHITE; p.textSize = 3f
        cv.drawText("СПИН", 36f, 56f, p)
    }
}

/** ПТИЧКА: любая кнопка = взмах */
class FlapView(c: Context) : GameView(c) {
    private var y = 30f; private var vy = 0f
    private val pipes = ArrayList<FloatArray>()
    private var spawn = 0
    private val bird = Spr(arrayOf(".y.", "yyy", ".y."), mapOf('y' to 0xFFFFEB3B.toInt()))

    override fun reset() { clear(); y = 30f; vy = 0f; pipes.clear(); spawn = 0 }
    override fun act(up: Boolean) { vy = 2.5f }
    override fun update() {
        vy -= 0.25f; y += vy
        if (y < 0 || y > H - 14) die()
        if (--spawn <= 0) { pipes.add(floatArrayOf(W, 15f + Random.nextFloat() * 25f)); spawn = 25 }
        for (q in pipes) {
            q[0] -= 1.5f
            if (q[0] < 18 && q[0] > 10) {
                if (y < q[1] - 8 || y > q[1] + 8) die()
            }
            if (q[0] < 10 && q[0] > 9) score++
        }
        pipes.removeAll { it[0] < -5 }
    }
    override fun drawGame(cv: Canvas) {
        for (q in pipes) {
            p.color = 0xFF66BB6A.toInt()
            cv.drawRect(q[0], 0f, q[0] + 6, q[1] - 8, p)
            cv.drawRect(q[0], q[1] + 8, q[0] + 6, H - 12, p)
        }
        ground(cv)
        bird.draw(cv, p, 14f, y - 1)
    }
}

/** ЗМЕЙКА: Vol+ = вверх, Vol- = вниз, сенсор = поворот */
class SnakeView(c: Context) : GameView(c) {
    private var x = 40f; private var y = 30f
    private var dx = 1f; private var dy = 0f
    private val tail = ArrayList<FloatArray>()
    private var fx = 20f; private var fy = 20f
    private var grow = 0

    override val skyTop = 0xFF1B5E20.toInt()
    override val skyBot = 0xFF2E7D32.toInt()

    override fun reset() { clear(); x = 40f; y = 30f; dx = 1f; dy = 0f; tail.clear(); grow = 0; spawnFood() }
    private fun spawnFood() { fx = Random.nextInt(5, 75).toFloat(); fy = Random.nextInt(5, 50).toFloat() }
    override fun act(up: Boolean) { dy = if (up) -1f else 1f; dx = 0f }
    override fun touch(x: Float, y: Float, down: Boolean) {
        if (down) { dx = if (x > this.x) 1f else -1f; dy = 0f }
    }
    override fun update() {
        tail.add(0, floatArrayOf(x, y))
        if (grow > 0) grow-- else if (tail.size > 3) tail.removeAt(tail.size - 1)
        x += dx * 2; y += dy * 2
        if (x < 0 || x > W || y < 0 || y > H - 12) die()
        for (t in tail) if (Math.abs(t[0] - x) < 2 && Math.abs(t[1] - y) < 2) die()
        if (Math.abs(x - fx) < 3 && Math.abs(y - fy) < 3) { score += 10; grow += 3; spawnFood() }
    }
    override fun drawGame(cv: Canvas) {
        p.color = 0xFFFF1744.toInt(); cv.drawCircle(fx, fy, 2f, p)
        p.color = 0xFF00E676.toInt()
        for (t in tail) cv.drawRect(t[0] - 1, t[1] - 1, t[0] + 1, t[1] + 1, p)
        cv.drawRect(x - 1.5f, y - 1.5f, x + 1.5f, y + 1.5f, p)
    }
}

/** АРКАНОИД */
class ArkView(c: Context) : GameView(c) {
    private var pad = 40f; private var bx = 40f; private var by = 40f
    private var vx = 1f; private var vy = -1.5f
    private val bricks = ArrayList<FloatArray>()
    private var lives = 3

    override val night = true
    override val skyTop = 0xFF1A237E.toInt()
    override val skyBot = 0xFF4A148C.toInt()

    override fun reset() { clear(); lives = 3; pad = 40f; build(); serve() }
    private fun build() { bricks.clear(); for (r in 0..4) for (i in 0..7) bricks.add(floatArrayOf(5f + i * 9f, 15f + r * 5f, r.toFloat())) }
    private fun serve() { bx = 40f; by = 45f; vx = 1f; vy = -1.5f }
    override fun act(up: Boolean) { pad = (pad + if (up) 5f else -5f).coerceIn(8f, 72f) }
    override fun touch(x: Float, y: Float, down: Boolean) { if (dead) { if (down) reset() } else pad = x.coerceIn(8f, 72f) }
    override fun update() {
        bx += vx; by += vy
        if (bx < 2 || bx > 78) vx = -vx
        if (by < 2) vy = -vy
        if (by > 52 && by < 55 && bx > pad - 8 && bx < pad + 8) { vy = -vy; vx = (bx - pad) / 8f * 2f }
        if (by > 60) { lives--; if (lives <= 0) die() else serve() }
        val it = bricks.iterator()
        while (it.hasNext()) { val b = it.next(); if (bx > b[0] && bx < b[0] + 8 && by > b[1] && by < b[1] + 4) { it.remove(); vy = -vy; score += 10; break } }
        if (bricks.isEmpty()) { build(); serve() }
    }
    override fun drawGame(cv: Canvas) {
        val cols = intArrayOf(0xFFEF5350.toInt(), 0xFFFFA726.toInt(), 0xFFFFEE58.toInt(), 0xFF66BB6A.toInt(), 0xFF42A5F5.toInt())
        for (b in bricks) { p.color = cols[b[2].toInt()]; cv.drawRect(b[0], b[1], b[0] + 8, b[1] + 4, p) }
        p.color = 0xFF90A4AE.toInt(); cv.drawRect(pad - 8, 54f, pad + 8, 56f, p)
        p.color = Color.WHITE; cv.drawCircle(bx, by, 1.5f, p)
        hearts(cv, lives)
    }
}

/** КОСМОС */
class SpaceView(c: Context) : GameView(c) {
    private var sx = 40f; private var lives = 3
    private val bullets = ArrayList<FloatArray>()
    private val enemies = ArrayList<FloatArray>()

    override val night = true
    override val skyTop = 0xFF000010.toInt()
    override val skyBot = 0xFF1A237E.toInt()

    override fun reset() { clear(); sx = 40f; lives = 3; bullets.clear(); enemies.clear() }
    override fun act(up: Boolean) { sx = (sx + if (up) 5f else -5f).coerceIn(5f, 75f) }
    override fun touch(x: Float, y: Float, down: Boolean) { if (dead) { if (down) reset() } else sx = x.coerceIn(5f, 75f) }
    override fun update() {
        if (t % 10 == 0) bullets.add(floatArrayOf(sx, 50f))
        if (t % 30 == 0) enemies.add(floatArrayOf(Random.nextFloat() * 70 + 5, -5f))
        for (b in bullets) b[1] -= 3f
        for (e in enemies) {
            e[1] += 1f
            for (b in bullets) if (Math.abs(b[0] - e[0]) < 4 && Math.abs(b[1] - e[1]) < 3) { e[1] = -99f; b[1] = -99f; score += 10 }
            if (e[1] > 55 && Math.abs(e[0] - sx) < 6) { e[1] = -99f; lives-- }
        }
        enemies.removeAll { it[1] < -10 || it[1] > 70 }
        bullets.removeAll { it[1] < -5 }
        if (lives <= 0) die()
    }
    override fun drawGame(cv: Canvas) {
        p.color = 0xFFFFEB3B.toInt()
        for (b in bullets) cv.drawRect(b[0] - 0.5f, b[1], b[0] + 0.5f, b[1] + 3f, p)
        p.color = 0xFF66BB6A.toInt()
        for (e in enemies) cv.drawRect(e[0] - 3, e[1] - 2, e[0] + 3, e[1] + 2, p)
        p.color = 0xFFECEFF1.toInt()
        cv.drawRect(sx - 4, 52f, sx + 4, 56f, p)
        cv.drawRect(sx - 1, 50f, sx + 1, 52f, p)
        hearts(cv, lives)
    }
}

/** ДИНОЗАВРИК */
class DinoView(c: Context) : GameView(c) {
    private var y = 0f; private var vy = 0f
    private var duck = false
    private val obs = ArrayList<FloatArray>()
    private var spawn = 0

    override val skyTop = 0xFFFFCC80.toInt()
    override val skyBot = 0xFFFFF8E1.toInt()

    override fun reset() { clear(); y = 0f; vy = 0f; obs.clear(); spawn = 0 }
    override fun act(up: Boolean) { if (up) { if (y <= 0) vy = 3f } else duck = true }
    override fun update() {
        vy -= 0.2f; y += vy; if (y < 0) { y = 0f; vy = 0f }
        duck = false
        if (--spawn <= 0) { obs.add(floatArrayOf(W, if (Random.nextInt(3) == 0) 1f else 0f)); spawn = 30 + Random.nextInt(30) }
        for (o in obs) {
            o[0] -= 2f
            if (o[0] < 20 && o[0] > 12) {
                if (o[1] == 0f) { if (y < 8f) die() } else { if (y > 4f) die() }
            }
            if (o[0] < 12 && o[0] > 11) score++
        }
        obs.removeAll { it[0] < -5 }
    }
    override fun drawGame(cv: Canvas) {
        ground(cv)
        p.color = 0xFF2E7D32.toInt()
        for (o in obs) { if (o[1] == 0f) cv.drawRect(o[0], 44f, o[0] + 3, 52f, p) else cv.drawRect(o[0], 40f, o[0] + 5, 43f, p) }
        p.color = 0xFF66BB6A.toInt()
        val dh = if (duck) 4f else 8f
        cv.drawRect(14f, 52f - y - dh, 20f, 52f - y, p)
    }
}
