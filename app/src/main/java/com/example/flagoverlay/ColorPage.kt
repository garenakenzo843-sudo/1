package com.example.flagoverlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** หน้าปรับโทนสี (พรีเซ็ต + แถบ RGB) สำหรับใส่ในหน้าต่างลอย */
object ColorPage {
    fun build(c: Context, t: UiTheme.T): View {
        ColorEngine.load(c)
        fun dp(v: Int) = UiTheme.dp(c, v)

        val chips = ArrayList<TextView>()
        val seeks = ArrayList<SeekBar>()
        val pills = ArrayList<TextView>()

        fun refresh() {
            for ((i, ch) in chips.withIndex()) {
                val on = i == ColorEngine.sel
                ch.setTextColor(if (on) Color.WHITE else t.accentDark)
                ch.background = UiTheme.box(c, if (on) t.accent else UiTheme.card, 16, Color.WHITE, 2)
            }
        }

        fun label(s: String) = TextView(c).apply {
            text = s; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); setShadowLayer(5f, 0f, 1f, t.accentDark)
            setPadding(dp(4), dp(6), 0, dp(6))
        }

        val root = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        root.addView(label("พรีเซ็ต"))

        val rows = arrayOf(LinearLayout(c), LinearLayout(c))
        for (r in rows) root.addView(r, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })

        ColorEngine.presets.forEachIndexed { i, p ->
            val chip = TextView(c).apply {
                text = p.name; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; maxLines = 1
                setPadding(dp(6), dp(11), dp(6), dp(11))
                setOnClickListener {
                    ColorEngine.choose(c, i)
                    for (k in 0..2) {
                        seeks[k].progress = ColorEngine.vals[k]
                        pills[k].text = ColorEngine.vals[k].toString()
                    }
                    refresh()
                }
            }
            UiTheme.pressable(chip)
            chips.add(chip)
            rows[if (i < 3) 0 else 1].addView(chip,
                LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 3 != 0) leftMargin = dp(6) })
        }

        root.addView(label("โทนสี"))
        val names = arrayOf("สีแดง", "สีเขียว", "สีน้ำเงิน")
        val tints = arrayOf("#E57373", "#66BB6A", "#5C9DF0")
        for (i in 0..2) {
            val cardV = UiTheme.cardLayout(c)
            val top = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
            top.addView(TextView(c).apply {
                text = names[i]; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(UiTheme.text)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            val pill = TextView(c).apply {
                text = ColorEngine.vals[i].toString(); textSize = 13f; setTextColor(Color.WHITE)
                gravity = Gravity.CENTER; background = UiTheme.box(c, t.accent, 14)
                setPadding(dp(12), dp(4), dp(12), dp(4))
            }
            pills.add(pill)
            top.addView(pill)
            cardV.addView(top)

            val col = Color.parseColor(tints[i])
            val sb = SeekBar(c).apply {
                max = 2000
                progress = ColorEngine.vals[i]
                progressTintList = ColorStateList.valueOf(col)
                thumbTintList = ColorStateList.valueOf(col)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        ColorEngine.setChannel(c, i, v)
                        pills[i].text = v.toString()
                        refresh()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            seeks.add(sb)
            cardV.addView(sb, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

            val labels = LinearLayout(c)
            fun lab(s: String, g: Int) = TextView(c).apply {
                text = s; textSize = 11f; setTextColor(UiTheme.dim); gravity = g
            }
            labels.addView(lab("0", Gravity.START), LinearLayout.LayoutParams(0, -2, 1f))
            labels.addView(lab("1000 (เริ่มต้น)", Gravity.CENTER), LinearLayout.LayoutParams(0, -2, 1.6f))
            labels.addView(lab("2000", Gravity.END), LinearLayout.LayoutParams(0, -2, 1f))
            cardV.addView(labels)

            root.addView(cardV, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }

        root.addView(TextView(c).apply {
            text = "โหมด: ${Privileged.modeName(Privileged.mode(c))} • ถ้าสีเพี้ยนให้เลือก \"ค่าเริ่มต้น\" • ค่าจะรีเซ็ตเมื่อรีสตาร์ตเครื่อง" +
                (if (Privileged.mode(c) == Privileged.SHIZUKU)
                    "\nการปรับสีด้วย Shizuku อาจใช้ไม่ได้ในบางเครื่อง ถ้าสีไม่เปลี่ยนให้ใช้ Root" else "")
            textSize = 11.5f; setTextColor(Color.WHITE); setShadowLayer(4f, 0f, 1f, t.accentDark)
            setPadding(dp(4), dp(4), dp(4), dp(8))
        })

        refresh()
        return ScrollView(c).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(root)
        }
    }
}
