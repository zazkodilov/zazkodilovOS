package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Базовый класс игры.
 * Логическое поле: ширина W = 60 единиц, высота H считается по пропорциям экрана,
 * поэтому круги остаются кругами, а игры не растягиваются на узких телефонах.
 *
 * Управление: Vol+ / Vol- (act), касания (touch: 0 = нажали, 1 = ведём, 2 = отпустили),
 * крестик в правом верхнем углу = выход, удержание Vol+ = экстренный выход в калькулятор.
 */
abstract class GameView(c: Context, private val gameKey: String) : View(c) {
    var onExit: (() -> Unit)? = null

    protected val W = 60f
    protected var H = 100f
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val rc = RectF()
    protected val pth = Path()
    protected var t = 0
    protected var score = 0
    protected var dead = false
    protected var paused = false
    protected val prefs = c.getSharedPreferences("z", Context.MODE_PRIVATE)
    protected var best = prefs.getInt("best_$gameKey", 0)

    protected open val skyTop = 0xFF87CEEB.toInt()
    protected open val skyBot = 0xFFE0F7FA.toInt()
    protected open val night = false

    private var ready = false
    private var deadAt = 0L
    private var bg: LinearGradient? = null
    private var stars = FloatArray(72)

    private val tick = object : Runnable {
        override fun run() {
            if (ready && !paused && !dead) { t++; update() }
            invalidate()
            postDelayed(this, 33)
        }
    }

    protected abstract fun reset()
    protected abstract fun update()
    protected abstract fun drawGame(cv: Canvas)
    protected open fun act(up: Boolean) {}
    protected open fun touch(x: Float, y: Float, phase: Int) {}

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onWindowFocusChanged(f: Boolean) {
        super.onWindowFocusChanged(f)
        if (!f && ready && !dead) paused = true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w <= 0 || h <= 0) return
        H = W * h / w
        bg = LinearGradient(0f, 0f, 0f, H, skyTop, skyBot, Shader.TileMode.CLAMP)
        val rnd = Random(7)
        for (i in 0 until 24) {
            stars[i * 3] = rnd.nextFloat() * W
            stars[i * 3 + 1] = rnd.nextFloat() * H * 0.85f
            stars[i * 3 + 2] = rnd.nextInt(8).toFloat()
        }
        if (!ready) { ready = true; restart() }
    }

    // ---------- управление ----------
    fun onKey(up: Boolean) {
        if (!ready) return
        if (dead) { tryRestart(); return }
        if (paused) { paused = false; return }
        act(up)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!ready) return true
        val s = width / W
        val x = e.x / s; val y = e.y / s
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(x - (W - 6f), y - 6f) < 6f) { onExit?.invoke(); return true }
                if (paused) { paused = false; return true }
                if (dead) { tryRestart(); return true }
                touch(x, y, 0)
            }
            MotionEvent.ACTION_MOVE -> if (!paused && !dead) touch(x, y, 1)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!paused && !dead) touch(x, y, 2)
        }
        return true
    }

    private fun tryRestart() { if (SystemClock.uptimeMillis() - deadAt > 600) restart() }

    protected fun restart() { t = 0; score = 0; dead = false; paused = false; reset() }

    protected fun die() {
        if (dead) return
        dead = true; deadAt = SystemClock.uptimeMillis(); saveBest()
    }

    protected fun saveBest() {
        if (score > best) { best = score; prefs.edit().putInt("best_$gameKey", best).apply() }
    }

    // ---------- рисование ----------
    protected fun fill(color: Int) { p.style = Paint.Style.FILL; p.shader = null; p.color = color }

    protected fun rrect(cv: Canvas, l: Float, tp: Float, r: Float, b: Float, rad: Float, color: Int) {
        fill(color); rc.set(l, tp, r, b); cv.drawRoundRect(rc, rad, rad, p)
    }

    protected fun circle(cv: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill(color); cv.drawCircle(x, y, r, p)
    }

    protected fun txt(cv: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
                      align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) {
        p.style = Paint.Style.FILL; p.shader = null
        p.textSize = size; p.color = color; p.textAlign = align
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        cv.drawText(s, x, y, p)
        p.textAlign = Paint.Align.LEFT; p.typeface = Typeface.DEFAULT
    }

    protected fun shadowText(cv: Canvas, s: String, x: Float, y: Float, size: Float,
                             color: Int = Color.WHITE, align: Paint.Align = Paint.Align.LEFT) {
        txt(cv, s, x + 0.4f, y + 0.4f, size, 0x88000000.toInt(), align, true)
        txt(cv, s, x, y, size, color, align, true)
    }

    protected fun hearts(cv: Canvas, n: Int) {
        for (i in 0 until n) {
            val x = W - 31f + i * 6f; val y = 6f
            fill(0xFFFF1744.toInt())
            cv.drawCircle(x - 1.2f, y - 0.8f, 1.7f, p)
            cv.drawCircle(x + 1.2f, y - 0.8f, 1.7f, p)
            pth.reset(); pth.moveTo(x - 2.8f, y - 0.2f); pth.lineTo(x, y + 3.2f); pth.lineTo(x + 2.8f, y - 0.2f); pth.close()
            cv.drawPath(pth, p)
        }
    }

    protected fun groundAt(cv: Canvas, gy: Float, scroll: Float) {
        fill(0xFF7CB342.toInt()); cv.drawRect(0f, gy, W, gy + 2.2f, p)
        fill(0xFF8D6E63.toInt()); cv.drawRect(0f, gy + 2.2f, W, H, p)
        fill(0xFF6D4C41.toInt())
        var x = -(scroll % 6f)
        while (x < W) { cv.drawRect(x, gy + 4.5f, x + 2.5f, gy + 5.5f, p); x += 6f }
    }

    private fun cloud(cv: Canvas, x: Float, y: Float) {
        cv.drawCircle(x, y, 3f, p); cv.drawCircle(x + 3.5f, y - 1.5f, 3.8f, p); cv.drawCircle(x + 7f, y, 3f, p)
        rc.set(x - 3f, y, x + 10f, y + 3f); cv.drawRoundRect(rc, 1.5f, 1.5f, p)
    }

    override fun onDraw(cv: Canvas) {
        if (!ready) return
        val s = width / W
        cv.save(); cv.scale(s, s)

        // фон
        p.style = Paint.Style.FILL; p.shader = bg; cv.drawRect(0f, 0f, W, H, p); p.shader = null
        if (night) {
            for (i in 0 until 24) {
                val ph = (t / 6 + stars[i * 3 + 2].toInt()) % 8
                p.color = Color.WHITE; p.alpha = if (ph < 2) 90 else 230
                cv.drawCircle(stars[i * 3], stars[i * 3 + 1], if (i % 5 == 0) 0.7f else 0.4f, p)
            }
            p.alpha = 255
        } else {
            p.color = 0xB3FFFFFF.toInt()
            for (i in 0 until 4) cloud(cv, ((t * 0.25f + i * 22f) % (W + 24f)) - 12f, 22f + i * 17f)
        }

        drawGame(cv)
        drawHud(cv)

        if (paused) {
            fill(0xAA000000.toInt()); cv.drawRect(0f, 0f, W, H, p)
            txt(cv, "ПАУЗА", W / 2, H / 2, 9f, Color.WHITE, Paint.Align.CENTER, true)
            txt(cv, "Коснись или нажми кнопку", W / 2, H / 2 + 7f, 3.6f, 0xCCFFFFFF.toInt(), Paint.Align.CENTER)
        }
        if (dead) {
            fill(0xB3000000.toInt()); cv.drawRect(0f, 0f, W, H, p)
            txt(cv, "GAME OVER", W / 2, H / 2 - 6f, 9f, Color.WHITE, Paint.Align.CENTER, true)
            txt(cv, "Счёт: $score", W / 2, H / 2 + 3f, 5.5f, 0xFFFFD54F.toInt(), Paint.Align.CENTER, true)
            txt(cv, "Рекорд: $best", W / 2, H / 2 + 10f, 4.2f, 0xCCFFFFFF.toInt(), Paint.Align.CENTER)
            txt(cv, "Касание — заново", W / 2, H / 2 + 19f, 3.8f, 0xCCFFFFFF.toInt(), Paint.Align.CENTER)
        }
        cv.restore()
    }

    private fun drawHud(cv: Canvas) {
        shadowText(cv, "$score", 3f, 11f, 8f)
        if (best > 0) txt(cv, "★ $best", 3f, 17f, 3.6f, 0xCCFFFFFF.toInt())
        // кнопка выхода
        fill(0x66000000); cv.drawCircle(W - 6f, 6f, 4f, p)
        p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = 0.9f; p.strokeCap = Paint.Cap.ROUND
        cv.drawLine(W - 7.8f, 4.2f, W - 4.2f, 7.8f, p)
        cv.drawLine(W - 7.8f, 7.8f, W - 4.2f, 4.2f, p)
        p.style = Paint.Style.FILL
    }
}

