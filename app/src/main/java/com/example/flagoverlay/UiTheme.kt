package com.example.flagoverlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** ธีมพื้นหลังฟ้าพาสเทล + ตัวช่วยสร้าง UI ที่ใช้ร่วมกันทุกหน้า */
object UiTheme {
    class T(val name: String, val res: Int, val pixel: Boolean, val accent: Int, val accentDark: Int)

    val text = Color.parseColor("#2F4F7A")
    val dim = Color.parseColor("#6D86AE")
    val card = Color.parseColor("#E6FFFFFF")
    val cardSoft = Color.parseColor("#B8FFFFFF")
    val pink = Color.parseColor("#FF9DB8")
    val line = Color.parseColor("#D3E3FA")

    val all = listOf(
        T("☁ ท้องฟ้า", R.drawable.bg_sky, true, Color.parseColor("#6C9BE8"), Color.parseColor("#3E67B1")),
        T("⭐ ดาว", R.drawable.bg_stars, false, Color.parseColor("#3FA9E5"), Color.parseColor("#2B7FB8")),
        T("🌙 พระจันทร์", R.drawable.bg_moon, true, Color.parseColor("#4FA3D6"), Color.parseColor("#2D78A8"))
    )

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)
    fun cur(c: Context): T = all[prefs(c).getInt("theme", 0).coerceIn(0, all.size - 1)]
    fun set(c: Context, i: Int) { prefs(c).edit().putInt("theme", i).apply() }

    private val cache = HashMap<Int, Bitmap>()

    /** พื้นหลังเต็มพื้นที่ (ภาพ pixel art ขยายแบบคมไม่เบลอ) */
    fun bgView(c: Context, t: T): ImageView {
        val bmp = cache.getOrPut(t.res) { BitmapFactory.decodeResource(c.resources, t.res) }
        val d = BitmapDrawable(c.resources, bmp)
        d.setFilterBitmap(!t.pixel)
        return ImageView(c).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(d)
        }
    }

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun box(c: Context, color: Int, r: Int, stroke: Int = 0, sw: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, r).toFloat()
        if (sw > 0) setStroke(dp(c, sw), stroke)
    }

    /** เด้งย่อเล็กน้อยตอนกด ให้รู้สึกนุ่ม */
    fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
            }
            false
        }
    }

    fun button(c: Context, t: T, label: String, primary: Boolean = false, onClick: () -> Unit): TextView {
        val tv = TextView(c).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.WHITE else t.accentDark)
            background = box(c, if (primary) t.accent else card, 18, Color.WHITE, 2)
            setPadding(dp(c, 12), dp(c, 14), dp(c, 12), dp(c, 14))
            setOnClickListener { onClick() }
        }
        pressable(tv)
        return tv
    }

    fun cardLayout(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = box(c, card, 22, Color.WHITE, 2)
        setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14))
    }
}
