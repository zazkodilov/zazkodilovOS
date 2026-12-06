package com.zazkodilov.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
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
    private var geminiModel = "gemini-2.0-flash-lite"
    private var aiPrompt = DEFAULT_PROMPT
    private var nightMode = true

    // ИИ
    private var aiOut: TextView? = null
    private var aiText = ""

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
    }

    // ================= жизненный цикл =================
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pinCode = prefs.getString("pin", "1234") ?: "1234"
        geminiKey = prefs.getString("gemini_key", "") ?: ""
        geminiModel = prefs.getString("gemini_model", "gemini-2.0-flash-lite") ?: "gemini-2.0-flash-lite"
        aiPrompt = prefs.getString("ai_prompt", DEFAULT_PROMPT) ?: DEFAULT_PROMPT
        nightMode = prefs.getBoolean("night", true)

        val main = FrameLayout(this)
        main.setBackgroundColor(Color.BLACK)
        content = FrameLayout(this)
        main.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(main)
        hideBars()
        applyNightMode()

        show(Mode.BOOT)
        h.postDelayed({ if (mode == Mode.BOOT) show(Mode.CALC) }, 3000)
    }

    override fun onResume() {
        super.onResume()
        hideBars(); applyNightMode()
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
        col.setBackgroundColor(Color.BLACK)
        col.gravity = Gravity.CENTER_HORIZONTAL
        val need = if (pinChange) 4 else pinCode.length
        val dots = StringBuilder()
        for (i in 0 until need) dots.append(if (i < pin.length) "●" else "○").append(' ')
        col.addView(label(if (pinChange) "Новый PIN" else "PIN", 16f, Color.GRAY, Gravity.CENTER).apply { setPadding(0, dp(40), 0, dp(6)) })
        col.addView(label(dots.toString().trim(), 26f, Color.WHITE, Gravity.CENTER).apply { setPadding(0, 0, 0, dp(14)) })
        if (locked()) {
            val sec = ((lockUntil - System.currentTimeMillis()) / 1000 + 1).toInt()
            col.addView(label("Заблокировано: $sec с", 16f, 0xFFFF5252.toInt(), Gravity.CENTER))
        } else {
            col.addView(label("$digit", 56f, Color.WHITE, Gravity.CENTER).apply { typeface = Typeface.DEFAULT_BOLD })
            col.addView(label("Vol+ = следующая цифра\nVol- = подтвердить цифру", 11f, Color.GRAY, Gravity.CENTER).apply { setPadding(0, dp(14), 0, 0) })
            if (fails > 0) col.addView(label("Неверно. Попыток: ${3 - fails}", 12f, 0xFFFF8A80.toInt(), Gravity.CENTER).apply { setPadding(0, dp(8), 0, 0) })
        }
        return col
    }

    // ================= экраны =================
    private fun show(m: Mode, fade: Boolean = true) {
        if (m != mode) menuSel = if (m == Mode.AIMENU) aiSel else 0
        mode = m
        game = null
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
            Mode.AI -> content.addView(aiView())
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
        bar.setPadding(dp(12), dp(4), dp(12), dp(8))
        val name = SpannableString("zazkodilovOS")
        name.setSpan(ForegroundColorSpan(0xFFFF5252.toInt()), 10, 12, 0)
        val left = label("", 11f, 0xCCFFFFFF.toInt(), Gravity.START or Gravity.CENTER_VERTICAL)
        left.text = name
        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"; clock.format12Hour = "HH:mm"
        clock.textSize = 20f; clock.setTextColor(Color.WHITE); clock.gravity = Gravity.CENTER
        clock.typeface = Typeface.DEFAULT_BOLD
        val batt = label("", 11f, Color.WHITE, Gravity.END or Gravity.CENTER_VERTICAL)
        updateBatt(batt); battView = batt
        for (v in listOf<View>(left, clock, batt)) bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(bar)

        val defs = listOf(
            Tile("MAX", "ru.oneme.app", "max") { openApp("MAX", "ru.oneme.app") },
            Tile("Telegram", "org.telegram.messenger", "telegram") { openApp("Telegram", "org.telegram.messenger") },
            Tile("Камера", "", "camera") { openCamera() },
            Tile("Настройки", "", "settings") { show(Mode.SETTINGS) },
            Tile("Галерея", "", "gallery") { openGallery() },
            Tile("ИИ", "", "ai") { show(Mode.AIMENU) },
            Tile("Игры", "", "games") { show(Mode.GAMES) },
            Tile("Chrome", "com.android.chrome", "chrome") { openApp("Chrome", "com.android.chrome") },
            Tile("YouTube", "com.google.android.youtube", "youtube") { openApp("YouTube", "com.google.android.youtube") }
        )
        hubActions = defs.map { it.act }
        if (sel >= defs.size) sel = 0

        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        for ((r, chunk) in defs.chunked(3).withIndex()) {
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER
            for ((c, d) in chunk.withIndex()) {
                row.addView(tile(d, r * 3 + c == sel), LinearLayout.LayoutParams(0, -1, 1f))
            }
            grid.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        col.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        return withWall(col)
    }

    private fun tile(d: Tile, selected: Boolean): View {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(6), dp(4), dp(6))
        val drawable: Drawable? = if (d.pkg.isNotEmpty()) appDrawable(d.pkg) else null
        t.addView(IconView(this, d.kind, drawable), LinearLayout.LayoutParams(dp(56), dp(56)))
        val lbl = label(d.name, 11f, Color.WHITE, Gravity.CENTER)
        lbl.setShadowLayer(4f, 0f, 1f, 0xAA000000.toInt())
        lbl.maxLines = 1
        lbl.setPadding(0, dp(4), 0, 0)
        t.addView(lbl)
        if (selected) {
            t.background = GradientDrawable().apply {
                setColor(0x33FFFFFF); setStroke(dp(2), 0xCCFFFFFF.toInt()); cornerRadius = dp(18).toFloat()
            }
            t.scaleX = 1.06f; t.scaleY = 1.06f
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

    // ================= меню =================
    private fun menuView(title: String, items: List<Item>): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(label(title, 20f, Color.WHITE, Gravity.CENTER).apply {
            typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(14), 0, dp(10))
        })
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(8), 0, dp(8), dp(12))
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
        selView?.let { v -> sv.post { sv.scrollTo(0, max(0, v.top - dp(90))) } }
        return withWall(col)
    }

    private fun row(item: Item, selected: Boolean): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(16), dp(12), dp(16), dp(12))
        l.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (selected) 0x59FFFFFF else 0x2AFFFFFF)
            if (selected) setStroke(dp(2), 0xE6FFFFFF.toInt())
        }
        l.addView(label(item.title, 15f, Color.WHITE, Gravity.START).apply { if (selected) typeface = Typeface.DEFAULT_BOLD })
        val sub = item.sub
        if (sub != null) l.addView(label(sub, 11f, 0xB3FFFFFF.toInt(), Gravity.START))
        l.setOnClickListener { item.act() }
        val w = FrameLayout(this)
        w.setPadding(dp(6), dp(4), dp(6), dp(4))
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
                geminiModel = it.trim().ifEmpty { "gemini-2.0-flash-lite" }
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
        val walls = arrayOf("Синий", "Зелёный", "Фиолетовый", "Оранжевый", "Чёрный")
        AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Обои")
            .setItems(walls) { _, i -> prefs.edit().putInt("wall", i).apply(); show(Mode.SETTINGS, false) }
            .show()
    }

    private fun aboutView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(15), dp(20), dp(15), dp(15))
        col.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1A237E.toInt(), 0xFF0D1442.toInt()))

        val sp = SpannableString("zazkodilovOS")
        sp.setSpan(ForegroundColorSpan(Color.WHITE), 0, 10, 0)
        sp.setSpan(ForegroundColorSpan(0xFFFF5252.toInt()), 10, 12, 0)
        val t = label("", 34f, Color.WHITE, Gravity.CENTER)
        t.text = sp
        t.typeface = Typeface.DEFAULT_BOLD
        col.addView(t)
        col.addView(label("v4.1", 14f, Color.GRAY, Gravity.CENTER))

        col.addView(label("""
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
        """.trimIndent(), 12f, Color.WHITE, Gravity.START).apply { setPadding(0, dp(20), 0, dp(10)) })

        col.addView(row(Item("Назад") { show(Mode.SETTINGS) }, true))
        return col
    }

    // ================= ИИ =================
    private fun aiView(): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setBackgroundColor(Color.BLACK)
        l.setPadding(dp(8), dp(8), dp(8), dp(8))

        l.addView(label(AI_MODELS[aiSel].first, 18f, Color.WHITE, Gravity.CENTER).apply { typeface = Typeface.DEFAULT_BOLD })
        l.addView(label("Vol+ = фото, Vol- = голос", 10f, Color.GRAY, Gravity.CENTER))

        val out = label(aiText, 14f, Color.WHITE, Gravity.START)
        out.setTextIsSelectable(true)
        aiOut = out
        val sv = ScrollView(this)
        sv.addView(out)
        l.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        val btns = LinearLayout(this)
        fun lp() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(6), dp(3), 0) }
        btns.addView(btn("📷 Фото") { takePhoto() }, lp())
        btns.addView(btn("🎤 Голос") { askVoice() }, lp())
        btns.addView(btn("Назад") { show(Mode.AIMENU) }, lp())
        l.addView(btns)
        return l
    }

    private fun btn(text: String, f: () -> Unit): View {
        val v = label(text, 13f, Color.WHITE, Gravity.CENTER)
        v.setPadding(dp(6), dp(12), dp(6), dp(12))
        v.background = GradientDrawable().apply { setColor(0xFF263238.toInt()); setStroke(dp(1), 0x66FFFFFF); cornerRadius = dp(12).toFloat() }
        v.setOnClickListener { f() }
        return v
    }

    private fun takePhoto() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        try {
            val file = File(cacheDir, "photo.jpg")
            if (file.exists()) file.delete()
            val uri = FileProvider.getUriForFile(this, "com.zazkodilov.launcher.fp", file)
            startActivityForResult(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION), 8
            )
        } catch (e: Exception) { toast("Камера недоступна") }
    }

    private fun askVoice() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        try {
            startActivityForResult(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU"), 7
            )
        } catch (e: Exception) { toast("Голосовой ввод недоступен") }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        if (req == 7) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            ask(t, null)
        } else if (req == 8) {
            ask(aiPrompt, File(cacheDir, "photo.jpg"))
        }
    }

    private fun setAiText(s: String) {
        aiText = s
        if (mode == Mode.AI) aiOut?.text = s
    }

    private fun ask(q: String, photo: File?) {
        if (geminiKey.isBlank()) { toast("Нет API ключа"); return }
        setAiText("думаю...")
        val model = AI_MODELS[aiSel].second
        Thread {
            val res = try {
                val b64 = if (photo != null) encodePhoto(photo) else null
                askGemini(q, b64, model)
            } catch (e: Exception) { "Ошибка: ${e.message ?: e.javaClass.simpleName}" }
            runOnUiThread { setAiText(res) }
        }.start()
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
        val rot = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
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
        f.addView(WallView(this, prefs.getInt("wall", 0)), FrameLayout.LayoutParams(-1, -1))
        f.addView(v, FrameLayout.LayoutParams(-1, -1))
        return f
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun label(t: String, size: Float, color: Int, g: Int): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size; v.setTextColor(color); v.gravity = g
        return v
    }
}
