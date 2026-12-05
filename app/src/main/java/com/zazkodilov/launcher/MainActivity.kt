package com.zazkodilov.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import java.util.Calendar

class MainActivity : Activity(), Nav {
    companion object {
        @Volatile
        var active = false
    }

    private lateinit var root: FrameLayout
    private var screen: Screen? = null
    private val h = Handler(Looper.getMainLooper())
    private val router = KeyRouter { screen }
    private var fails = 0
    private var dialogOpen = false
    private var adminList: ListScreen? = null

    private val idleRun = Runnable {
        val s = screen
        if (dialogOpen) {
            bumpIdle()
        } else if (s != null && s !is CalcScreen && s !is SplashScreen) {
            calc()
        }
    }

    // ---------- жизненный цикл ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        setContentView(root)
        applyOrientation()
        hideBars()
        splash()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("calc", false) || intent.hasCategory(Intent.CATEGORY_HOME)) calc()
    }

    override fun onResume() {
        super.onResume()
        active = true
        hideBars()
        applyNight()
        bumpIdle()
    }

    override fun onPause() {
        super.onPause()
        active = false
        h.removeCallbacks(idleRun)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    override fun onBackPressed() {
        // лаунчер не должен закрываться кнопкой «назад»
    }

    // ---------- кнопки и касания ----------
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val c = when (e.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 'U'
            KeyEvent.KEYCODE_VOLUME_DOWN -> 'D'
            else -> return super.dispatchKeyEvent(e)
        }
        bumpIdle()
        if (e.action == KeyEvent.ACTION_DOWN) router.down(c, e.repeatCount)
        else if (e.action == KeyEvent.ACTION_UP) router.up(c)
        return true
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        bumpIdle()
        return super.dispatchTouchEvent(ev)
    }

    // ---------- вспомогательное ----------
    private fun bumpIdle() {
        h.removeCallbacks(idleRun)
        h.postDelayed(idleRun, 30000)
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun applyOrientation() {
        requestedOrientation = when (Prefs.orient(this)) {
            0 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            1 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
    }

    /** Ночной режим: с 22:00 до 07:00 яркость приглушена. */
    private fun applyNight() {
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val lp = window.attributes
        lp.screenBrightness = if (hr >= 22 || hr < 7) 0.08f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    private fun setScreen(s: Screen) {
        screen?.leave()
        root.removeAllViews()
        router.reset()
        screen = s
        root.addView(s, FrameLayout.LayoutParams(-1, -1))
        s.enter()
        applyNight()
        bumpIdle()
    }

    private fun sys(action: String) {
        try {
            val i = Intent(action)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Exception) {
        }
    }

    private fun maskKey(k: String): String = if (k.isEmpty()) "не задан" else "••••" + k.takeLast(4)

    private fun askText(title: String, cur: String, multi: Boolean, onOk: (String) -> Unit) {
        val et = EditText(this)
        et.setText(cur)
        if (multi) {
            et.minLines = 3
            et.gravity = Gravity.TOP
        }
        dialogOpen = true
        val d = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                onOk(et.text.toString().trim())
                adminList?.refresh()
            }
            .setNegativeButton("Отмена", null)
            .create()
        d.setOnDismissListener {
            dialogOpen = false
            hideBars()
        }
        d.show()
    }

    private fun exitToAndroid() {
        try {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (ri in packageManager.queryIntentActivities(main, 0)) {
                if (ri.activityInfo.packageName != packageName) {
                    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    i.setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                    return
                }
            }
            sys(Settings.ACTION_SETTINGS)
        } catch (e: Exception) {
        }
    }

    // ---------- экраны ----------
    private fun splash() {
        setScreen(SplashScreen(this, false) { calc() })
    }

    override fun calc() {
        setScreen(CalcScreen(this, this))
    }

    override fun hubLoading() {
        setScreen(SplashScreen(this, true) { hub() })
    }

    override fun hub() {
        setScreen(HubScreen(this, this))
    }

    override fun stub(title: String) {
        setScreen(StubScreen(this, title) { hub() })
    }

    override fun pin() {
        setScreen(PinScreen(this, { code -> onPinEntered(code) }, { calc() }))
    }

    private fun onPinEntered(code: String) {
        if (code == Prefs.pin(this)) {
            fails = 0
            setScreen(DogScreen(this) { admin() })
        } else {
            fails++
            calc()
        }
    }

    private fun changePin() {
        setScreen(PinScreen(this, { first -> confirmPin(first) }, { admin() }))
    }

    private fun confirmPin(first: String) {
        setScreen(PinScreen(this, { second ->
            if (second == first) Prefs.setPin(this, second)
            admin()
        }, { admin() }))
    }

    private fun admin() {
        val orientNames = listOf("Горизонтально", "Вертикально", "Авто")
        val items = listOf(
            Item("Выход в Android") { exitToAndroid() },
            Item("API ключ Gemini", { maskKey(Prefs.key(this)) }) {
                askText("API ключ Gemini", Prefs.key(this), false) { Prefs.setKey(this, it) }
            },
            Item("Промпт ИИ", { if (Prefs.prompt(this) == Prefs.DEFAULT_PROMPT) "по умолчанию" else "свой" }) {
                askText("Промпт ИИ", Prefs.prompt(this), true) {
                    Prefs.setPrompt(this, if (it.isEmpty()) Prefs.DEFAULT_PROMPT else it)
                }
            },
            Item("Сменить PIN") { changePin() },
            Item("Ориентация", { orientNames[Prefs.orient(this)] }) {
                Prefs.setOrient(this, (Prefs.orient(this) + 1) % 3)
                applyOrientation()
            },
            Item("Кнопки в других приложениях") { sys(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
            Item("Экран «домой» по умолчанию") { sys(Settings.ACTION_HOME_SETTINGS) },
            Item("Перезапуск ОС") { splash() },
            Item("Назад в калькулятор") { calc() }
        )
        val ls = ListScreen(this, "ADMIN MENU", items, true) { calc() }
        adminList = ls
        setScreen(ls)
    }

    override fun settings() {
        val items = listOf(
            Item("Обои", { "${Prefs.wall(this) + 1} из ${Wallpapers.count}" }) {
                Prefs.setWall(this, (Prefs.wall(this) + 1) % Wallpapers.count)
            },
            Item("Wi-Fi") { sys(Settings.ACTION_WIFI_SETTINGS) },
            Item("Bluetooth") { sys(Settings.ACTION_BLUETOOTH_SETTINGS) },
            Item("Экран") { sys(Settings.ACTION_DISPLAY_SETTINGS) },
            Item("Звук") { sys(Settings.ACTION_SOUND_SETTINGS) },
            Item("О zazkodilovOS", { "4.0.0" }) { }
        )
        setScreen(ListScreen(this, "Настройки", items, false) { hub() })
    }
}
