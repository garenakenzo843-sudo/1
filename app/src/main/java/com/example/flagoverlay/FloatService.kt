package com.example.flagoverlay

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.text.InputType
import android.view.*
import android.widget.*

class FloatService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var list: LinearLayout? = null

    private val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("f", "Flag overlay", NotificationManager.IMPORTANCE_MIN))
        startForeground(1, Notification.Builder(this, "f").setContentTitle("Flag Overlay กำลังทำงาน")
            .setSmallIcon(android.R.drawable.ic_menu_manage).build())
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showBubble()
    }

    private fun showBubble() {
        val lp = WindowManager.LayoutParams(dp(52), dp(52), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(200)
        }
        val v = TextView(this).apply {
            text = "F"; textSize = 20f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = bg(Color.parseColor("#CC3F51B5"), 26)
        }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    lp.x = sx + dx; lp.y = sy + dy; wm.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP -> if (!moved) togglePanel()
            }
            true
        }
        wm.addView(v, lp); bubble = v
    }

    private fun togglePanel() { if (panel == null) showPanel() else hidePanel() }
    private fun hidePanel() { panel?.let { wm.removeView(it) }; panel = null; list = null }

    private fun showPanel() {
        val lp = WindowManager.LayoutParams(dp(300), dp(420), type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12))
            background = bg(Color.parseColor("#F2202124"), 16)
        }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = "Flags"; setTextColor(Color.WHITE); textSize = 18f },
            LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(Button(this).apply { text = "✕"; setOnClickListener { hidePanel() } })
        root.addView(head)

        val sv = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sv.addView(list)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        val name = EditText(this).apply { hint = "ชื่อ flag"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT; setSingleLine() }
        val value = EditText(this).apply { hint = "ค่า (true/false/ข้อความ)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT; setSingleLine() }
        val add = Button(this).apply { text = "เพิ่ม/อัปเดต"; setOnClickListener {
            val n = name.text.toString().trim()
            if (n.isNotEmpty()) { FlagStore.set(this@FloatService, n, FlagStore.parse(value.text.toString()))
                name.text.clear(); value.text.clear(); refresh() } } }
        root.addView(name); root.addView(value); root.addView(add)

        wm.addView(root, lp); panel = root; refresh()
    }

    private fun refresh() {
        val l = list ?: return
        l.removeAllViews()
        val o = FlagStore.load(this)
        for (k in o.keys().asSequence().toList().sorted()) {
            val v = o.get(k)
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply { text = k; setTextColor(Color.WHITE); textSize = 13f },
                LinearLayout.LayoutParams(0, -2, 1f))
            if (v is Boolean) {
                row.addView(Switch(this).apply { isChecked = v
                    setOnCheckedChangeListener { _, c -> FlagStore.set(this@FloatService, k, c) } })
            } else {
                row.addView(EditText(this).apply { setText(v.toString()); setTextColor(Color.WHITE); setSingleLine()
                    minWidth = dp(90); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    setOnEditorActionListener { t, _, _ -> FlagStore.set(this@FloatService, k, FlagStore.parse(t.text.toString())); false } })
            }
            row.addView(Button(this).apply { text = "🗑"; setOnClickListener { FlagStore.remove(this@FloatService, k); refresh() } })
            l.addView(row)
        }
    }

    override fun onDestroy() {
        hidePanel(); bubble?.let { wm.removeView(it) }; bubble = null
        super.onDestroy()
    }
}
