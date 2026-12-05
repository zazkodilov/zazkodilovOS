package com.zazkodilov.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import android.view.MotionEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HubScreen(ctx: Context, private val nav: Nav) : Screen(ctx) {
    private class App(val label: String, val pkgs: List<String>, val kind: String)

    private val apps = listOf(
        App("ИИ", emptyList(), "ai"),
        App("Игры", emptyList(), "games"),
        App("Telegram", listOf("org.telegram.messenger"), "ext"),
        App("MAX", listOf("ru.oneme.app"), "ext"),
        App("Камера", emptyList(), "camera"),
        App("Галерея", listOf("com.miui.gallery", "com.google.android.apps.photos", "com.android.gallery3d"), "gallery"),
        App("Chrome", listOf("com.android.chrome"), "ext"),
        App("YouTube", listOf("com.google.android.youtube"), "ext"),
        App("Happ", listOf("su.happ.proxyutility"), "ext"),
        App("Настройки", emptyList(), "settings")
    )

    private val cols = 3
    private val rowsPerPage = 2
    private val perPage = cols * rowsPerPage

    private val icons = arrayOfNulls<Drawable>(apps.size)
    private var sel = 0
    private val wall = Prefs.wall(ctx)

    private val bg = Paint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clock = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hi = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dots = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val hiRect = RectF()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    private var lastTop = 0f
    private var lastCellW = 1f
    private var lastCellH = 1f
    private var downX = 0f
    private var downY = 0f

    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 20000)
        }
    }

    init {
        for (i in apps.indices) icons[i] = loadIcon(apps[i])
        label.color = Color.WHITE
        label.textAlign = Paint.Align.CENTER
        label.setShadowLayer(3f, 0f, 1f, Color.argb(120, 0, 0, 0))
        clock.color = Color.WHITE
        clock.textAlign = Paint.Align.CENTER
        clock.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        hi.color = Color.argb(60, 255, 255, 255)
    }

    private fun loadIcon(a: App): Drawable? {
        val pm = context.packageManager
        try {
            if (a.kind == "camera") {
                val ri = pm.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)
                return ri?.loadIcon(pm)
            }
            for (pkg in a.pkgs) {
                try {
                    return pm.getApplicationIcon(pkg)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        return null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postDelayed(tick, 20000)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(tick)
    }

    // ---- кнопки ----
    override fun onClick(c: Char, dbl: Boolean) {
        if (c == 'D') {
            sel = (sel + 1) % apps.size
            invalidate()
        } else if (dbl) {
            nav.calc()
        } else {
            sel = (sel - 1 + apps.size) % apps.size
            invalidate()
        }
    }

    override fun onLong(c: Char) {
        if (c == 'U') launch(sel)
    }

    private fun launch(i: Int) {
        val a = apps[i]
        try {
            when (a.kind) {
                "ai" -> nav.stub("ИИ")
                "games" -> nav.stub("Игры")
                "settings" -> nav.settings()
                "camera" -> {
                    val cam = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    cam.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(cam)
                }
                else -> {
                    var intent: Intent? = null
                    for (pkg in a.pkgs) {
                        intent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (intent != null) break
                    }
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                }
            }
        } catch (e: Exception) {
        }
    }

    // ---- касание ----
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
            }
            MotionEvent.ACTION_UP -> {
                val mx = e.x - downX
                val my = e.y - downY
                val pages = (apps.size + perPage - 1) / perPage
                val page = sel / perPage
                if (abs(mx) > width * 0.12f && abs(mx) > abs(my)) {
                    val np = if (mx < 0) minOf(page + 1, pages - 1) else maxOf(page - 1, 0)
                    sel = np * perPage
                    invalidate()
                } else {
                    val col = (e.x / lastCellW).toInt()
                    val row = ((e.y - lastTop) / lastCellH).toInt()
                    if (e.y >= lastTop && col in 0 until cols && row in 0 until rowsPerPage) {
                        val i = page * perPage + row * cols + col
                        if (i < apps.size) {
                            sel = i
                            invalidate()
                            launch(i)
                        }
                    }
                }
            }
        }
        return true
    }

    // ---- рисование ----
    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        bg.shader = Wallpapers.shader(wall, w, h)
        c.drawRect(0f, 0f, w, h, bg)

        clock.textSize = h * 0.07f
        c.drawText(timeFmt.format(Date()), w / 2f, h * 0.085f, clock)

        val pages = (apps.size + perPage - 1) / perPage
        val page = sel / perPage
        val top = h * 0.13f
        val bottom = h * 0.07f
        val cellW = w / cols
        val cellH = (h - top - bottom) / rowsPerPage
        lastTop = top
        lastCellW = cellW
        lastCellH = cellH
        val icon = minOf(cellW * 0.56f, cellH * 0.58f)
        label.textSize = maxOf(icon * 0.2f, h * 0.045f)

        for (k in 0 until perPage) {
            val i = page * perPage + k
            if (i >= apps.size) break
            val cx = (k % cols) * cellW + cellW / 2f
            val cy = top + (k / cols) * cellH + cellH / 2f
            if (i == sel) {
                hiRect.set(cx - cellW * 0.46f, cy - cellH * 0.47f, cx + cellW * 0.46f, cy + cellH * 0.47f)
                c.drawRoundRect(hiRect, icon * 0.25f, icon * 0.25f, hi)
            }
            rect.set(cx - icon / 2f, cy - icon / 2f - cellH * 0.08f, cx + icon / 2f, cy + icon / 2f - cellH * 0.08f)
            drawIcon(c, i, rect)
            c.drawText(apps[i].label, cx, rect.bottom + label.textSize * 1.25f, label)
        }

        if (pages > 1) {
            val r = h * 0.014f
            val startX = w / 2f - (pages - 1) * r * 2.5f
            for (pg in 0 until pages) {
                dots.color = if (pg == page) Color.WHITE else Color.argb(100, 255, 255, 255)
                c.drawCircle(startX + pg * r * 5f, h - bottom / 2f, r, dots)
            }
        }
    }

    private fun drawIcon(c: Canvas, i: Int, r: RectF) {
        val rad = r.width() * 0.225f
        path.reset()
        path.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save()
        c.clipPath(path)
        val d = icons[i]
        if (d != null) {
            fill.shader = null
            fill.color = Color.rgb(237, 237, 240)
            c.drawRect(r, fill)
            d.setBounds(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
            d.draw(c)
        } else {
            drawBuiltin(c, apps[i], r)
        }
        c.restore()
    }

    private fun drawBuiltin(c: Canvas, a: App, r: RectF) {
        val c1: Int
        val c2: Int
        when (a.kind) {
            "ai" -> { c1 = Color.rgb(88, 86, 214); c2 = Color.rgb(40, 40, 120) }
            "games" -> { c1 = Color.rgb(76, 217, 100); c2 = Color.rgb(20, 130, 70) }
            "settings" -> { c1 = Color.rgb(160, 160, 168); c2 = Color.rgb(90, 90, 98) }
            else -> {
                val hue = (abs(a.label.hashCode()) % 360).toFloat()
                c1 = Color.HSVToColor(floatArrayOf(hue, 0.5f, 0.9f))
                c2 = Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.6f))
            }
        }
        fill.shader = LinearGradient(r.left, r.top, r.right, r.bottom, c1, c2, Shader.TileMode.CLAMP)
        c.drawRect(r, fill)
        fill.shader = null

        val cx = r.centerX()
        val cy = r.centerY()
        val s = r.width()
        glyph.color = Color.WHITE
        glyph.textAlign = Paint.Align.CENTER
        when (a.kind) {
            "ai" -> {
                glyph.typeface = Typeface.DEFAULT_BOLD
                glyph.textSize = s * 0.42f
                c.drawText("AI", cx, cy + s * 0.15f, glyph)
            }
            "games" -> {
                c.drawRoundRect(cx - s * 0.28f, cy - s * 0.09f, cx + s * 0.28f, cy + s * 0.09f, s * 0.04f, s * 0.04f, glyph)
                c.drawRoundRect(cx - s * 0.09f, cy - s * 0.28f, cx + s * 0.09f, cy + s * 0.28f, s * 0.04f, s * 0.04f, glyph)
            }
            "settings" -> {
                val rr = s * 0.24f
                for (k in 0 until 8) {
                    c.save()
                    c.rotate(k * 45f, cx, cy)
                    c.drawRect(cx - s * 0.05f, cy - rr - s * 0.08f, cx + s * 0.05f, cy - rr + s * 0.04f, glyph)
                    c.restore()
                }
                c.drawCircle(cx, cy, rr, glyph)
                glyph.color = c2
                c.drawCircle(cx, cy, rr * 0.45f, glyph)
            }
            else -> {
                glyph.typeface = Typeface.DEFAULT_BOLD
                glyph.textSize = s * 0.5f
                c.drawText(a.label.take(1), cx, cy + s * 0.18f, glyph)
            }
        }
    }
}