/* ============================== СЛОТЫ ============================== */
class SlotsView(c: Context) : GameView(c, "slots") {
    private val symbols = arrayOf("🍒", "🍋", "🍊", "🍇", "⭐", "💎", "7")
    private val weights = intArrayOf(30, 24, 20, 14, 8, 3, 1)
    private val bets = intArrayOf(5, 10, 25, 50)
    private var betIdx = 1
    private var credits = 100
    private val shown = IntArray(3)
    private val fin = IntArray(3)
    private val stops = intArrayOf(22, 34, 46)
    private var spinning = false
    private var spinT = 0
    private var msg = "Нажми СПИН"
    private var flash = 0

    override val night = true
    override val skyTop = 0xFF0B3D2E.toInt()
    override val skyBot = 0xFF04180F.toInt()

    private fun cy() = ((H - 107f) / 2f + 37f).coerceAtLeast(37f)

    private fun rnd(): Int {
        var r = Random.nextInt(100)
        for (i in weights.indices) { r -= weights[i]; if (r < 0) return i }
        return 0
    }

    override fun reset() {
        credits = prefs.getInt("slots_credits", 100).coerceAtLeast(bets[0])
        betIdx = 1; spinning = false; flash = 0; msg = "Нажми СПИН"
        for (i in 0..2) shown[i] = i
        score = credits
    }

    private fun spin() {
        if (spinning) return
        while (betIdx > 0 && bets[betIdx] > credits) betIdx--
        val bet = bets[betIdx]
        if (credits < bet) { credits = 100; msg = "Бонус +100 кредитов!"; score = credits; return }
        credits -= bet; score = credits
        for (i in 0..2) fin[i] = rnd()
        spinning = true; spinT = 0; flash = 0; msg = "Крутим..."
    }

