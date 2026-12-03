package com.example.flagoverlay

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*

class FloatService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: LinearLayout? = null
    private var flagAdapter: FlagAdapter? = null
    private var titleView: TextView? = null
    private var query = ""
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var watching = false
    @Volatile private var panelOpen = false
    private var lastText: String? = null
    private val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    // สีพาสเทลฟ้า
    private val cAccent = Color.parseColor("#7FB0F5")
    private val cTitle = Color.parseColor("#3E67B1")
    private val cText = Color.parseColor("#45648F")
    private val cHint = Color.parseColor("#9DB4D6")
    private val cRow = Color.parseColor("#F4F9FF")
    private val cLine = Color.parseColor("#D3E3FA")
    private val cDel = Color.parseColor("#FF9DB8")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun isLand() = resources.displayMetrics.let { it.widthPixels > it.heightPixels }

    private fun box(color: Int, r: Int, stroke: Int = 0, sw: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
        if (sw > 0) setStroke(dp(sw), stroke)
    }

    private fun field(h: String) = EditText(this).apply {
        hint = h
        textSize = 13f
        setTextColor(cText)
        setHintTextColor(cHint)
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        background = box(Color.WHITE, 14, cLine, 1)
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("f", "Flag overlay", NotificationManager.IMPORTANCE_MIN))
        startForeground(1, Notification.Builder(this, "f").setContentTitle("Flag Overlay กำลังทำงาน")
            .setSmallIcon(android.R.drawable.ic_menu_manage).build())
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showBubble()
        startWatch()
    }

    // ---------- อ่านไฟล์ ClientAppSettings.json แบบเรียลไทม์ ----------
    private fun startWatch() {
        watching = true
        Thread {
            while (watching) {
                var wait = if (panelOpen) 1000L else 4000L
                if (!FlagStore.isWatch(this)) {
                    lastText = null
                    wait = 1500L
                } else if (System.currentTimeMillis() - FlagStore.lastLocalWrite > 2500) {
                    val t = RootWriter.read()
                    if (t != null && t != lastText) {
                        val first = lastText == null
                        lastText = t
                        handler.post {
                            // ครั้งแรกใช้เป็นค่าตั้งต้น ยกเว้นแอปยังว่างอยู่ให้นำเข้าเลย
                            if (!first || FlagStore.names(this).isEmpty()) {
                                if (FlagStore.applyExternal(this, t)) flagAdapter?.reload()
                            }
                        }
                    }
                }
                try { Thread.sleep(wait) } catch (e: InterruptedException) { break }
            }
        }.start()
    }

    // ---------- ปุ่มลอย ----------
    private fun showBubble() {
        val lp = WindowManager.LayoutParams(dp(52), dp(52), type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(200)
        }
        val v = ImageView(this).apply {
            setImageResource(R.drawable.bubble)
            scaleType = ImageView.ScaleType.FIT_CENTER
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
        bubbleLp = lp
        wm.addView(v, lp); bubble = v
    }

    private fun togglePanel() { if (panel == null) showPanel() else hidePanel() }

    private fun hidePanel() {
        panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        panel = null; flagAdapter = null; titleView = null; query = ""; panelOpen = false
    }

    // ---------- แผง flag ----------
    private fun showPanel(initialQuery: String = "") {
        val dm = resources.displayMetrics
        val land = isLand()
        val w = if (land) minOf(dp(620), (dm.widthPixels * 0.85f).toInt())
                else minOf(dp(320), (dm.widthPixels * 0.92f).toInt())
        val h = if (land) (dm.heightPixels * 0.90f).toInt()
                else minOf(dp(480), (dm.heightPixels * 0.78f).toInt())
        val lp = WindowManager.LayoutParams(w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - w) / 2; y = if (land) (dm.heightPixels - h) / 2 else dp(40)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
                Color.parseColor("#FAEAF3FF"), Color.parseColor("#FAC8DDFB"), Color.parseColor("#FAB4CEF7"))).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(3), Color.WHITE)
            }
        }

        // หัวแผง (ลากเพื่อย้ายแผงได้)
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        val title = TextView(this).apply {
            text = "☁ Flags"; textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(cTitle)
            setShadowLayer(3f, 0f, 1f, Color.WHITE)
        }
        titleView = title
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(this).apply {
            text = "✕"; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(cAccent) }
            setOnClickListener { hidePanel() }
        }, LinearLayout.LayoutParams(dp(30), dp(30)))
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        head.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - tx).toInt(); lp.y = sy + (e.rawY - ty).toInt()
                    wm.updateViewLayout(root, lp)
                }
            }
            true
        }
        root.addView(head)

        // ช่องค้นหา
        val ad = FlagAdapter()
        flagAdapter = ad
        query = initialQuery
        val search = field("🔍 ค้นหา flag").apply {
            setText(initialQuery)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { query = s?.toString().orEmpty(); ad.reload() }
            })
        }
        root.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        // รายการ (ListView รีไซเคิล view จึงลื่นแม้มี flag เป็นพันตัว)
        val lv = ListView(this).apply {
            this.adapter = ad
            divider = null
            dividerHeight = dp(6)
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        root.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))

        // แถวเพิ่ม flag
        val addName = field("ชื่อ flag")
        val addVal = field("ค่า")
        val addBtn = TextView(this).apply {
            text = "＋"; textSize = 20f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = box(cAccent, 14)
            setOnClickListener {
                val n = addName.text.toString().trim()
                if (n.isNotEmpty()) {
                    FlagStore.set(this@FloatService, n, FlagStore.parse(addVal.text.toString()))
                    addName.text.clear(); addVal.text.clear(); ad.reload()
                }
            }
        }
        val addRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        addRow.addView(addName, LinearLayout.LayoutParams(0, -2, 1.3f))
        addRow.addView(addVal, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        addRow.addView(addBtn, LinearLayout.LayoutParams(dp(40), dp(38)).apply { leftMargin = dp(6) })
        root.addView(addRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        wm.addView(root, lp)
        panel = root
        panelOpen = true
        ad.reload()
    }

    // ---------- Adapter ----------
    private inner class FlagAdapter : BaseAdapter() {
        var items: List<String> = emptyList()

        fun reload() {
            val all = FlagStore.names(this@FloatService)
            val q = query.trim().lowercase()
            items = if (q.isEmpty()) all else all.filter { it.lowercase().contains(q) }
            notifyDataSetChanged()
            titleView?.text = "☁ Flags (${all.size})" + (if (FlagStore.isWatch(this@FloatService)) " 🔄" else "")
        }

        override fun getCount() = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView?.tag as? Row) ?: Row()
            row.bind(items[position])
            return row.root
        }
    }

    private inner class Row {
        var key = ""
        var binding = false
        val root = LinearLayout(this@FloatService)
        private val name = TextView(this@FloatService)
        private val sw = Switch(this@FloatService)
        private val edit = EditText(this@FloatService)
        private val del = TextView(this@FloatService)

        init {
            root.gravity = Gravity.CENTER_VERTICAL
            root.setPadding(dp(10), dp(6), dp(8), dp(6))
            root.background = box(cRow, 16, cLine, 1)

            name.textSize = 12.5f
            name.setTextColor(cText)
            name.maxLines = 2
            name.ellipsize = TextUtils.TruncateAt.END

            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            sw.thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
            sw.trackTintList = ColorStateList(states, intArrayOf(cAccent, Color.parseColor("#C7D8F0")))
            sw.setOnCheckedChangeListener { _, c ->
                if (!binding) FlagStore.set(this@FloatService, key, c)
            }

            edit.textSize = 12.5f
            edit.setTextColor(cText)
            edit.setSingleLine()
            edit.inputType = InputType.TYPE_CLASS_TEXT
            edit.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            edit.background = box(Color.WHITE, 10, cLine, 1)
            edit.setPadding(dp(8), dp(4), dp(8), dp(4))
            edit.setOnEditorActionListener { _, _, _ -> commit(); false }
            edit.setOnFocusChangeListener { _, has -> if (!has) commit() }

            del.text = "✕"
            del.textSize = 12f
            del.gravity = Gravity.CENTER
            del.setTextColor(Color.WHITE)
            del.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(cDel) }
            del.setOnClickListener {
                FlagStore.remove(this@FloatService, key)
                flagAdapter?.reload()
            }

            root.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            root.addView(sw, LinearLayout.LayoutParams(-2, -2))
            root.addView(edit, LinearLayout.LayoutParams(if (isLand()) dp(200) else dp(100), -2))
            root.addView(del, LinearLayout.LayoutParams(dp(26), dp(26)).apply { leftMargin = dp(8) })
            root.tag = this
        }

        private fun commit() {
            if (binding || key.isEmpty() || edit.visibility != View.VISIBLE) return
            FlagStore.set(this@FloatService, key, FlagStore.parse(edit.text.toString()))
        }

        fun bind(k: String) {
            if (edit.hasFocus()) { commit(); edit.clearFocus() }
            key = k
            name.text = k
            val v = FlagStore.get(this@FloatService, k)
            binding = true
            if (v is Boolean) {
                sw.visibility = View.VISIBLE
                edit.visibility = View.GONE
                sw.isChecked = v
            } else {
                sw.visibility = View.GONE
                edit.visibility = View.VISIBLE
                edit.setText(v?.toString() ?: "")
            }
            binding = false
        }
    }

    // หมุนจอ: จัดปุ่มให้อยู่ในจอและสร้างแผงใหม่ตามขนาดแนวตั้ง/แนวนอน
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val dm = resources.displayMetrics
        val v = bubble
        val blp = bubbleLp
        if (v != null && blp != null) {
            blp.x = blp.x.coerceIn(0, maxOf(0, dm.widthPixels - dp(52)))
            blp.y = blp.y.coerceIn(0, maxOf(0, dm.heightPixels - dp(52)))
            try { wm.updateViewLayout(v, blp) } catch (e: Exception) { }
        }
        if (panel != null) {
            val q = query
            hidePanel()
            showPanel(q)
        }
    }

    override fun onDestroy() {
        watching = false
        hidePanel()
        bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        bubble = null
        super.onDestroy()
    }
}
