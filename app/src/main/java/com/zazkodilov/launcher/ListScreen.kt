package com.zazkodilov.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class Item(
    val title: String,
    val value: () -> String = { "" },
    val action: () -> Unit
)

/**
 * Список настроек. Кнопки: Vol- = вниз, Vol+ = вверх, удержать Vol+ = выбрать, удержать Vol- = назад.
 * dark = true — тёмно-зелёный стиль админки, иначе светлый как в обычных настройках.
 */
class ListScreen(
    ctx: Context,
    heading: String,
    private val items: List<Item>,
    private val dark: Boolean,
    private val onBack: () -> Unit
) : Screen(ctx) {
    private val scroll = ScrollView(ctx)
    private val col = LinearLayout(ctx)
    private val rows = ArrayList<LinearLayout>()
    private val vals = ArrayList<TextView>()
    private var sel = 0

    private val bgColor = if (dark) Color.rgb(8, 12, 8) else Color.rgb(242, 244, 247)
    private val cardColor = if (dark) Color.rgb(20, 28, 20) else Color.WHITE
    private val selFill = if (dark) Color.rgb(28, 44, 28) else Color.rgb(228, 238, 255)
    private val selStroke = if (dark) Color.rgb(46, 125, 50) else Color.rgb(10, 132, 255)
    private val textColor = if (dark) Color.rgb(102, 187, 106) else Color.rgb(20, 20, 20)
    private val valColor = if (dark) Color.rgb(67, 120, 70) else Color.rgb(140, 140, 146)

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    init {
        setBackgroundColor(bgColor)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14f), dp(10f), dp(14f), dp(14f))

        val head = TextView(ctx)
        head.text = heading
        head.textSize = 24f
        head.setTypeface(null, Typeface.BOLD)
        head.setTextColor(textColor)
        head.setPadding(dp(4f), dp(4f), 0, dp(6f))
        col.addView(head, LinearLayout.LayoutParams(-1, -2))

        for (i in items.indices) {
            val item = items[i]
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))

            val t = TextView(ctx)
            t.text = item.title
            t.textSize = 15f
            t.setTextColor(textColor)
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f))

            val v = TextView(ctx)
            v.textSize = 13f
            v.setTextColor(valColor)
            row.addView(v, LinearLayout.LayoutParams(-2, -2))

            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.topMargin = dp(8f)
            col.addView(row, lp)
            rows.add(row)
            vals.add(v)

            row.setOnClickListener {
                sel = i
                item.action()
                refresh()
            }
        }
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        addView(scroll, FrameLayout.LayoutParams(-1, -1))
        refresh()
    }

    fun refresh() {
        for (i in rows.indices) {
            val gd = GradientDrawable()
            gd.cornerRadius = dp(12f).toFloat()
            gd.setColor(if (i == sel) selFill else cardColor)
            if (i == sel) gd.setStroke(dp(2f), selStroke)
            rows[i].background = gd
            vals[i].text = items[i].value()
        }
        scroll.post { scroll.smoothScrollTo(0, maxOf(0, rows[sel].top - dp(70f))) }
    }

    override fun onClick(c: Char, dbl: Boolean) {
        if (items.isEmpty()) return
        sel = if (c == 'D') (sel + 1) % items.size else (sel - 1 + items.size) % items.size
        refresh()
    }

    override fun onLong(c: Char) {
        if (c == 'U') {
            if (items.isNotEmpty()) {
                items[sel].action()
                refresh()
            }
        } else {
            onBack()
        }
    }
}
