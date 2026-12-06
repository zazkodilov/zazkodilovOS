package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.min

/**
 * Иконка хаба: «сквиркл» с градиентом, мягкой тенью и бликом.
 * Если передан drawable установленного приложения — рисуем его, иначе векторный глиф по [kind].
 */
class IconView(c: Context, private val kind: String, private val app: Drawable?) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()

    private val top: Int
    private val bot: Int

    init {
        val pair = when (kind) {
            "camera" -> 0xFF90A4AE.toInt() to 0xFF37474F.toInt()
            "settings" -> 0xFFB0BEC5.toInt() to 0xFF546E7A.toInt()
            "gallery" -> 0xFFBA68C8.toInt() to 0xFF5E35B1.toInt()
            "ai" -> 0xFF4FC3F7.toInt() to 0xFF283593.toInt()
            "games" -> 0xFFFF8A65.toInt() to 0xFFC62828.toInt()
            "max" -> 0xFF8E6BFF.toInt() to 0xFF2979FF.toInt()
            "telegram" -> 0xFF5BC8F5.toInt() to 0xFF0288D1.toInt()
            "chrome" -> 0xFFFFFFFF.toInt() to 0xFFE3E7EA.toInt()
            "youtube" -> 0xFFFFFFFF.toInt() to 0xFFECECEC.toInt()
            "tiktok" -> 0xFF2E2E2E.toInt() to 0xFF000000.toInt()
            else -> 0xFF78909C.toInt() to 0xFF37474F.toInt()
        }
        top = pair.first; bot = pair.second
    }

    private val bodyShader = LinearGradient(0f, 3f, 0f, 95f, top, bot, Shader.TileMode.CLAMP)
    private val appShader = LinearGradient(0f, 3f, 0f, 95f, 0xFF3A3A48.toInt(), 0xFF1E1E28.toInt(), Shader.TileMode.CLAMP)
    private val glossShader = LinearGradient(0f, 3f, 0f, 52f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)

    private fun fill(col: Int) { p.style = Paint.Style.FILL; p.shader = null; p.color = col }
    private fun rr(l: Float, t: Float, rt: Float, b: Float, rad: Float, cv: Canvas) {
        r.set(l, t, rt, b); cv.drawRoundRect(r, rad, rad, p)
    }

    override fun onDraw(cv: Canvas) {
        val s = min(width, height) / 100f
        if (s <= 0f) return
        cv.save()
        cv.scale(s, s)

        // тень
        fill(0x40000000)
        rr(6f, 9f, 94f, 98f, 24f, cv)

        // тело иконки
        cv.save()
        path.reset(); r.set(4f, 3f, 96f, 95f); path.addRoundRect(r, 24f, 24f, Path.Direction.CW)
        cv.clipPath(path)

        if (app != null) {
            p.style = Paint.Style.FILL; p.shader = appShader; cv.drawRect(4f, 3f, 96f, 95f, p); p.shader = null
            app.setBounds(4, 3, 96, 95)
            app.draw(cv)
        } else {
            p.style = Paint.Style.FILL; p.shader = bodyShader; cv.drawRect(4f, 3f, 96f, 95f, p); p.shader = null
            glyph(cv)
        }

        // блик
        p.style = Paint.Style.FILL; p.shader = glossShader; cv.drawRect(4f, 3f, 96f, 52f, p); p.shader = null
        cv.restore()

        // тонкая обводка
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f; p.color = 0x40FFFFFF
        r.set(4f, 3f, 96f, 95f); cv.drawRoundRect(r, 24f, 24f, p)
        p.style = Paint.Style.FILL
        cv.restore()
    }

    private fun spark(cv: Canvas, cx: Float, cy: Float, rad: Float) {
        path.reset()
        path.moveTo(cx, cy - rad)
        path.quadTo(cx, cy, cx + rad, cy)
        path.quadTo(cx, cy, cx, cy + rad)
        path.quadTo(cx, cy, cx - rad, cy)
        path.quadTo(cx, cy, cx, cy - rad)
        path.close()
        cv.drawPath(path, p)
    }

    private fun note(cv: Canvas, dx: Float, dy: Float, col: Int) {
        fill(col)
        cv.drawCircle(41f + dx, 68f + dy, 11f, p)
        rr(49f + dx, 24f + dy, 57f + dx, 68f + dy, 3f, cv)
        path.reset()
        path.moveTo(57f + dx, 24f + dy)
        path.quadTo(59f + dx, 40f + dy, 76f + dx, 42f + dy)
        path.lineTo(76f + dx, 52f + dy)
        path.quadTo(62f + dx, 51f + dy, 57f + dx, 38f + dy)
        path.close()
        cv.drawPath(path, p)
    }

    private fun glyph(cv: Canvas) {
        when (kind) {
            "camera" -> {
                fill(Color.WHITE)
                rr(20f, 34f, 80f, 72f, 9f, cv)
                rr(35f, 26f, 59f, 38f, 4f, cv)
                fill(bot); cv.drawCircle(50f, 53f, 15f, p)
                fill(Color.WHITE); cv.drawCircle(50f, 53f, 11f, p)
                fill(0xFF455A64.toInt()); cv.drawCircle(50f, 53f, 7.5f, p)
                fill(0xFF90CAF9.toInt()); cv.drawCircle(47.5f, 50.5f, 2f, p)
                fill(bot); cv.drawCircle(71f, 42f, 2.6f, p)
            }
            "settings" -> {
                fill(Color.WHITE)
                for (i in 0 until 8) {
                    cv.save(); cv.rotate(i * 45f, 50f, 50f)
                    rr(44.5f, 19f, 55.5f, 34f, 3f, cv)
                    cv.restore()
                }
                cv.drawCircle(50f, 50f, 24f, p)
                fill(bot); cv.drawCircle(50f, 50f, 10.5f, p)
            }
            "gallery" -> {
                fill(Color.WHITE); rr(19f, 23f, 81f, 77f, 8f, cv)
                fill(0xFF81D4FA.toInt()); rr(24f, 28f, 76f, 72f, 5f, cv)
                fill(0xFFFFEB3B.toInt()); cv.drawCircle(62f, 40f, 5.5f, p)
                path.reset()
                path.moveTo(24f, 72f); path.lineTo(24f, 66f); path.lineTo(40f, 47f)
                path.lineTo(52f, 62f); path.lineTo(61f, 53f); path.lineTo(76f, 68f); path.lineTo(76f, 72f); path.close()
                fill(0xFF2E7D32.toInt()); cv.drawPath(path, p)
            }
            "ai" -> {
                fill(Color.WHITE)
                spark(cv, 44f, 56f, 27f)
                spark(cv, 73f, 28f, 12f)
                spark(cv, 76f, 70f, 7f)
            }
            "games" -> {
                fill(Color.WHITE)
                rr(14f, 36f, 86f, 70f, 16f, cv)
                rr(24f, 29f, 38f, 37f, 3f, cv)
                rr(62f, 29f, 76f, 37f, 3f, cv)
                fill(bot)
                rr(26f, 49f, 44f, 55f, 2f, cv)
                rr(32f, 43f, 38f, 61f, 2f, cv)
                cv.drawCircle(65f, 56f, 4f, p)
                cv.drawCircle(74f, 48f, 4f, p)
            }
            "max" -> {
                fill(Color.WHITE)
                rr(18f, 23f, 82f, 68f, 18f, cv)
                path.reset(); path.moveTo(30f, 64f); path.lineTo(25f, 81f); path.lineTo(48f, 68f); path.close()
                cv.drawPath(path, p)
                fill(0xFF5B4BFF.toInt())
                p.textSize = 17f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
                cv.drawText("MAX", 50f, 52f, p)
                p.textAlign = Paint.Align.LEFT; p.isFakeBoldText = false
            }
            "telegram" -> {
                fill(Color.WHITE)
                path.reset()
                path.moveTo(19f, 49f); path.lineTo(81f, 24f); path.lineTo(68f, 77f)
                path.lineTo(49f, 63f); path.lineTo(40f, 73f); path.lineTo(38f, 58f); path.close()
                cv.drawPath(path, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = 0x5501579B
                cv.drawLine(38f, 58f, 72f, 33f, p)
                p.style = Paint.Style.FILL
            }
            "chrome" -> {
                r.set(21f, 21f, 79f, 79f)
                fill(0xFFEA4335.toInt()); cv.drawArc(r, 210f, 120f, true, p)
                fill(0xFFFBBC05.toInt()); cv.drawArc(r, 330f, 120f, true, p)
                fill(0xFF34A853.toInt()); cv.drawArc(r, 90f, 120f, true, p)
                fill(Color.WHITE); cv.drawCircle(50f, 50f, 15f, p)
                fill(0xFF4285F4.toInt()); cv.drawCircle(50f, 50f, 11.5f, p)
            }
            "tiktok" -> {
                note(cv, -2.2f, -1.6f, 0xFF25F4EE.toInt())
                note(cv, 2.2f, 1.6f, 0xFFFE2C55.toInt())
                note(cv, 0f, 0f, Color.WHITE)
            }
            "youtube" -> {
                fill(0xFFFF0000.toInt()); rr(15f, 29f, 85f, 71f, 15f, cv)
                fill(Color.WHITE)
                path.reset(); path.moveTo(43f, 40f); path.lineTo(43f, 60f); path.lineTo(61f, 50f); path.close()
                cv.drawPath(path, p)
            }
            else -> {
                fill(Color.WHITE)
                p.textSize = 46f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
                cv.drawText(kind.take(1).uppercase(), 50f, 66f, p)
                p.textAlign = Paint.Align.LEFT; p.isFakeBoldText = false
            }
        }
    }
}