    private fun settle() {
        val bet = bets[betIdx]
        val a = fin[0]; val b = fin[1]; val c3 = fin[2]
        val triple = a == b && b == c3
        val win = when {
            triple -> bet * when (a) { 6 -> 50; 5 -> 20; 4 -> 10; else -> 5 }
            a == b || b == c3 || a == c3 -> bet * 2
            else -> 0
        }
        if (win > 0) {
            credits += win; flash = 40
            msg = if (triple) "ДЖЕКПОТ! +$win" else "Пара! +$win"
        } else msg = "Не повезло"
        if (credits < bets[0]) { credits = 100; msg = "Бонус +100 кредитов!" }
        score = credits; saveBest()
        prefs.edit().putInt("slots_credits", credits).apply()
    }

    override fun update() {
        if (flash > 0) flash--
        if (!spinning) return
        spinT++
        for (i in 0..2) {
            if (spinT < stops[i]) { if (spinT % 2 == 0) shown[i] = Random.nextInt(symbols.size) } else shown[i] = fin[i]
        }
        if (spinT >= stops[2]) { spinning = false; settle() }
    }

    override fun act(up: Boolean) {
        if (up) spin() else if (!spinning) betIdx = (betIdx + 1) % bets.size
    }

    override fun touch(x: Float, y: Float, phase: Int) {
        if (phase != 0) return
        val cy = cy()
        when {
            hypot(x - 15f, y - (cy + 44f)) < 7f -> if (!spinning && betIdx > 0) betIdx--
            hypot(x - 45f, y - (cy + 44f)) < 7f -> if (!spinning && betIdx < bets.size - 1) betIdx++
            hypot(x - 30f, y - (cy + 60f)) < 11f -> spin()
            y > cy - 17f && y < cy + 17f -> spin()
        }
    }

    override fun drawGame(cv: Canvas) {
        val cy = cy()
        shadowText(cv, "СЛОТЫ", W / 2, cy - 29f, 9f, 0xFFFFD54F.toInt(), Paint.Align.CENTER)

        rrect(cv, 4f, cy - 26f, W - 4f, cy + 72f, 7f, 0xFF4E1010.toInt())
        rrect(cv, 6f, cy - 24f, W - 6f, cy + 70f, 6f, 0xFF8E2424.toInt())
        txt(cv, msg, W / 2, cy - 19.5f, 4.3f, 0xFFFFF59D.toInt(), Paint.Align.CENTER, true)

        val glow = if (flash > 0 && (flash / 4) % 2 == 0) 0xFFFFEB3B.toInt() else 0xFF3E2723.toInt()
        rrect(cv, 6f, cy - 16f, W - 6f, cy + 16f, 4f, glow)
        rrect(cv, 7.5f, cy - 14.5f, W - 7.5f, cy + 14.5f, 3f, 0xFFFFF3C4.toInt())

        for (i in 0..2) {
            val x = 8.5f + i * 14.5f
            rrect(cv, x, cy - 13f, x + 13.5f, cy + 13f, 2f, Color.WHITE)
            val off = if (spinning && spinT < stops[i]) ((spinT % 2) * 4 - 2).toFloat() else 0f
            val s = symbols[shown[i]]
            if (s == "7") txt(cv, s, x + 6.75f, cy + 5f + off, 16f, 0xFFD50000.toInt(), Paint.Align.CENTER, true)
            else txt(cv, s, x + 6.75f, cy + 5f + off, 14f, Color.BLACK, Paint.Align.CENTER)
        }
        // линия выплаты
        fill(0x55D50000); cv.drawRect(7.5f, cy - 0.3f, W - 7.5f, cy + 0.3f, p)

        rrect(cv, 10f, cy + 21f, W - 10f, cy + 33f, 3f, 0xFF2B0D0D.toInt())
        txt(cv, "КРЕДИТЫ  $credits", W / 2, cy + 29.5f, 5.6f, 0xFFFFD54F.toInt(), Paint.Align.CENTER, true)

        circle(cv, 15f, cy + 44f, 5.5f, 0xFF5D1212.toInt())
        circle(cv, 45f, cy + 44f, 5.5f, 0xFF5D1212.toInt())
        txt(cv, "−", 15f, cy + 47f, 9f, Color.WHITE, Paint.Align.CENTER, true)
        txt(cv, "+", 45f, cy + 47f, 9f, Color.WHITE, Paint.Align.CENTER, true)
        txt(cv, "СТАВКА", 30f, cy + 42f, 3.2f, 0xCCFFFFFF.toInt(), Paint.Align.CENTER)
        txt(cv, "${bets[betIdx]}", 30f, cy + 48f, 5.5f, Color.WHITE, Paint.Align.CENTER, true)

        circle(cv, 30f, cy + 61.5f, 9.5f, 0x66000000)
        circle(cv, 30f, cy + 60f, 9f, if (spinning) 0xFF757575.toInt() else 0xFFFF1744.toInt())
        circle(cv, 30f, cy + 57.5f, 6f, if (spinning) 0x22FFFFFF else 0x44FFFFFF)
        txt(cv, "СПИН", 30f, cy + 61.5f, 4.4f, Color.WHITE, Paint.Align.CENTER, true)
    }
}

/* ============================== ПТИЧКА ============================== */
class FlapView(c: Context) : GameView(c, "flap") {
    private var y = 50f
    private var vy = 0f
    private val bx = 16f
    private val pipes = ArrayList<FloatArray>() // x, центр щели, засчитана (0/1)
    private var waiting = true
    private var spawnIn = 0
    private var scroll = 0f
    private val gap = 30f
    private val pw = 9f
    private val speed = 0.95f

