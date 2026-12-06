package com.zazkodilov.launcher

import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.app.AlertDialog
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler                                                                                                                                                                                                                                                                                                                                                                                                            
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.speech.RecognizerIntent
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import android.media.AudioManager
import android.os.Build
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import kotlin.random.Random

class MainActivity : Activity() {
    private enum class Mode { BOOT, CALC, HUB, PIN, ADMIN, AI, AIMENU, GAMES, SETTINGS, ABOUT, SLOTS, FLAP, SNAKE, ARK, SPACE, DINO }

    private val h = Handler(Looper.getMainLooper())
    private var mode = Mode.BOOT
    private lateinit var content: FrameLayout
    private var expr = ""
    private var answer = ""
    private var showAns = false
    private var combo = ""
    private var comboTime = 0L
    private var pin = ""
    private var digit = 0
    private var fails = 0
    private var lockUntil = 0L
    private var pwr = 0
    private var sel = 0
    private var aiSel = 0
    private var hubActions: List<() -> Unit> = emptyList()
    private var lastVolUp = 0L
    private var lastVolDown = 0L

    // Настройки
    private var pinCode = "1234"
    private var geminiKey = ""
    private var aiPrompt = "Реши все по порядку, без воды, как можно короче и только ответы"

    // Модели ИИ (все Gemini с разными промптами)
    private val AI_MODELS = listOf(
        "ChatGPT" to "Ты ChatGPT от OpenAI. Отвечай кратко.",
        "Claude" to "Ты Claude от Anthropic. Отвечай кратко.",
        "Gemini" to "Ты Gemini от Google. Отвечай кратко.",
        "DeepSeek" to "Ты DeepSeek. Отвечай кратко.",
        "Qwen" to "Ты Qwen от Alibaba. Отвечай кратко."
    )

    private val pwrRun = Runnable { applyPower(pwr); pwr = 0 }
    private val idleRun = Runnable { if (mode == Mode.HUB) show(Mode.CALC) }

    private val prefs get() = getSharedPreferences("z", MODE_PRIVATE)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

        // Загружаем настройки
        pinCode = prefs.getString("pin", "1234") ?: "1234"
        geminiKey = prefs.getString("gemini_key", "") ?: ""
        aiPrompt = prefs.getString("ai_prompt", "Реши все по порядку, без воды, как можно короче и только ответы") ?: ""

        val main = FrameLayout(this)
        main.setBackgroundColor(Color.BLACK)
        content = FrameLayout(this)
        main.addView(content)
        setContentView(main)
        hideBars()

        // Ночной режим всегда
        applyNightMode()

