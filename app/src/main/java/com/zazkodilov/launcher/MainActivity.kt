package com.zazkodilov.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.util.TypedValue
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.util.Base64
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.random.Random

class MainActivity : Activity() {
    private enum class Mode { BOOT, CALC, HUB, PIN, ADMIN, AIMENU, AI, GAMES, SETTINGS, ABOUT, SLOTS, FLAP, SNAKE, ARK, SPACE, DINO }

    private class Item(val title: String, val sub: String? = null, val act: () -> Unit)
    private class Tile(val name: String, val pkg: String, val kind: String, val act: () -> Unit)

    private val h = Handler(Looper.getMainLooper())
    private var mode = Mode.BOOT
    private lateinit var content: FrameLayout
    private lateinit var md3: Md3

    // калькулятор
    private var expr = ""
    private var answer = ""
    private var showAns = false
    private var combo = ""
    private var comboTime = 0L
    private var lastVolUp = 0L
    private var longFired = false

    // PIN
    private var pin = ""
    private var digit = 0
    private var fails = 0
    private var lockUntil = 0L
    private var pinChange = false

    // навигация
    private var sel = 0
    private var menuSel = 0
    private var aiSel = 0
    private var hubActions: List<() -> Unit> = emptyList()
    private var menu: List<Item> = emptyList()
    private var game: GameView? = null
    private var battView: TextView? = null

    // настройки
    private var pinCode = "1234"
    private var geminiKey = ""
    private var geminiModel = DEFAULT_MODEL
    private var aiPrompt = DEFAULT_PROMPT
    private var nightMode = true

    // ИИ и камера
    private var aiOut: TextView? = null
    private var aiText = ""
    private var cam: InstantCamera? = null

    // поиск TikTok
    private var tiktokCache: String? = null
    private var tiktokQuickAt = 0L
    private var tiktokDeepAt = 0L
    private var tiktokDeepRunning = false

    private val AI_MODELS = listOf(
        "ChatGPT" to "Ты ChatGPT от OpenAI. Отвечай кратко.",
        "Claude" to "Ты Claude от Anthropic. Отвечай кратко.",
        "Gemini" to "Ты Gemini от Google. Отвечай кратко.",
        "DeepSeek" to "Ты DeepSeek. Отвечай кратко.",
        "Qwen" to "Ты Qwen от Alibaba. Отвечай кратко."
    )

    private val idleRun = Runnable { if (mode == Mode.HUB) show(Mode.CALC) }
    private val battRun = object : Runnable {
        override fun run() {
            battView?.let { updateBatt(it) }
            if (mode == Mode.HUB) h.postDelayed(this, 20000)
        }
    }
    private val pinTick = object : Runnable {
        override fun run() {
            if (mode != Mode.PIN) return
            show(Mode.PIN, false)
            if (locked()) h.postDelayed(this, 1000)
        }
    }

    private val prefs get() = getSharedPreferences("z", MODE_PRIVATE)

    companion object {
        const val DEFAULT_PROMPT = "Реши все по порядку, без воды, как можно короче и только ответы"
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        // прежние значения по умолчанию — при обновлении заменяем на актуальную модель
        val OLD_MODELS = setOf("gemini-2.0-flash-lite", "gemini-2.0-flash", "gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-2.5")
        val TIKTOK_PKGS = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")
        const val REQ_VOICE = 7
        const val REQ_PHOTO_SYSTEM = 8
        const val REQ_CAM_PERM = 9
        const val REQ_PICK = 10
    }

    // ================= жизненный цикл =================
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        md3 = Md3(this)
        pinCode = prefs.getString("pin", "1234") ?: "1234"
        geminiKey = prefs.getString("gemini_key", "") ?: ""
        var gm = prefs.getString("gemini_model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        if (gm in OLD_MODELS) { gm = DEFAULT_MODEL; prefs.edit().putString("gemini_model", gm).apply() }
        geminiModel = gm
        aiPrompt = prefs.getString("ai_prompt", DEFAULT_PROMPT) ?: DEFAULT_PROMPT
        nightMode = prefs.getBoolean("night", true)

        // Рабочая зона: ровно 55 мм от верхнего края (в физических миллиметрах, не в пикселях).
        // Всё ниже — глухой чёрный фон без интерактивных элементов.
        val main = FrameLayout(this)
        main.setBackgroundColor(Color.BLACK)
        content = FrameLayout(this)
        main.addView(content, FrameLayout.LayoutParams(-1, workAreaPx(), Gravity.TOP))
        setContentView(main)
        hideBars()
        applyNightMode()

        show(Mode.BOOT)
        h.postDelayed({ if (mode == Mode.BOOT) show(Mode.CALC) }, 3000)
    }