    private fun gy() = H - 10f

    override fun reset() {
        y = H * 0.4f; vy = 0f; pipes.clear(); waiting = true; spawnIn = 10; scroll = 0f
    }

    private fun flap() { waiting = false; vy = -2.5f }
    override fun act(up: Boolean) = flap()
    override fun touch(x: Float, y: Float, phase: Int) { if (phase == 0) flap() }

    override fun update() {
        if (waiting) { y = H * 0.4f + sin(t * 0.2f) * 2f; scroll += speed * 0.5f; return }
        scroll += speed
        vy = min(3.6f, vy + 0.17f)
        y += vy
        if (y < 3f) { y = 3f; vy = 0f }
        if (y > gy() - 3f) { y = gy() - 3f; die(); return }

        if (--spawnIn <= 0) {
            val lo = 14f + gap / 2f
            val hi = gy() - 12f - gap / 2f
            pipes.add(floatArrayOf(W + 2f, lo + Random.nextFloat() * (hi - lo), 0f))
            spawnIn = 42
        }
        for (q in pipes) {
            q[0] -= speed
            val inX = bx + 2.3f > q[0] && bx - 2.3f < q[0] + pw
            if (inX && (y - 2.3f < q[1] - gap / 2f || y + 2.3f > q[1] + gap / 2f)) { die(); return }
            if (q[2] == 0f && q[0] + pw < bx - 2f) { q[2] = 1f; score++ }
        }
        pipes.removeAll { it[0] < -pw - 2f }
    }

    private fun pipe(cv: Canvas, x: Float, y1: Float, y2: Float, capNearTop: Boolean) {
        rrect(cv, x, y1, x + pw, y2, 0.6f, 0xFF43A047.toInt())
        rrect(cv, x + 1.2f, y1, x + 3f, y2, 0.5f, 0x55FFFFFF)
        rrect(cv, x + pw - 2.2f, y1, x + pw, y2, 0.5f, 0x33000000)
        val cy = if (capNearTop) y1 else y2 - 4f
        rrect(cv, x - 1f, cy, x + pw + 1f, cy + 4f, 1f, 0xFF2E7D32.toInt())
        rrect(cv, x, cy + 0.6f, x + 2.8f, cy + 3.4f, 0.6f, 0x44FFFFFF)
    }

    override fun drawGame(cv: Canvas) {
        for (q in pipes) {
            pipe(cv, q[0], -2f, q[1] - gap / 2f, false)
            pipe(cv, q[0], q[1] + gap / 2f, gy(), true)
        }
        groundAt(cv, gy(), scroll)

        cv.save()
        cv.rotate((vy * 9f).coerceIn(-25f, 70f), bx, y)
        circle(cv, bx, y, 3f, 0xFFFFD600.toInt())
        circle(cv, bx - 0.4f, y + 0.8f, 2.2f, 0xFFFFEE58.toInt())
        // крыло
        val wy = if ((t / 3) % 2 == 0) -0.6f else 1.0f
        rc.set(bx - 3.4f, y + wy - 0.5f, bx + 0.4f, y + wy + 1.7f); fill(0xFFF9A825.toInt()); cv.drawOval(rc, p)
        // глаз и клюв
        circle(cv, bx + 1.4f, y - 1f, 1.1f, Color.WHITE)
        circle(cv, bx + 1.7f, y - 1f, 0.55f, Color.BLACK)
        pth.reset(); pth.moveTo(bx + 2.6f, y - 0.2f); pth.lineTo(bx + 5.2f, y + 0.6f); pth.lineTo(bx + 2.6f, y + 1.6f); pth.close()
        fill(0xFFFF6D00.toInt()); cv.drawPath(pth, p)
        cv.restore()

        if (waiting) {
            txt(cv, "Коснись, чтобы взмахнуть", W / 2, H * 0.62f, 4f, Color.WHITE, Paint.Align.CENTER, true)
        }
    }
}

/* ============================== ЗМЕЙКА ============================== */
/** Vol+ = поворот налево, Vol- = направо. Касание: левая/правая половина = поворот, свайп = направление. */
class SnakeView(c: Context) : GameView(c, "snake") {
    private val cols = 15
    private val cell = 4f
    private val oy = 20f
    private var rows = 20
    private val body = ArrayList<IntArray>()
    private var dx = 1; private var dy = 0
    private var ndx = 1; private var ndy = 0
    private var fx = 0; private var fy = 0
    private var tk = 0
    private var sx0 = 0f; private var sy0 = 0f
    private var swiped = false

    override val skyTop = 0xFF1B5E20.toInt()
    override val skyBot = 0xFF0D3B12.toInt()

    override fun reset() {
        rows = ((H - oy - 3f) / cell).toInt()
        body.clear()
        val cx = cols / 2; val cy = rows / 2
        for (i in 0..2) body.add(intArrayOf(cx - i, cy))
        dx = 1; dy = 0; ndx = 1; ndy = 0; tk = 0
        spawnFood()
    }

    private fun spawnFood() {
        do { fx = Random.nextInt(cols); fy = Random.nextInt(rows) } while (body.any { it[0] == fx && it[1] == fy })
    }

    private fun setDir(nx: Int, ny: Int) {
        if (nx == -dx && ny == -dy) return
        ndx = nx; ndy = ny
    }

