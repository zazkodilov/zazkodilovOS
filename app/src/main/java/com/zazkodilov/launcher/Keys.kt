package com.zazkodilov.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout

/** Базовый экран. Кнопки громкости приходят как 'U' (Vol+) и 'D' (Vol-). */
abstract class Screen(ctx: Context) : FrameLayout(ctx) {
    /** true: короткие нажатия копятся в последовательность и приходят в onSeq после паузы */
    open val useSeq: Boolean = false

    open fun onClick(c: Char, dbl: Boolean) {}
    open fun onLong(c: Char) {}
    open fun onSeq(s: String) {}
    open fun enter() {}
    open fun leave() {}

    init { setWillNotDraw(false) }
}

class KeyRouter(private val target: () -> Screen?) {
    private val h = Handler(Looper.getMainLooper())
    private var longFired = false
    private var longRun: Runnable? = null
    private val last = HashMap<Char, Long>()
    private val seq = StringBuilder()
    private val seqRun = Runnable {
        val s = seq.toString()
        seq.setLength(0)
        if (s.isNotEmpty()) target()?.onSeq(s)
    }

    fun reset() {
        h.removeCallbacks(seqRun)
        longRun?.let { h.removeCallbacks(it) }
        longRun = null
        seq.setLength(0)
        longFired = false
        last.clear()
    }

    fun down(c: Char, repeat: Int) {
        if (repeat != 0) return
        longFired = false
        longRun?.let { h.removeCallbacks(it) }
        val r = Runnable {
            longFired = true
            seq.setLength(0)
            h.removeCallbacks(seqRun)
            target()?.onLong(c)
        }
        longRun = r
        h.postDelayed(r, 700)
    }

    fun up(c: Char) {
        longRun?.let { h.removeCallbacks(it) }
        longRun = null
        if (longFired) { longFired = false; return }
        val t = target() ?: return
        if (t.useSeq) {
            seq.append(c)
            h.removeCallbacks(seqRun)
            h.postDelayed(seqRun, 500)
        } else {
            val now = SystemClock.uptimeMillis()
            val dbl = now - (last[c] ?: 0L) < 450
            last[c] = if (dbl) 0L else now
            t.onClick(c, dbl)
        }
    }
}