    override fun onResume() {
        super.onResume()
        md3 = Md3(this)
        tiktokQuickAt = 0L
        hideBars(); applyNightMode()
        if (mode == Mode.AI) openCamQuiet()
    }

    override fun onPause() {
        cam?.close()
        super.onPause()
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        val g = prefs.getString("go", null)
        prefs.edit().remove("go").apply()
        if (g == "hub") show(Mode.HUB)
        else if (g == "calc" || i.hasCategory(Intent.CATEGORY_HOME)) show(Mode.CALC)
    }

    private fun applyNightMode() {
        val lp = window.attributes
        lp.screenBrightness = if (nightMode) 0.15f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hideBars() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (mode == Mode.HUB) { h.removeCallbacks(idleRun); h.postDelayed(idleRun, 30000) }
        return super.dispatchTouchEvent(ev)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {}

    // ================= кнопки громкости =================
    // Короткое нажатие срабатывает при отпускании, удержание (>0,5 с) — отдельное действие.
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean {
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (e.repeatCount == 0) longFired = false
            else if (e.repeatCount == 1 && !longFired) { longFired = true; onVolLong(k == KeyEvent.KEYCODE_VOLUME_UP) }
            return true
        }
        return super.onKeyDown(k, e)
    }

    override fun onKeyUp(k: Int, e: KeyEvent): Boolean {
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (!longFired) { if (k == KeyEvent.KEYCODE_VOLUME_UP) onVolUp() else onVolDown() }
            longFired = false
            return true
        }
        return super.onKeyUp(k, e)
    }

    private fun isGame() = mode.ordinal >= Mode.SLOTS.ordinal
    private fun isMenu() = mode == Mode.ADMIN || mode == Mode.SETTINGS || mode == Mode.GAMES || mode == Mode.AIMENU
    private fun locked() = System.currentTimeMillis() < lockUntil

    private fun comboPush(ch: Char): String {
        val now = System.currentTimeMillis()
        if (now - comboTime > 2500) combo = ""
        comboTime = now
        combo = (combo + ch).takeLast(6)
        return combo
    }

    private fun onVolUp() {
        if (isGame()) { game?.onKey(true); return }
        val now = System.currentTimeMillis()
        when {
            mode == Mode.CALC -> {
                val dbl = now - lastVolUp < 400
                lastVolUp = now
                val cmb = comboPush('U')
                when {
                    cmb.endsWith("DDUU") -> { combo = ""; startPin(false) }
                    dbl -> { combo = ""; lastVolUp = 0; show(Mode.HUB) }
                    cmb == "DDU" -> {}
                    else -> { newExample(); show(Mode.CALC, false) }
                }
            }
            mode == Mode.HUB -> { sel = (sel + 1) % max(1, hubActions.size); show(Mode.HUB, false) }
            mode == Mode.PIN -> if (!locked()) { digit = (digit + 1) % 10; show(Mode.PIN, false) }
            isMenu() -> { menuSel = (menuSel + 1) % max(1, menu.size); show(mode, false) }
            mode == Mode.AI -> takePhoto()
        }
    }

    private fun onVolDown() {
        if (isGame()) { game?.onKey(false); return }
        when {
            mode == Mode.CALC -> {
                val cmb = comboPush('D')
                if (cmb.endsWith("DD")) { showAns = true; show(Mode.CALC, false) }
            }
            mode == Mode.HUB -> { sel = (sel + hubActions.size - 1) % max(1, hubActions.size); show(Mode.HUB, false) }
            mode == Mode.PIN -> if (!locked()) pinConfirm()
            isMenu() -> { menuSel = (menuSel + menu.size - 1) % max(1, menu.size); show(mode, false) }
            mode == Mode.AI -> askVoice()
        }
    }

    private fun onVolLong(up: Boolean) {
        if (up) {   // экстренный выход в калькулятор откуда угодно
            if (mode != Mode.CALC && mode != Mode.BOOT) show(Mode.CALC)
            return
        }
        when {
            mode == Mode.HUB -> hubActions.getOrNull(sel)?.invoke()
            isMenu() -> menu.getOrNull(menuSel)?.let { it.act() }
        }
    }

    // ================= калькулятор =================
    private fun newExample() {
        val a = Random.nextInt(11, 100)
        val b = Random.nextInt(11, 100)
        val x = BigDecimal(a).movePointLeft(2)
        val y = BigDecimal(b).movePointLeft(2)
        fun fmt(v: BigDecimal) = v.stripTrailingZeros().toPlainString().replace('.', ',')
        if (Random.nextBoolean()) {
            expr = fmt(x) + "×" + fmt(y)
            answer = fmt(x.multiply(y))
        } else {
            expr = fmt(x) + "÷" + fmt(y)
            answer = fmt(x.divide(y, 4, RoundingMode.HALF_UP))
        }
        showAns = false
    }

    private fun calcView(): View {
        if (expr.isEmpty()) newExample()
        val f = FrameLayout(this)
        f.setBackgroundColor(Color.BLACK)
        val lcd = LcdView(this)
        lcd.text = if (showAns) answer else expr
        f.addView(lcd, FrameLayout.LayoutParams(-1, dp(110), Gravity.CENTER))
        return f
    }

    // ================= PIN =================
    private fun startPin(change: Boolean) {
        pinChange = change; pin = ""; digit = 0
        show(Mode.PIN)
    }

    private fun pinConfirm() {
        pin += digit.toString(); digit = 0
        val need = if (pinChange) 4 else pinCode.length
        if (pin.length < need) { show(Mode.PIN, false); return }
        if (pinChange) {
            pinCode = pin; prefs.edit().putString("pin", pin).apply()
            toast("PIN изменён"); show(Mode.ADMIN)
        } else if (pin == pinCode) {
            fails = 0; show(Mode.ADMIN)
        } else {
            fails++; pin = ""
            vibrate()
            if (fails >= 3) { lockUntil = System.currentTimeMillis() + 30000; fails = 0 }
            show(Mode.PIN, false)
        }
    }

    private fun pinView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(md3.surface)
        col.gravity = Gravity.CENTER_HORIZONTAL
        val need = if (pinChange) 4 else pinCode.length
        val dots = StringBuilder()
        for (i in 0 until need) dots.append(if (i < pin.length) "●" else "○").append(' ')
        col.addView(label(if (pinChange) "Новый PIN" else "PIN-код", 18f, md3.onSurfaceVariant, Gravity.CENTER).apply {
            typeface = medium(); setPadding(0, dp(44), 0, dp(8))
        })
        col.addView(label(dots.toString().trim(), 28f, md3.primary, Gravity.CENTER).apply { setPadding(0, 0, 0, dp(16)) })
        if (locked()) {
            val sec = ((lockUntil - System.currentTimeMillis()) / 1000 + 1).toInt()
            col.addView(label("Заблокировано: $sec с", 16f, md3.error, Gravity.CENTER))
        } else {
            col.addView(label("$digit", 64f, md3.onSurface, Gravity.CENTER).apply { typeface = medium() })
            col.addView(label("Vol+ — следующая цифра\nVol- — подтвердить цифру", 12f, md3.onSurfaceVariant, Gravity.CENTER).apply { setPadding(0, dp(16), 0, 0) })
            if (fails > 0) col.addView(label("Неверно. Попыток: ${3 - fails}", 13f, md3.error, Gravity.CENTER).apply { setPadding(0, dp(10), 0, 0) })
        }
        return col
    }

    // ================= экраны =================
    private fun show(m: Mode, fade: Boolean = true) {
        if (m != mode) menuSel = if (m == Mode.AIMENU) aiSel else 0
        mode = m
        game = null
        if (m != Mode.AI) cam?.close()
        h.removeCallbacks(idleRun); h.removeCallbacks(battRun); h.removeCallbacks(pinTick)
        content.removeAllViews()
        if (fade) { content.alpha = 0f; content.animate().alpha(1f).setDuration(180).start() }

        when (m) {
            Mode.BOOT -> content.addView(bootView())
            Mode.CALC -> content.addView(calcView())
            Mode.HUB -> {
                content.addView(hubView())
                h.postDelayed(idleRun, 30000)
                h.postDelayed(battRun, 20000)
            }
            Mode.PIN -> {
                content.addView(pinView())
                if (locked()) h.postDelayed(pinTick, 1000)
            }
            Mode.ADMIN -> { menu = adminItems(); content.addView(menuView("ADMIN", menu)) }
            Mode.SETTINGS -> { menu = settingsItems(); content.addView(menuView("Настройки", menu)) }
            Mode.GAMES -> { menu = gameItems(); content.addView(menuView("Игры", menu)) }
            Mode.AIMENU -> { menu = aiItems(); content.addView(menuView("Выбери модель", menu)) }
            Mode.AI -> { content.addView(aiView()); openCamQuiet() }
            Mode.ABOUT -> content.addView(aboutView())
            Mode.SLOTS -> startGame(SlotsView(this))
            Mode.FLAP -> startGame(FlapView(this))
            Mode.SNAKE -> startGame(SnakeView(this))
            Mode.ARK -> startGame(ArkView(this))
            Mode.SPACE -> startGame(SpaceView(this))
            Mode.DINO -> startGame(DinoView(this))
        }
    }

    private fun startGame(g: GameView) {
        g.onExit = { show(Mode.GAMES) }
        game = g
        content.addView(g, FrameLayout.LayoutParams(-1, -1))
    }

    private fun bootView(): View {
        val f = FrameLayout(this)
        f.setBackgroundColor(Color.BLACK)
        val text = label("zazkodilovOS", 32f, Color.WHITE, Gravity.CENTER)
        text.typeface = Typeface.DEFAULT_BOLD
        f.addView(text, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        f.setOnClickListener { if (mode == Mode.BOOT) show(Mode.CALC) }

        val sp = SpannableString("zazkodilovOS")
        text.text = sp
        var i = 0
        val run = object : Runnable {
            override fun run() {
                if (mode != Mode.BOOT) return
                if (i < 10) {
                    sp.setSpan(ForegroundColorSpan(0xFFFF0000.toInt()), i, i + 1, 0)
                    text.text = sp; i++
                    h.postDelayed(this, 200)
                } else {
                    var blink = 0
                    val blinkRun = object : Runnable {
                        override fun run() {
                            if (mode != Mode.BOOT || blink >= 6) return
                            val color = if (blink % 2 == 0) 0xFFFF0000.toInt() else Color.WHITE
                            sp.setSpan(ForegroundColorSpan(color), 10, 12, 0)
                            text.text = sp; blink++
                            h.postDelayed(this, 150)
                        }
                    }
                    h.post(blinkRun)
                }
            }
        }
        h.post(run)
        return f
    }

    // ================= хаб =================
    private fun hubView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(6), 0, dp(8))

        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(14), dp(4), dp(14), dp(6))
        val name = SpannableString("zazkodilovOS")
        name.setSpan(ForegroundColorSpan(0xFFFF5252.toInt()), 10, 12, 0)
        val left = label("", 11f, 0xCCFFFFFF.toInt(), Gravity.START or Gravity.CENTER_VERTICAL)
        left.text = name
        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"; clock.format12Hour = "HH:mm"
        clock.textSize = 22f; clock.setTextColor(Color.WHITE); clock.gravity = Gravity.CENTER
        clock.typeface = medium()
        val battWrap = LinearLayout(this)
        battWrap.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val batt = label("", 12f, md3.onSurface, Gravity.CENTER)
        batt.typeface = medium()
        batt.setPadding(dp(10), dp(4), dp(10), dp(4))
        batt.background = shape(Md3.a(md3.surfaceContainerHigh, 0.85f), 14)
        updateBatt(batt); battView = batt
        battWrap.addView(batt)
        bar.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(clock, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(battWrap, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(bar)

        val tt = tiktokPkg()
        val defs = listOf(
            Tile("MAX", "ru.oneme.app", "max") { openApp("MAX", "ru.oneme.app") },
            Tile("Telegram", "org.telegram.messenger", "telegram") { openApp("Telegram", "org.telegram.messenger") },
            Tile("Камера", "", "camera") { openCamera() },
            Tile("Настройки", "", "settings") { show(Mode.SETTINGS) },
            Tile("Галерея", "", "gallery") { openGallery() },
            Tile("ИИ", "", "ai") { show(Mode.AIMENU) },
            Tile("Игры", "", "games") { show(Mode.GAMES) },
            Tile("Chrome", "com.android.chrome", "chrome") { openApp("Chrome", "com.android.chrome") },
            Tile("YouTube", "com.google.android.youtube", "youtube") { openApp("YouTube", "com.google.android.youtube") },
            Tile("TikTok", tt ?: "", "tiktok") {
                val p = tiktokPkg()
                if (p != null) openApp("TikTok", p) else toast("TikTok не найден на устройстве")
            }
        )
        hubActions = defs.map { it.act }
        if (sel >= defs.size) sel = 0

        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        for ((r, chunk) in defs.chunked(3).withIndex()) {
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER
            if (chunk.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, -1, 1f))
            for ((c, d) in chunk.withIndex()) {
                row.addView(tile(d, r * 3 + c == sel), LinearLayout.LayoutParams(0, -1, 1f))
            }
            if (chunk.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, -1, 1f))
            grid.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        col.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return withWall(col)
    }

    private fun tile(d: Tile, selected: Boolean): View {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(4), dp(4), dp(4))
        val drawable: Drawable? = if (d.pkg.isNotEmpty()) appDrawable(d.pkg) else null
        t.addView(IconView(this, d.kind, drawable), LinearLayout.LayoutParams(dp(52), dp(52)))
        val lbl = label(d.name, 11f, Color.WHITE, Gravity.CENTER)
        lbl.setShadowLayer(4f, 0f, 1f, 0xAA000000.toInt())
        lbl.maxLines = 1
        lbl.setPadding(0, dp(4), 0, 0)
        t.addView(lbl)
        if (selected) {
            t.background = shape(Md3.a(md3.secondaryContainer, 0.85f), 24, md3.primary, 2)
            t.scaleX = 1.05f; t.scaleY = 1.05f
        } else {
            t.background = ripple(shape(Color.TRANSPARENT, 24), 24)
        }
        t.setOnClickListener { d.act() }
        return t
    }

    private fun appDrawable(pkg: String): Drawable? = try {
        packageManager.getApplicationIcon(pkg)
    } catch (e: Exception) { null }

    private fun updateBatt(tv: TextView) {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val sc = max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        tv.text = (if (chg) "⚡ " else "") + "${lvl * 100 / sc}%"
    }

    /** Ищет TikTok (в том числе мод) среди установленных приложений: сначала по известным пакетам, потом по имени пакета, потом по названию. */
    @Suppress("DEPRECATION")
    private fun tiktokPkg(): String? {
        val pm = packageManager
        val cached = tiktokCache
        if (cached != null && pm.getLaunchIntentForPackage(cached) != null) return cached
        tiktokCache = null
        for (p in TIKTOK_PKGS) if (pm.getLaunchIntentForPackage(p) != null) { tiktokCache = p; return p }

        val now = System.currentTimeMillis()
        if (now - tiktokQuickAt < 15000) return null
        tiktokQuickAt = now

        val apps = try { pm.getInstalledApplications(0) } catch (e: Exception) { emptyList() }
        for (a in apps) {
            val n = a.packageName.lowercase()
            if (n == packageName) continue
            if ((n.contains("tiktok") || n.contains("musically") || n.contains("trill")) && pm.getLaunchIntentForPackage(a.packageName) != null) {
                tiktokCache = a.packageName
                return a.packageName
            }
        }
        // по названию приложения — дольше, поэтому в фоне
        if (!tiktokDeepRunning && now - tiktokDeepAt > 60000) {
            tiktokDeepRunning = true; tiktokDeepAt = now
            Thread {
                var found: String? = null
                try {
                    for (a in apps) {
                        if (a.packageName == packageName || pm.getLaunchIntentForPackage(a.packageName) == null) continue
                        val l = pm.getApplicationLabel(a).toString().lowercase()
                        if (l.contains("tiktok") || l.contains("tik tok") || l.contains("тикток") || l.contains("тик ток")) { found = a.packageName; break }
                    }
                } catch (e: Exception) { }
                val res = found
                runOnUiThread {
                    tiktokDeepRunning = false
                    if (res != null) { tiktokCache = res; if (mode == Mode.HUB) show(Mode.HUB, false) }
                }
            }.start()
        }
        return null
    }

    // ================= меню (Material You) =================
    private fun menuView(title: String, items: List<Item>): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(md3.surface)
        col.addView(label(title, 28f, md3.onSurface, Gravity.START).apply {
            typeface = medium(); setPadding(dp(24), dp(30), dp(24), dp(14))
        })
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(12), 0, dp(12), dp(14))
        var selView: View? = null
        for ((i, item) in items.withIndex()) {
            val r = row(item, i == menuSel)
            if (i == menuSel) selView = r
            list.addView(r)
        }
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(list)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        selView?.let { v -> sv.post { sv.scrollTo(0, max(0, v.top - dp(120))) } }
        return col
    }

    private fun row(item: Item, selected: Boolean): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(20), dp(14), dp(20), dp(14))
        val bg = if (selected) shape(md3.secondaryContainer, 22, md3.primary, 2) else shape(md3.surfaceContainer, 22)
        l.background = ripple(bg, 22)
        l.addView(label(item.title, 16f, if (selected) md3.onSecondaryContainer else md3.onSurface, Gravity.START).apply {
            if (selected) typeface = medium()
        })
        val sub = item.sub
        if (sub != null) l.addView(label(sub, 12f, md3.onSurfaceVariant, Gravity.START).apply { setPadding(0, dp(2), 0, 0) })
        l.setOnClickListener { item.act() }
        val w = FrameLayout(this)
        w.setPadding(dp(4), dp(3), dp(4), dp(3))
        w.addView(l)
        return w
    }

    private fun adminItems(): List<Item> = listOf(
        Item("Выйти в Android", "Выбрать другой лаунчер по умолчанию") { exitToAndroid() },
        Item("API ключ Gemini", if (geminiKey.isBlank()) "не задан" else "задан ✓") {
            editDialog("API ключ Gemini", geminiKey, false) { geminiKey = it.trim(); prefs.edit().putString("gemini_key", geminiKey).apply(); show(Mode.ADMIN, false) }
        },
        Item("Модель Gemini", geminiModel) {
            editDialog("Модель Gemini", geminiModel, false) {
                geminiModel = it.trim().ifEmpty { DEFAULT_MODEL }
                prefs.edit().putString("gemini_model", geminiModel).apply(); show(Mode.ADMIN, false)
            }
        },
        Item("Промпт для ИИ", aiPrompt.take(60)) {
            editDialog("Промпт для ИИ", aiPrompt, true) { aiPrompt = it; prefs.edit().putString("ai_prompt", aiPrompt).apply(); show(Mode.ADMIN, false) }
        },
        Item("Сменить PIN") { startPin(true) },
        Item("Ночной режим", if (nightMode) "включён (яркость 15%)" else "выключен") { toggleNight(Mode.ADMIN) },
        Item("Перезагрузка", "нужен root") {
            try { Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot")) } catch (e: Exception) { toast("Нужен root") }
        },
        Item("Назад") { show(Mode.CALC) }
    )

    private fun settingsItems(): List<Item> {
        val list = ArrayList<Item>()
        list.add(Item("О zazkodilovOS") { show(Mode.ABOUT) })
        list.add(Item("Обои") { showWallpaperDialog() })
        list.add(Item("Ночной режим", if (nightMode) "включён" else "выключен") { toggleNight(Mode.SETTINGS) })
        val sys = listOf(
            "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "Дисплей" to Settings.ACTION_DISPLAY_SETTINGS, "Звук" to Settings.ACTION_SOUND_SETTINGS,
            "Батарея" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "Приложения" to Settings.ACTION_APPLICATION_SETTINGS
        )
        for ((n, a) in sys) list.add(Item(n) { try { startActivity(Intent(a)) } catch (e: Exception) { toast("Недоступно") } })
        list.add(Item("Назад") { show(Mode.HUB) })
        return list
    }

    private fun gameItems(): List<Item> {
        fun best(key: String): String? = prefs.getInt("best_$key", 0).let { if (it > 0) "Рекорд: $it" else null }
        return listOf(
            Item("🎰  Слоты", best("slots")) { show(Mode.SLOTS) },
            Item("🐦  Птичка", best("flap")) { show(Mode.FLAP) },
            Item("🐍  Змейка", best("snake")) { show(Mode.SNAKE) },
            Item("🧱  Арканоид", best("ark")) { show(Mode.ARK) },
            Item("🚀  Космос", best("space")) { show(Mode.SPACE) },
            Item("🦖  Динозаврик", best("dino")) { show(Mode.DINO) },
            Item("Назад") { show(Mode.HUB) }
        )
    }

    private fun aiItems(): List<Item> {
        val list = ArrayList<Item>()
        for ((i, m) in AI_MODELS.withIndex()) list.add(Item(m.first) { aiSel = i; show(Mode.AI) })
        list.add(Item("Назад") { show(Mode.HUB) })
        return list
    }

    private fun toggleNight(back: Mode) {
        nightMode = !nightMode
        prefs.edit().putBoolean("night", nightMode).apply()
        applyNightMode()
        show(back, false)
    }

    private fun exitToAndroid() {
        try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        catch (e: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (e2: Exception) { toast("Недоступно") } }
    }

    private fun editDialog(title: String, initial: String, multiline: Boolean, onSave: (String) -> Unit) {
        val input = EditText(this)
        input.setText(initial)
        input.setSelection(input.text.length)
        input.inputType = if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ -> onSave(input.text.toString()) }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showWallpaperDialog() {
        val walls = arrayOf("Синий", "Зелёный", "Фиолетовый", "Оранжевый", "Чёрный", "Material You (цвета системы)")
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Обои")
            .setItems(walls) { _, i -> prefs.edit().putInt("wall", i).apply(); show(Mode.SETTINGS, false) }
            .show()
    }

    private fun aboutView(): View {
        val root = FrameLayout(this)
        root.setBackgroundColor(md3.surface)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(30), dp(20), dp(16))

        val sp = SpannableString("zazkodilovOS")
        sp.setSpan(ForegroundColorSpan(md3.onSurface), 0, 10, 0)
        sp.setSpan(ForegroundColorSpan(0xFFFF5252.toInt()), 10, 12, 0)
        val t = label("", 32f, md3.onSurface, Gravity.START)
        t.text = sp
        t.typeface = medium()
        col.addView(t)

        val chip = label("v4.2", 12f, md3.onPrimaryContainer, Gravity.CENTER)
        chip.typeface = medium()
        chip.setPadding(dp(12), dp(4), dp(12), dp(4))
        chip.background = shape(md3.primaryContainer, 12)
        col.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })

        val card = infoCard()
        card.text = """
            Имя устройства: ${Build.MODEL}
            Версия Android: ${Build.VERSION.RELEASE}

            История боли:
            • 3к рублей на расходники
            • Корпус пережил войну
            • 5 нейросетей мучились
            • Клод слился
            • Лимиты кончились

            Даже это написал не он,
            а его личный ИИ-агент,
            потому что он попросил.
        """.trimIndent()
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(card)
        col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(16); bottomMargin = dp(12) })

        col.addView(mbtn("Назад", 1) { show(Mode.SETTINGS) }, LinearLayout.LayoutParams(-1, -2))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        // собака: небольшая, с краю — и заметна, и не мешает
        val dog = DogView(this)
        dog.alpha = 0.92f
        root.addView(dog, FrameLayout.LayoutParams(dp(78), dp(140), Gravity.BOTTOM or Gravity.END).apply {
            rightMargin = dp(10); bottomMargin = dp(96)
        })
        return root
    }

    private fun infoCard(): TextView {
        val v = label("", 13f, md3.onSurface, Gravity.START)
        v.setPadding(dp(18), dp(16), dp(18), dp(16))
        v.background = shape(md3.surfaceContainer, 24)
        v.setLineSpacing(0f, 1.1f)
        return v
    }

    // ================= ИИ =================
    private fun aiView(): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setBackgroundColor(md3.surface)
        l.setPadding(dp(16), dp(26), dp(16), dp(14))

        l.addView(label(AI_MODELS[aiSel].first, 28f, md3.onSurface, Gravity.START).apply { typeface = medium() })
        l.addView(label("Vol+ — фото  ·  Vol- — голос", 12f, md3.onSurfaceVariant, Gravity.START).apply { setPadding(0, dp(2), 0, dp(12)) })

        val out = label("", 15f, md3.onSurface, Gravity.START)
        out.setPadding(dp(18), dp(16), dp(18), dp(16))
        out.setLineSpacing(0f, 1.1f)
        out.setTextIsSelectable(true)
        aiOut = out
        styleAiOut(out)
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.background = shape(md3.surfaceContainer, 24)
        sv.addView(out)
        l.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        fun lp() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(8), dp(4), 0) }
        val r1 = LinearLayout(this)
        r1.addView(mbtn("📷  Фото", 0) { takePhoto() }, lp())
        r1.addView(mbtn("🎤  Голос", 1) { askVoice() }, lp())
        l.addView(r1)
        val r2 = LinearLayout(this)
        r2.addView(mbtn("🖼  Вложить", 1) { pickPhoto() }, lp())
        r2.addView(mbtn("Назад", 2) { show(Mode.AIMENU) }, lp())
        l.addView(r2)
        return l
    }

    private fun styleAiOut(tv: TextView) {
        if (aiText.isEmpty()) { tv.text = "Ответ появится здесь"; tv.setTextColor(md3.onSurfaceVariant) }
        else { tv.text = aiText; tv.setTextColor(md3.onSurface) }
    }

    private fun setAiText(s: String) {
        aiText = s
        if (mode == Mode.AI) aiOut?.let { styleAiOut(it) }
    }

    private fun openCamQuiet() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val c = cam ?: InstantCamera(this, h).also { cam = it }
        c.open()
    }

    /** Мгновенный снимок без системной камеры. Первый раз попросит разрешение на камеру. */
    private fun takePhoto() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAM_PERM)
            return
        }
        val c = cam ?: InstantCamera(this, h).also { cam = it }
        vibrate(35)
        setAiText("📷 снимаю...")
        c.capture(File(cacheDir, "photo.jpg")) { f ->
            if (f != null) ask(aiPrompt, f)
            else { setAiText(""); toast("Камера не сработала, открываю обычную"); takePhotoSystem() }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAM_PERM) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                toast("Камера разрешена — жми ещё раз")
                if (mode == Mode.AI) openCamQuiet()
            } else toast("Без доступа к камере фото не снять")
        }
    }

    /** Запасной вариант: обычная камера телефона */
    @Suppress("DEPRECATION")
    private fun takePhotoSystem() {
        try {
            val file = File(cacheDir, "photo.jpg")
            if (file.exists()) file.delete()
            val uri = FileProvider.getUriForFile(this, "com.zazkodilov.launcher.fp", file)
            startActivityForResult(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION), REQ_PHOTO_SYSTEM
            )
        } catch (e: Exception) { toast("Камера недоступна") }
    }

    /** Вложить фото из галереи — только касанием кнопки */
    @Suppress("DEPRECATION")
    private fun pickPhoto() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        try {
            startActivityForResult(
                Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_PICK
            )
        } catch (e: Exception) { toast("Не удалось открыть галерею") }
    }

    @Suppress("DEPRECATION")
    private fun askVoice() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        try {
            startActivityForResult(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"), REQ_VOICE
            )
        } catch (e: Exception) { toast("Голосовой ввод недоступен") }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        when (req) {
            REQ_VOICE -> {
                val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
                ask(t, null)
            }
            REQ_PHOTO_SYSTEM -> ask(aiPrompt, File(cacheDir, "photo.jpg"))
            REQ_PICK -> {
                val uri = data?.data ?: return
                ask(aiPrompt, null, uri)
            }
        }
    }

    private fun ask(q: String, photo: File?, uri: Uri? = null) {
        if (geminiKey.isBlank()) { toast("Нет API ключа"); return }
        setAiText("думаю...")
        val persona = AI_MODELS[aiSel].second
        Thread {
            val res = try {
                val src: File? = if (uri != null) copyUri(uri) else photo
                val b64 = if (src != null) encodePhoto(src) else null
                askGemini(q, b64, persona)
            } catch (e: Exception) { "Ошибка: ${e.message ?: e.javaClass.simpleName}" }
            runOnUiThread { setAiText(res) }
        }.start()
    }

    private fun copyUri(uri: Uri): File {
        val out = File(cacheDir, "attach.jpg")
        val ins = contentResolver.openInputStream(uri) ?: throw IllegalStateException("не удалось открыть файл")
        ins.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
        return out
    }

    private fun encodePhoto(file: File): String {
        val path = file.path
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0) throw IllegalStateException("не удалось прочитать фото")
        var sm = 1
        while (max(o.outWidth, o.outHeight) / sm > 1600) sm *= 2
        var bmp: Bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sm })
            ?: throw IllegalStateException("не удалось декодировать фото")
        val rot = try {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (e: Exception) { 0f }
        if (rot != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
        val bo = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, bo)
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
    }

    private fun askGemini(q: String, img: String?, persona: String): String {
        val parts = JSONArray()
        if (img != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", img)))
        parts.put(JSONObject().put("text", q))

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", persona))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))

        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$geminiModel:generateContent").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("x-goog-api-key", geminiKey.trim())
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val stream = if (c.responseCode < 400) c.inputStream else c.errorStream
            val txt = stream?.bufferedReader()?.use { it.readText() } ?: return "Ошибка ${c.responseCode}"
            val r = JSONObject(txt)
            val err = r.optJSONObject("error")
            if (err != null) return err.optString("message", "Ошибка")
            val ps = r.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (ps != null) for (i in 0 until ps.length()) sb.append(ps.optJSONObject(i)?.optString("text", "") ?: "")
            return if (sb.isNotBlank()) sb.toString().trim() else "Пустой ответ (возможно, сработал фильтр)"
        } finally {
            c.disconnect()
        }
    }

    // ================= хелперы =================
    private fun openApp(name: String, pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) startActivity(i) else toast("$name не установлен")
    }

    private fun openCamera() {
        try { startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) } catch (e: Exception) { toast("Нет камеры") }
    }

    private fun openGallery() {
        try { startActivity(Intent(Intent.ACTION_VIEW).setType("image/*")) } catch (e: Exception) { toast("Нет галереи") }
    }

    private fun withWall(v: View): View {
        val f = FrameLayout(this)
        f.addView(WallView(this, prefs.getInt("wall", 5), md3), FrameLayout.LayoutParams(-1, -1))
        f.addView(v, FrameLayout.LayoutParams(-1, -1))
        return f
    }

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long = 80) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    // ---- Material You: фигуры, ripple, кнопки ----
    private fun medium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private fun shape(color: Int, radiusDp: Int, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeDp > 0) setStroke(dp(strokeDp), strokeColor)
        }

    private fun ripple(content: GradientDrawable, radiusDp: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(md3.ripple), content, shape(Color.WHITE, radiusDp))

    /** Кнопка Material 3: 0 = заполненная, 1 = tonal, 2 = контурная */
    private fun mbtn(text: String, kind: Int, f: () -> Unit): View {
        val bg: Int; val fg: Int
        when (kind) {
            0 -> { bg = md3.primary; fg = md3.onPrimary }
            1 -> { bg = md3.secondaryContainer; fg = md3.onSecondaryContainer }
            else -> { bg = Color.TRANSPARENT; fg = md3.primary }
        }
        val v = label(text, 14f, fg, Gravity.CENTER)
        v.typeface = medium()
        v.minHeight = dp(48)
        v.setPadding(dp(16), 0, dp(16), 0)
        v.background = ripple(if (kind == 2) shape(bg, 24, md3.outline, 1) else shape(bg, 24), 24)
        v.setOnClickListener { f() }
        return v
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** 55 мм по высоте экрана, в пикселях этого устройства */
    private fun workAreaPx(): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, 55f, resources.displayMetrics).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun label(t: String, size: Float, color: Int, g: Int): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size; v.setTextColor(color); v.gravity = g
        return v
    }
}