    override fun act(up: Boolean) {
        if (up) setDir(ndy, -ndx) else setDir(-ndy, ndx)
    }

    override fun touch(x: Float, y: Float, phase: Int) {
        when (phase) {
            0 -> { sx0 = x; sy0 = y; swiped = false }
            1 -> if (!swiped) {
                val ddx = x - sx0; val ddy = y - sy0
                if (hypot(ddx, ddy) > 6f) {
                    if (abs(ddx) > abs(ddy)) setDir(if (ddx > 0) 1 else -1, 0) else setDir(0, if (ddy > 0) 1 else -1)
                    swiped = true
                }
            }
            2 -> if (!swiped) act(x < W / 2f)
        }
    }

    override fun update() {
        tk++
        val interval = max(2, 5 - score / 100)
        if (tk % interval != 0) return
        dx = ndx; dy = ndy
        val hx = body[0][0] + dx; val hy = body[0][1] + dy
        if (hx < 0 || hy < 0 || hx >= cols || hy >= rows) { die(); return }
        for (i in 0 until body.size - 1) if (body[i][0] == hx && body[i][1] == hy) { die(); return }
        body.add(0, intArrayOf(hx, hy))
        if (hx == fx && hy == fy) { score += 10; spawnFood() } else body.removeAt(body.size - 1)
    }

    override fun drawGame(cv: Canvas) {
        for (r in 0 until rows) for (c in 0 until cols) {
            fill(if ((r + c) % 2 == 0) 0xFF2E7D32.toInt() else 0xFF388E3C.toInt())
            cv.drawRect(c * cell, oy + r * cell, (c + 1) * cell, oy + (r + 1) * cell, p)
        }
        // яблоко
        val ax = fx * cell + cell / 2f; val ay = oy + fy * cell + cell / 2f
        circle(cv, ax, ay + 0.2f, 1.7f, 0xFFE53935.toInt())
        circle(cv, ax - 0.5f, ay - 0.4f, 0.5f, 0x88FFFFFF.toInt())
        rrect(cv, ax - 0.2f, ay - 2.4f, ax + 0.4f, ay - 1.2f, 0.3f, 0xFF3E2723.toInt())
        rrect(cv, ax + 0.4f, ay - 2.4f, ax + 1.6f, ay - 1.6f, 0.4f, 0xFF9CCC65.toInt())

        // змея
        val n = body.size
        for (i in n - 1 downTo 0) {
            val k = if (n <= 1) 0f else i.toFloat() / (n - 1)
            val g = (230 - 90 * k).toInt()
            val col = Color.rgb(20, g, 90 - (50 * k).toInt())
            val s = body[i]
            val inset = if (i == 0) 0.1f else 0.3f
            rrect(cv, s[0] * cell + inset, oy + s[1] * cell + inset, (s[0] + 1) * cell - inset, oy + (s[1] + 1) * cell - inset, 1.2f, col)
        }
        val hd = body[0]
        val hcx = hd[0] * cell + cell / 2f; val hcy = oy + hd[1] * cell + cell / 2f
        val px = -dy * 0.9f; val py = dx * 0.9f
        for (sgn in intArrayOf(-1, 1)) {
            val ex = hcx + dx * 0.7f + px * sgn; val ey = hcy + dy * 0.7f + py * sgn
            circle(cv, ex, ey, 0.75f, Color.WHITE)
            circle(cv, ex + dx * 0.25f, ey + dy * 0.25f, 0.4f, Color.BLACK)
        }
    }
}

/* ============================== АРКАНОИД ============================== */
class ArkView(c: Context) : GameView(c, "ark") {
    private val pw = 14f
    private var pad = 30f
    private var bx = 30f; private var by = 0f
    private var vx = 0f; private var vy = 0f
    private var speed = 1.7f
    private var stuck = true
    private var stuckT = 0
    private var lives = 3
    private var level = 1
    private val bricks = ArrayList<FloatArray>() // x, y, ряд
    private val bw = 6.4f
    private val bh = 3.8f
    private val rowCols = intArrayOf(
        0xFFEF5350.toInt(), 0xFFFFA726.toInt(), 0xFFFFEE58.toInt(),
        0xFF66BB6A.toInt(), 0xFF42A5F5.toInt(), 0xFFAB47BC.toInt()
    )

    override val night = true
    override val skyTop = 0xFF1A237E.toInt()
    override val skyBot = 0xFF4A148C.toInt()

    private fun padY() = H - 16f

    private fun build() {
        bricks.clear()
        for (r in 0 until 6) for (i in 0 until 8) bricks.add(floatArrayOf(2f + i * 7f, 22f + r * 4.6f, r.toFloat()))
    }

    private fun stick() { stuck = true; stuckT = 0; vx = 0f; vy = 0f }

    private fun launch() {
        if (!stuck) return
        stuck = false
        val a = (Random.nextFloat() - 0.5f) * 0.8f
        vx = speed * sin(a); vy = -speed * cos(a)
    }

    override fun reset() {
        pad = W / 2f; lives = 3; level = 1; speed = 1.7f
        build(); stick()
    }

    override fun act(up: Boolean) {
        pad = (pad + (if (up) 8f else -8f)).coerceIn(pw / 2f, W - pw / 2f)
    }

    override fun touch(x: Float, y: Float, phase: Int) {
        pad = x.coerceIn(pw / 2f, W - pw / 2f)
        if (phase == 0) launch()
    }