        show(Mode.BOOT)
        h.postDelayed({ if (mode == Mode.BOOT) show(Mode.CALC) }, 3000)
    }

    private fun applyNightMode() {
        val lp = window.attributes
        lp.screenBrightness = 0.15f
        window.attributes = lp
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        val g = prefs.getString("go", null)
        prefs.edit().remove("go").apply()
        if (g == "hub") show(Mode.HUB)
        else if (g == "calc" || i.hasCategory(Intent.CATEGORY_HOME)) show(Mode.CALC)
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hideBars() }

    // ---- Кнопки ----
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean {
        when (k) {
            KeyEvent.KEYCODE_VOLUME_UP -> { 
                if (e.repeatCount == 0) { onVolUp() }
                return true 
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> { 
                if (e.repeatCount == 0) { onVolDown() }
                return true 
            }
            KeyEvent.KEYCODE_POWER -> { if (e.repeatCount == 0) power(); return true }
        }
        return super.onKeyDown(k, e)
    }

    override fun onKeyUp(k: Int, e: KeyEvent): Boolean {
        if (k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_UP) return true
        return super.onKeyUp(k, e)
    }
    override fun onBackPressed() {}

    private fun power() {
        pwr++
        h.removeCallbacks(pwrRun)
        h.postDelayed(pwrRun, 600)
    }

    private fun applyPower(n: Int) {
        when {
            mode == Mode.CALC && n >= 2 -> show(Mode.HUB)  // 2x питание в калькуляторе = хаб
            n == 1 -> show(Mode.CALC)  // 1x питание = калькулятор
        }
    }

    private fun onVolUp() {
        val now = System.currentTimeMillis()

        // Двойной клик Vol+ = экстренный выход в калькулятор (везде!)
        if (now - lastVolUp < 400) {
            show(Mode.CALC)
            lastVolUp = 0
            return
        }
        lastVolUp = now

        when (mode) {
            Mode.CALC -> {
                // Vol+ Vol+ быстро = хаб
                combo += "U"
                comboTime = now
                if (combo == "UU") { combo = ""; show(Mode.HUB); return }
                if (combo == "DDUU") { combo = ""; pin = ""; digit = 0; show(Mode.PIN); return }

                // Генерация примера
                newExample()
            }
            Mode.HUB -> { sel = (sel + 1) % 9; show(Mode.HUB) }
            Mode.AIMENU -> { aiSel = (aiSel + 1) % AI_MODELS.size; show(Mode.AIMENU) }
            Mode.AI -> takePhoto()
            Mode.GAMES -> {}
            else -> {}
        }
    }

    private fun onVolDown() {
        val now = System.currentTimeMillis()
        lastVolDown = now

        when (mode) {
            Mode.CALC -> {
                combo += "D"
                comboTime = now
                if (combo == "DD") { showAns = true; show(Mode.CALC); return }
                if (combo == "DDUU") { combo = ""; pin = ""; digit = 0; show(Mode.PIN); return }
            }
            Mode.HUB -> { sel = (sel + 8) % 9; show(Mode.HUB) }
            Mode.AIMENU -> { aiSel = (aiSel + AI_MODELS.size - 1) % AI_MODELS.size; show(Mode.AIMENU) }
            Mode.AI -> askVoice()
            else -> {}
        }

        // Сброс комбо через 3 сек
        h.postDelayed({ if (System.currentTimeMillis() - comboTime > 2500) combo = "" }, 3000)
    }

    // ---- Калькулятор ----
    private fun newExample() {
        val a = Random.nextInt(1, 99)
        val b = Random.nextInt(1, 99)
        val c = Random.nextInt(1, 99)
        val d = Random.nextInt(1, 99)

        val aStr = "0,0${a}"
        val bStr = "0,0${b}"
        val cStr = "0,0${c}"
        val dStr = "0,0${d}"

        if (Random.nextBoolean()) {
            expr = "$aStr×$bStr"
            answer = String.format("%.2f", aStr.replace(",", ".").toFloat() * bStr.replace(",", ".").toFloat()).replace(".", ",")
        } else {
            expr = "$aStr:$bStr"
            val res = aStr.replace(",", ".").toFloat() / bStr.replace(",", ".").toFloat()
            answer = String.format("%.2f", res).replace(".", ",")
        }
        showAns = false
    }

    private fun calcView(): View {
        if (expr.isEmpty()) newExample()
        val f = FrameLayout(this)
        f.setBackgroundColor(Color.BLACK)

        // ЖК-дисплей
        val lcd = LcdView(this)
        lcd.text = if (showAns) answer else expr
        f.addView(lcd, FrameLayout.LayoutParams(-1, dp(100), Gravity.CENTER))

        return f
    }

    // ---- Хаб ----
    private fun hubView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL

        // Верхняя панель
        val bar = LinearLayout(this)
        bar.setPadding(dp(8), dp(4), dp(8), dp(4))
        val left = label("zazkodilovOS", 10f, Color.GRAY, Gravity.START)
        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"
        clock.textSize = 14f
        clock.setTextColor(Color.WHITE)
        clock.gravity = Gravity.CENTER
        val batt = label("", 10f, Color.WHITE, Gravity.END)
        updateBatt(batt)
        for (v in listOf(left, clock, batt)) bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(bar)

        // Сетка 3x3
        val defs = listOf(
            Triple("MAX", "ru.oneme.app") { openApp("MAX", "ru.oneme.app") },
            Triple("Telegram", "org.telegram.messenger") { openApp("Telegram", "org.telegram.messenger") },
            Triple("Камера", "") { openCamera() },
            Triple("Настройки", "") { show(Mode.SETTINGS) },
            Triple("Галерея", "") { openGallery() },
            Triple("ИИ", "") { show(Mode.AIMENU) },
            Triple("Игры", "") { show(Mode.GAMES) },
            Triple("Chrome", "com.android.chrome") { openApp("Chrome", "com.android.chrome") },
            Triple("YouTube", "com.google.android.youtube") { openApp("YouTube", "com.google.android.youtube") }
        )
        hubActions = defs.map { it.third }

        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        for ((r, chunk) in defs.chunked(3).withIndex()) {
            val row = LinearLayout(this)
            for ((c, d) in chunk.withIndex()) {
                val idx = r * 3 + c
                val icon = if (d.second.isNotEmpty()) appIcon(d.second, d.first.take(1)) else emojiIcon(d.first)
                val tile = tile(d.first, icon) { d.third() }
                if (idx == sel) {
                    tile.background = GradientDrawable().apply { 
                        setStroke(dp(2), Color.WHITE); cornerRadius = dp(12).toFloat() 
                    }
                    tile.scaleX = 1.1f; tile.scaleY = 1.1f
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f))
            }
            grid.addView(row)
        }
        col.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))

        return withWall(col)
    }

    private fun updateBatt(tv: TextView) {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        tv.text = "${lvl * 100 / sc}%"
    }

    // ---- Показ экранов ----
    private fun show(m: Mode) {
        mode = m
        content.removeAllViews()
        content.alpha = 0f
        content.animate().alpha(1f).setDuration(200).start()
        h.removeCallbacks(idleRun)

        when (m) {
            Mode.BOOT -> content.addView(bootView())
            Mode.CALC -> content.addView(calcView())
            Mode.HUB -> {
                content.addView(hubView())
                h.postDelayed(idleRun, 30000)
            }
            Mode.PIN -> content.addView(pinView())
            Mode.ADMIN -> content.addView(adminView())
            Mode.AIMENU -> content.addView(aiMenuView())
            Mode.AI -> content.addView(aiView())
            Mode.GAMES -> content.addView(gamesView())
            Mode.SETTINGS -> content.addView(settingsView())
            Mode.ABOUT -> content.addView(aboutView())
            Mode.SLOTS -> content.addView(SlotsView(this).apply { onExit = { show(Mode.GAMES) } })
            Mode.FLAP -> content.addView(FlapView(this).apply { onExit = { show(Mode.GAMES) } })
            Mode.SNAKE -> content.addView(SnakeView(this).apply { onExit = { show(Mode.GAMES) } })
            Mode.ARK -> content.addView(ArkView(this).apply { onExit = { show(Mode.GAMES) } })
            Mode.SPACE -> content.addView(SpaceView(this).apply { onExit = { show(Mode.GAMES) } })
            Mode.DINO -> content.addView(DinoView(this).apply { onExit = { show(Mode.GAMES) } })
        }
    }

    private fun bootView(): View {
        val f = FrameLayout(this)
        f.setBackgroundColor(Color.BLACK)

        val text = label("zazkodilovOS", 32f, Color.WHITE, Gravity.CENTER)
        text.typeface = Typeface.DEFAULT_BOLD
        f.addView(text, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        // Анимация букв
        val sp = SpannableString("zazkodilovOS")
        text.text = sp

        var i = 0
        val run = object : Runnable {
            override fun run() {
                if (i < 10) {
                    sp.setSpan(ForegroundColorSpan(0xFFFF0000.toInt()), i, i + 1, 0)
                    text.text = sp
                    i++
                    h.postDelayed(this, 200)
                } else {
                    // OS мигает
                    var blink = 0
                    val blinkRun = object : Runnable {
                        override fun run() {
                            if (blink < 6) {
                                val color = if (blink % 2 == 0) 0xFFFF0000.toInt() else Color.WHITE
                                sp.setSpan(ForegroundColorSpan(color), 10, 12, 0)
                                text.text = sp
                                blink++
                                h.postDelayed(this, 150)
                            }
                        }
                    }
                    h.post(blinkRun)
                }
            }
        }
        h.post(run)

        return f
    }

    private fun pinView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Color.BLACK)
        col.addView(label("PIN: " + "*".repeat(pin.length) + digit, 28f, Color.WHITE, Gravity.CENTER).apply { setPadding(0, dp(50), 0, dp(20)) })
        col.addView(label("Vol+ = цифра, Vol- = подтвердить", 10f, Color.GRAY, Gravity.CENTER))
        return col
    }

    private fun adminView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(label("ADMIN", 20f, Color.WHITE, Gravity.CENTER).apply { setPadding(0, dp(10), 0, dp(10)) })

        col.addView(row("Выйти в Android") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        })
        col.addView(row("API ключ Gemini") {
            showApiDialog()
        })
        col.addView(row("Промпт для ИИ") {
            showPromptDialog()
        })
        col.addView(row("Сменить PIN") {
            pin = ""; digit = 0; show(Mode.PIN)
        })
        col.addView(row("Перезагрузка") {
            try { Runtime.getRuntime().exec(arrayOf("su", "-c", "reboot")) } catch (e: Exception) { toast("Нужен root") }
        })
        col.addView(row("Назад") { show(Mode.CALC) })

        return withWall(col)
    }

    private fun showApiDialog() {
        val input = EditText(this)
        input.setText(geminiKey)
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)
        input.hint = "Введи API ключ Gemini"

        AlertDialog.Builder(this)
            .setTitle("API ключ")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                geminiKey = input.text.toString()
                prefs.edit().putString("gemini_key", geminiKey).apply()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showPromptDialog() {
        val input = EditText(this)
        input.setText(aiPrompt)
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.GRAY)

        AlertDialog.Builder(this)
            .setTitle("Промпт для ИИ")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                aiPrompt = input.text.toString()
                prefs.edit().putString("ai_prompt", aiPrompt).apply()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun aiMenuView(): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setBackgroundColor(Color.BLACK)
        l.setPadding(dp(10), dp(10), dp(10), dp(10))

        l.addView(label("Выбери модель", 18f, Color.WHITE, Gravity.CENTER))

        for ((i, m) in AI_MODELS.withIndex()) {
            val t = label(m.first, 22f, if (i == aiSel) 0xFF00FF00.toInt() else Color.WHITE, Gravity.CENTER)
            t.setPadding(dp(10), dp(15), dp(10), dp(15))
            if (i == aiSel) {
                t.background = GradientDrawable().apply { setStroke(dp(2), Color.GREEN); cornerRadius = dp(8).toFloat() }
            }
            l.addView(t)
        }

        l.addView(label("Vol+ / Vol- = выбор, касание = открыть", 10f, Color.GRAY, Gravity.CENTER))

        // Касание для выбора
        l.setOnClickListener { show(Mode.AI) }

        return l
    }

    private var aiOut: TextView? = null
    private var photoB64: String? = null

    private fun aiView(): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setBackgroundColor(Color.BLACK)
        l.setPadding(dp(8), dp(8), dp(8), dp(8))

        l.addView(label(AI_MODELS[aiSel].first, 18f, Color.WHITE, Gravity.CENTER))
        l.addView(label("Vol+ = фото, Vol- = голос", 10f, Color.GRAY, Gravity.CENTER))

        val out = label("", 14f, Color.WHITE, Gravity.START)
        aiOut = out
        val sv = ScrollView(this)
        sv.addView(out)
        l.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        return l
    }

    private fun takePhoto() {
        if (geminiKey.isBlank()) { toast("Введи API ключ в админке"); return }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "com.zazkodilov.launcher.fp", File(cacheDir, "photo.jpg"))
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION), 8)
        } catch (e: Exception) { toast("Камера недоступна") }
    }

    private fun askVoice() {
        try {
            startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 7)
        } catch (e: Exception) { toast("Голосовой ввод недоступен") }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        if (req == 7) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            ask(t)
        } else if (req == 8) {
            try {
                val path = File(cacheDir, "photo.jpg").path
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                var sm = 1
                while (o.outWidth / sm > 1600) sm *= 2
                val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sm })
                val bo = ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, bo)
                photoB64 = Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
                ask(aiPrompt)
            } catch (e: Exception) { toast("Не удалось прочитать фото") }
        }
    }

    private fun ask(q: String) {
        if (geminiKey.isBlank()) { toast("Нет API ключа"); return }
        aiOut?.text = "думаю..."
        Thread {
            val res = try { askGemini(q, photoB64) } catch (e: Exception) { "Ошибка: ${e.message}" }
            photoB64 = null
            runOnUiThread { aiOut?.text = res }
        }.start()
    }

    private fun askGemini(q: String, img: String?): String {
        val parts = JSONArray()
        if (img != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", img)))
        parts.put(JSONObject().put("text", q))

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", AI_MODELS[aiSel].second))))
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))

        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash-lite:generateContent?key=$geminiKey").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray()) }

        val r = JSONObject((if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText())
        return r.optJSONArray("candidates")?.getJSONObject(0)?.getJSONObject("content")
            ?.getJSONArray("parts")?.getJSONObject(0)?.getString("text")
            ?: r.optJSONObject("error")?.optString("message") ?: "Ошибка"
    }

    private fun gamesView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(label("Игры", 20f, Color.WHITE, Gravity.CENTER).apply { setPadding(0, dp(10), 0, dp(10)) })

        col.addView(row("Слоты 🎰") { show(Mode.SLOTS) })
        col.addView(row("Птичка 🐦") { show(Mode.FLAP) })
        col.addView(row("Змейка 🐍") { show(Mode.SNAKE) })
        col.addView(row("Арканоид 🧱") { show(Mode.ARK) })
        col.addView(row("Космос 🚀") { show(Mode.SPACE) })
        col.addView(row("Динозаврик 🦖") { show(Mode.DINO) })
        col.addView(row("Назад") { show(Mode.HUB) })

        return withWall(col)
    }

    private fun settingsView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(label("Настройки", 20f, Color.WHITE, Gravity.CENTER).apply { setPadding(0, dp(10), 0, dp(10)) })

        col.addView(row("О zazkodilovOS") { show(Mode.ABOUT) })
        col.addView(row("Обои") { showWallpaperDialog() })

        val sysRows = listOf("Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "Дисплей" to Settings.ACTION_DISPLAY_SETTINGS, "Звук" to Settings.ACTION_SOUND_SETTINGS,
            "Батарея" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "Приложения" to Settings.ACTION_APPLICATION_SETTINGS)
        for ((n, a) in sysRows) col.addView(row(n) { try { startActivity(Intent(a)) } catch (e: Exception) { toast("Недоступно") } })

        col.addView(row("Назад") { show(Mode.HUB) })
        return withWall(col)
    }

    private fun showWallpaperDialog() {
        val walls = arrayOf("Синий", "Зелёный", "Фиолетовый", "Оранжевый", "Чёрный")
        AlertDialog.Builder(this)
            .setTitle("Обои")
            .setItems(walls) { _, i -> prefs.edit().putInt("wall", i).apply(); show(Mode.SETTINGS) }
            .show()
    }

    private fun aboutView(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(15), dp(20), dp(15), dp(15))
        col.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1a237e.toInt(), 0xFF0d1442.toInt()))

        val sp = SpannableString("zazkodilovOS")
        sp.setSpan(ForegroundColorSpan(Color.BLACK), 0, 10, 0)
        sp.setSpan(ForegroundColorSpan(0xFFFF0000.toInt()), 10, 12, 0)
        val t = label("", 36f, Color.WHITE, Gravity.CENTER)
        t.text = sp
        t.typeface = Typeface.DEFAULT_BOLD
        col.addView(t)

        col.addView(label("v4.0", 14f, Color.GRAY, Gravity.CENTER))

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
        """.trimIndent(), 12f, Color.WHITE, Gravity.START).apply { setPadding(0, dp(20), 0, 0) })

        col.addView(row("Назад") { show(Mode.SETTINGS) })
        return col
    }

    // ---- Хелперы ----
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
        f.addView(v)
        return f
    }

    private fun row(title: String, f: () -> Unit): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(14), dp(12), dp(14), dp(12))
        l.background = GradientDrawable().apply { setColor(0x40FFFFFF); cornerRadius = dp(12).toFloat() }
        l.addView(label(title, 14f, Color.WHITE, Gravity.START))
        l.setOnClickListener { f() }
        val w = LinearLayout(this)
        w.setPadding(dp(8), dp(4), dp(8), dp(4))
        w.addView(l, LinearLayout.LayoutParams(-1, -2))
        return w
    }

    private fun tile(name: String, icon: View, f: () -> Unit): View {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER_HORIZONTAL
        t.setPadding(dp(6), dp(8), dp(6), dp(8))
        t.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
        t.addView(label(name, 10f, Color.WHITE, Gravity.CENTER))
        t.setOnClickListener { f() }
        return t
    }

    private fun appIcon(pkg: String, fb: String): View = try {
        ImageView(this).apply { 
            setImageDrawable(packageManager.getApplicationIcon(pkg))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = gloss(0xFF3A3A48.toInt())
        }
    } catch (e: Exception) { emojiIcon(fb) }

    private fun emojiIcon(name: String): View {
        val v = TextView(this)
        v.text = name.take(1)
        v.textSize = 24f
        v.gravity = Gravity.CENTER
        v.setTextColor(Color.WHITE)
        v.background = gloss(when (name) {
            "Камера" -> 0xFF37474F.toInt()
            "Настройки" -> 0xFF546E7A.toInt()
            "Галерея" -> 0xFF6A1B9A.toInt()
            "ИИ" -> 0xFF1565C0.toInt()
            "Игры" -> 0xFFB71C1C.toInt()
            else -> 0xFF455A64.toInt()
        })
        return v
    }

    private fun gloss(c: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(c, c)).apply {
        cornerRadius = dp(12).toFloat()
        setStroke(1, 0x66FFFFFF)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun label(t: String, size: Float, color: Int, g: Int): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size; v.setTextColor(color); v.gravity = g
        return v
    }
}