    private fun normalize() {
        val m = hypot(vx, vy)
        if (m > 0f) { vx = vx / m * speed; vy = vy / m * speed }
        if (abs(vy) < 0.45f) vy = if (vy < 0f) -0.45f else 0.45f
    }

    override fun update() {
        if (stuck) {
            bx = pad; by = padY() - 1.6f
            stuckT++
            if (stuckT > 45) launch()
            return
        }
        for (step in 0 until 2) {
            bx += vx * 0.5f; by += vy * 0.5f

            if (bx < 1.5f) { bx = 1.5f; vx = abs(vx) }
            if (bx > W - 1.5f) { bx = W - 1.5f; vx = -abs(vx) }
            if (by < 16.5f) { by = 16.5f; vy = abs(vy) }

            // платформа
            if (vy > 0f && by + 1.5f >= padY() && by + 1.5f <= padY() + 3f &&
                bx > pad - pw / 2f - 1.5f && bx < pad + pw / 2f + 1.5f) {
                val a = ((bx - pad) / (pw / 2f)).coerceIn(-1f, 1f) * 1.05f
                vx = speed * sin(a); vy = -speed * cos(a)
                by = padY() - 1.5f
            }

            if (by > H - 2f) {
                lives--
                if (lives <= 0) die() else stick()
                return
            }

            var hit = -1
            for (i in bricks.indices) {
                val b = bricks[i]
                val cx = bx.coerceIn(b[0], b[0] + bw); val cy = by.coerceIn(b[1], b[1] + bh)
                val ddx = bx - cx; val ddy = by - cy
                if (ddx * ddx + ddy * ddy < 2.25f) {
                    hit = i
                    if (abs(ddx) > abs(ddy)) vx = if (ddx > 0f) abs(vx) else -abs(vx)
                    else vy = if (ddy > 0f) abs(vy) else -abs(vy)
                    break
                }
            }
            if (hit >= 0) {
                bricks.removeAt(hit)
                score += 10 * level
                speed = min(2.8f, speed + 0.004f)
                normalize()
            }
        }
        if (bricks.isEmpty()) {
            level++; speed = min(2.8f, speed + 0.15f)
            build(); stick()
        }
    }

    override fun drawGame(cv: Canvas) {
        txt(cv, "Ур. $level", W / 2, 8.5f, 4.2f, 0xCCFFFFFF.toInt(), Paint.Align.CENTER, true)
        for (b in bricks) {
            val col = rowCols[b[2].toInt()]
            rrect(cv, b[0], b[1], b[0] + bw, b[1] + bh, 0.8f, col)
            rrect(cv, b[0] + 0.4f, b[1] + 0.3f, b[0] + bw - 0.4f, b[1] + 1.2f, 0.4f, 0x44FFFFFF)
        }
        rrect(cv, pad - pw / 2f, padY(), pad + pw / 2f, padY() + 2.8f, 1.4f, 0xFFB0BEC5.toInt())
        rrect(cv, pad - pw / 2f + 1f, padY() + 0.3f, pad + pw / 2f - 1f, padY() + 1.2f, 0.5f, 0x88FFFFFF.toInt())
        circle(cv, bx, by, 2.4f, 0x33FFFFFF)
        circle(cv, bx, by, 1.5f, Color.WHITE)
        hearts(cv, lives)
        if (stuck) txt(cv, "Касание — запуск", W / 2, H * 0.62f, 3.8f, Color.WHITE, Paint.Align.CENTER, true)
    }
}

/* ============================== КОСМОС ============================== */
class SpaceView(c: Context) : GameView(c, "space") {
    private var sx = 30f
    private var tx = 30f
    private var lives = 3
    private var inv = 0
    private val bullets = ArrayList<FloatArray>()   // x, y
    private val enemies = ArrayList<FloatArray>()   // x, y, тип, baseX, hp, фаза
    private val parts = ArrayList<FloatArray>()     // x, y, vx, vy, жизнь

    override val night = true
    override val skyTop = 0xFF000010.toInt()
    override val skyBot = 0xFF1A237E.toInt()

    private fun shipY() = H - 20f

    override fun reset() {
        sx = W / 2f; tx = sx; lives = 3; inv = 0
        bullets.clear(); enemies.clear(); parts.clear()
    }

    override fun act(up: Boolean) { tx = (tx + (if (up) 8f else -8f)).coerceIn(5f, W - 5f) }
    override fun touch(x: Float, y: Float, phase: Int) { tx = x.coerceIn(5f, W - 5f) }

    private fun boom(x: Float, y: Float) {
        for (i in 0 until 10) {
            val a = Random.nextFloat() * 6.2832f; val v = 0.4f + Random.nextFloat() * 1.2f
            parts.add(floatArrayOf(x, y, cos(a) * v, sin(a) * v, 14f))
        }
    }

    private fun spawnEnemy() {
        val x = 6f + Random.nextFloat() * (W - 12f)
        val type = when {
            score >= 150 && Random.nextInt(4) == 0 -> 1
            score >= 60 && Random.nextInt(3) == 0 -> 2
            else -> 0
        }
        enemies.add(floatArrayOf(x, -4f, type.toFloat(), x, if (type == 1) 3f else 1f, Random.nextFloat() * 6f))
    }

    override fun update() {
        if (t % 8 == 0) bullets.add(floatArrayOf(sx, shipY() - 4f))
        if (t % max(16, 42 - score / 15) == 0) spawnEnemy()
        if (inv > 0) inv--
        sx += (tx - sx) * 0.35f

        for (b in bullets) b[1] -= 3f
        val sp = min(1.4f, 0.5f + score * 0.0007f)
        for (e in enemies) {
            e[1] += if (e[2] == 1f) sp * 0.7f else sp
            if (e[2] == 2f) e[0] = (e[3] + sin(e[5] + t * 0.08f) * 10f).coerceIn(4f, W - 4f)

            for (b in bullets) {
                if (b[1] > -50f && abs(b[0] - e[0]) < 4.5f && abs(b[1] - e[1]) < 3.5f) {
                    b[1] = -99f; e[4] -= 1f
                    if (e[4] <= 0f) { boom(e[0], e[1]); score += if (e[2] == 1f) 25 else 10 }
                }
            }
            if (e[4] > 0f && inv == 0 && abs(e[0] - sx) < 5f && abs(e[1] - shipY()) < 5f) {
                lives--; inv = 45; boom(e[0], e[1]); e[4] = 0f
            } else if (e[4] > 0f && e[1] > H - 6f) {
                lives--; boom(e[0], H - 6f); e[4] = 0f
            }
        }
        enemies.removeAll { it[4] <= 0f }
        bullets.removeAll { it[1] < -5f }
        for (q in parts) { q[0] += q[2]; q[1] += q[3]; q[4] -= 1f }
        parts.removeAll { it[4] <= 0f }
        if (lives <= 0) die()
    }

    override fun drawGame(cv: Canvas) {
        for (b in bullets) rrect(cv, b[0] - 0.5f, b[1], b[0] + 0.5f, b[1] + 3f, 0.5f, 0xFFFFEB3B.toInt())

        for (e in enemies) {
            val x = e[0]; val y = e[1]
            when (e[2].toInt()) {
                1 -> {
                    rc.set(x - 5f, y - 2f, x + 5f, y + 3f); fill(0xFFB71C1C.toInt()); cv.drawOval(rc, p)
                    rc.set(x - 2.5f, y - 4f, x + 2.5f, y); fill(0xFFEF5350.toInt()); cv.drawOval(rc, p)
                    circle(cv, x - 2.5f, y + 0.5f, 0.7f, 0xFFFFEB3B.toInt()); circle(cv, x + 2.5f, y + 0.5f, 0.7f, 0xFFFFEB3B.toInt())
                }
                2 -> {
                    pth.reset(); pth.moveTo(x - 4f, y - 2.5f); pth.lineTo(x + 4f, y - 2.5f); pth.lineTo(x, y + 3f); pth.close()
                    fill(0xFFFF9800.toInt()); cv.drawPath(pth, p)
                    circle(cv, x, y - 1f, 1f, 0xFFFFF3E0.toInt())
                }
                else -> {
                    rc.set(x - 4.5f, y - 1.5f, x + 4.5f, y + 2.5f); fill(0xFF43A047.toInt()); cv.drawOval(rc, p)
                    rc.set(x - 2.2f, y - 3.5f, x + 2.2f, y); fill(0xFF81C784.toInt()); cv.drawOval(rc, p)
                    circle(cv, x - 2f, y + 1.2f, 0.5f, Color.WHITE); circle(cv, x + 2f, y + 1.2f, 0.5f, Color.WHITE)
                }
            }
        }

        for (q in parts) circle(cv, q[0], q[1], 0.5f + q[4] / 20f, if (q[4] > 7f) 0xFFFFCA28.toInt() else 0xFFFF5722.toInt())

        if (inv == 0 || (t / 3) % 2 == 0) {
            val y = shipY()
            pth.reset()
            pth.moveTo(sx, y - 5f); pth.lineTo(sx + 5f, y + 4f); pth.lineTo(sx + 1.6f, y + 2.5f)
            pth.lineTo(sx - 1.6f, y + 2.5f); pth.lineTo(sx - 5f, y + 4f); pth.close()
            fill(0xFFECEFF1.toInt()); cv.drawPath(pth, p)
            circle(cv, sx, y - 0.5f, 1.3f, 0xFF29B6F6.toInt())
            val fl = if ((t / 2) % 2 == 0) 3f else 4.5f
            pth.reset(); pth.moveTo(sx - 1.2f, y + 2.8f); pth.lineTo(sx, y + 2.8f + fl); pth.lineTo(sx + 1.2f, y + 2.8f); pth.close()
            fill(0xFFFF9100.toInt()); cv.drawPath(pth, p)
        }
        hearts(cv, lives)
    }
}

/* ============================== ДИНОЗАВРИК ============================== */
/** Vol+ / верх экрана = прыжок, Vol- / низ экрана = пригнуться (на ~0,6 с) */
class DinoView(c: Context) : GameView(c, "dino") {
    private var y = 0f
    private var vy = 0f
    private var duckT = 0
    private var scroll = 0f
    private var nextGap = 0f
    private val obs = ArrayList<FloatArray>() // x, вид(0 кактус, 1 большой, 2 двойной, 3 птица), ширина, высота, высота_над_землёй
    private val dx = 10f

    override val skyTop = 0xFFFFCC80.toInt()
    override val skyBot = 0xFFFFF8E1.toInt()

    private fun gy() = H - 14f
    private fun speed() = min(3.2f, 1.3f + t * 0.0007f)

    override fun reset() {
        y = 0f; vy = 0f; duckT = 0; scroll = 0f; nextGap = 24f; obs.clear()
    }

    private fun jump() { if (y <= 0.01f) vy = 3.1f }
    private fun duck() { duckT = 20; if (y > 0f) vy -= 2.0f }

    override fun act(up: Boolean) { if (up) jump() else duck() }
    override fun touch(x: Float, y: Float, phase: Int) { if (phase == 0) { if (y < H * 0.62f) jump() else duck() } }

    private fun spawn() {
        val k = Random.nextInt(10)
        val o = when {
            score >= 100 && k >= 7 -> floatArrayOf(W + 2f, 3f, 6f, 3.2f, 5f)
            k >= 5 -> floatArrayOf(W + 2f, 1f, 5f, 10f, 0f)
            k >= 3 -> floatArrayOf(W + 2f, 2f, 9f, 7f, 0f)
            else -> floatArrayOf(W + 2f, 0f, 3.5f, 7f, 0f)
        }
        obs.add(o)
        nextGap = 26f + speed() * 14f + Random.nextFloat() * 30f
    }

    override fun update() {
        val s = speed()
        scroll += s
        score = (scroll / 4f).toInt()
        vy -= 0.28f; y += vy
        if (y < 0f) { y = 0f; vy = 0f }
        if (duckT > 0) duckT--

        nextGap -= s
        if (nextGap <= 0f) spawn()

        val ducking = duckT > 0 && y <= 0.01f
        val h = if (ducking) 4.5f else 8.5f
        val w = if (ducking) 9f else 5f
        val dTop = gy() - y - h; val dBot = gy() - y
        for (o in obs) {
            o[0] -= s
            val oTop = gy() - o[4] - o[3]; val oBot = gy() - o[4]
            if (dx + 1f + w > o[0] && dx + 1f < o[0] + o[2] && dBot > oTop + 0.5f && dTop < oBot - 0.5f) { die(); return }
        }
        obs.removeAll { it[0] < -12f }
    }

    private fun cactus(cv: Canvas, x: Float, base: Float, w: Float, h: Float) {
        rrect(cv, x + w / 2f - 1f, base - h, x + w / 2f + 1f, base, 0.8f, 0xFF2E7D32.toInt())
        rrect(cv, x, base - h * 0.65f, x + 1.1f, base - h * 0.35f, 0.5f, 0xFF2E7D32.toInt())
        rrect(cv, x + w - 1.1f, base - h * 0.75f, x + w, base - h * 0.45f, 0.5f, 0xFF2E7D32.toInt())
    }

    override fun drawGame(cv: Canvas) {
        groundAt(cv, gy(), scroll)

        for (o in obs) {
            val base = gy() - o[4]
            when (o[1].toInt()) {
                3 -> {
                    val flap = (t / 4) % 2 == 0
                    rrect(cv, o[0], base - 3.2f, o[0] + 5f, base - 0.6f, 1.2f, 0xFF5D4037.toInt())
                    pth.reset()
                    if (flap) { pth.moveTo(o[0] + 1.5f, base - 3f); pth.lineTo(o[0] + 3.5f, base - 6f); pth.lineTo(o[0] + 4f, base - 3f) }
                    else { pth.moveTo(o[0] + 1.5f, base - 1f); pth.lineTo(o[0] + 3.5f, base + 2f); pth.lineTo(o[0] + 4f, base - 1f) }
                    pth.close(); fill(0xFF795548.toInt()); cv.drawPath(pth, p)
                    pth.reset(); pth.moveTo(o[0], base - 2.6f); pth.lineTo(o[0] - 2f, base - 2f); pth.lineTo(o[0], base - 1.4f); pth.close()
                    fill(0xFFFFA000.toInt()); cv.drawPath(pth, p)
                    circle(cv, o[0] + 1.2f, base - 2.5f, 0.45f, Color.WHITE)
                }
                2 -> { cactus(cv, o[0], base, 4f, o[3]); cactus(cv, o[0] + 5f, base, 4f, o[3] * 0.85f) }
                else -> cactus(cv, o[0], base, o[2], o[3])
            }
        }

        // динозавр
        val ducking = duckT > 0 && y <= 0.01f
        val base = gy() - y
        val col = 0xFF37474F.toInt()
        if (ducking) {
            rrect(cv, dx, base - 4.5f, dx + 7f, base - 0.8f, 1.2f, col)
            rrect(cv, dx + 5f, base - 5f, dx + 10f, base - 2f, 1.2f, col)
            circle(cv, dx + 8.5f, base - 4f, 0.6f, Color.WHITE)
            rrect(cv, dx - 2f, base - 3.4f, dx + 1f, base - 2.4f, 0.4f, col)
        } else {
            rrect(cv, dx, base - 6.5f, dx + 5f, base - 2.5f, 1.3f, col)          // тело
            rrect(cv, dx + 2.5f, base - 8.5f, dx + 7.5f, base - 5f, 1.3f, col)   // голова
            circle(cv, dx + 6f, base - 7.4f, 0.6f, Color.WHITE)
            rrect(cv, dx - 2.2f, base - 5.8f, dx + 0.6f, base - 4.6f, 0.5f, col) // хвост
            val a = (t / 3) % 2 == 0 || y > 0f
            rrect(cv, dx + 0.8f, base - 2.8f, dx + 2.2f, base - (if (a) 0f else 1.2f), 0.4f, col)
            rrect(cv, dx + 3f, base - 2.8f, dx + 4.4f, base - (if (a) 1.2f else 0f), 0.4f, col)
        }
    }
}
