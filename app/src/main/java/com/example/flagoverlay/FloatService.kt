package com.example.flagoverlay

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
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
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.*

class FloatService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: FrameLayout? = null
    private var flagAdapter: FlagAdapter? = null
    private var titleView: TextView? = null
    private var query = ""
    private var tab = 0
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var watching = false
    @Volatile private var panelOpen = false
    private var lastText: String? = null
    private val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun th() = UiTheme.cur(this)
    private fun dp(v: Int) = UiTheme.dp(this, v)
    private fun isLand() = resources.displayMetrics.let { it.widthPixels > it.heightPixels }
    private fun box(color: Int, r: Int, stroke: Int = 0, sw: Int = 0) = UiTheme.box(this, color, r, stroke, sw)

    private fun field(h: String) = EditText(this).apply {
        hint = h
        textSize = 13f
        setTextColor(UiTheme.text)
        setHintTextColor(UiTheme.dim)
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        background = box(Color.parseColor("#F2FFFFFF"), 14, UiTheme.line, 1)
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Privileged.init(this)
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
            scaleX = 0f; scaleY = 0f
        }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    lp.x = sx + dx; lp.y = sy + dy; wm.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(OvershootInterpolator(3f)).start()
                    if (e.action == MotionEvent.ACTION_UP && !moved) togglePanel()
                }
            }
            true
        }
        bubbleLp = lp
        wm.addView(v, lp); bubble = v
        v.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.2f)).start()
    }

    private fun togglePanel() { if (panel == null) showPanel() else hidePanel() }

    private fun hidePanel(animate: Boolean = true) {
        val p = panel ?: return
        panel = null; flagAdapter = null; titleView = null; query = ""; panelOpen = false
        if (animate) {
            p.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(170)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction { try { wm.removeView(p) } catch (e: Exception) { } }
                .start()
        } else {
            try { wm.removeView(p) } catch (e: Exception) { }
        }
    }

    private fun updateTitle() {
        val tv = titleView ?: return
        tv.text = if (tab == 0) {
            "☁ Flags (${FlagStore.names(this).size})" + (if (FlagStore.isWatch(this)) " 🔄" else "")
        } else "🎨 โทนสีหน้าจอ"
    }

    // ---------- แผงลอย ----------
    private fun showPanel(initialQuery: String = "") {
        val t = th()
        val dm = resources.displayMetrics
        val land = isLand()
        val w = if (land) minOf(dp(620), (dm.widthPixels * 0.85f).toInt())
                else minOf(dp(320), (dm.widthPixels * 0.92f).toInt())
        val h = if (land) (dm.heightPixels * 0.90f).toInt()
                else minOf(dp(500), (dm.heightPixels * 0.80f).toInt())
        val lp = WindowManager.LayoutParams(w, h, type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - w) / 2
            y = if (land) (dm.heightPixels - h) / 2 else dp(40)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        val root = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(24).toFloat())
                }
            }
            alpha = 0f; scaleX = 0.88f; scaleY = 0.88f
        }
        root.addView(UiTheme.bgView(this, t), FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply { setBackgroundColor(Color.parseColor("#33FFFFFF")) },
            FrameLayout.LayoutParams(-1, -1))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        root.addView(View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT); cornerRadius = dp(24).toFloat(); setStroke(dp(3), Color.WHITE)
            }
        }, FrameLayout.LayoutParams(-1, -1))

        // หัวแผง (ลากเพื่อย้ายแผงได้)
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        val title = TextView(this).apply {
            textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 1f, t.accentDark)
        }
        titleView = title
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(TextView(this).apply {
            text = "✕"; textSize = 13f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.accent) }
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
        content.addView(head)

        // หน้า (หมวดหมู่)
        val holder = FrameLayout(this)
        val flagsPage = buildFlagsPage(initialQuery)
        val colorPage = ColorPage.build(this, t)
        holder.addView(flagsPage, FrameLayout.LayoutParams(-1, -1))
        holder.addView(colorPage, FrameLayout.LayoutParams(-1, -1))
        val pages = arrayOf<View>(flagsPage, colorPage)
        for (i in pages.indices) pages[i].visibility = if (i == tab) View.VISIBLE else View.GONE

        // แถบสลับหมวดหมู่
        val tabViews = ArrayList<TextView>()
        fun styleTabs() {
            for ((i, tv) in tabViews.withIndex()) {
                val on = i == tab
                tv.setTextColor(if (on) Color.WHITE else t.accentDark)
                tv.background = if (on) box(t.accent, 15) else null
            }
        }
        fun switchTo(i: Int) {
            if (i == tab) return
            val old = pages[tab]
            val nw = pages[i]
            val dir = if (i > tab) 1 else -1
            tab = i
            styleTabs(); updateTitle()
            old.animate().cancel(); nw.animate().cancel()
            old.animate().alpha(0f).translationX(-dir * dp(28).toFloat()).setDuration(160)
                .withEndAction { if (pages[tab] !== old) old.visibility = View.GONE }.start()
            nw.alpha = 0f; nw.translationX = dir * dp(28).toFloat(); nw.visibility = View.VISIBLE
            nw.animate().alpha(1f).translationX(0f).setDuration(240)
                .setInterpolator(DecelerateInterpolator(1.5f)).start()
        }
        val tabBar = LinearLayout(this).apply {
            background = box(UiTheme.cardSoft, 18, Color.WHITE, 2)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val tabNames = arrayOf("🚩 Flags", "🎨 โทนสี")
        for (i in tabNames.indices) {
            val tv = TextView(this).apply {
                text = tabNames[i]; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { switchTo(i) }
            }
            tabViews.add(tv)
            tabBar.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        }
        styleTabs()
        content.addView(tabBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        content.addView(holder, LinearLayout.LayoutParams(-1, 0, 1f))

        wm.addView(root, lp)
        panel = root
        panelOpen = true
        flagAdapter?.reload()
        updateTitle()
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260)
            .setInterpolator(DecelerateInterpolator(1.6f)).start()
    }

    // ---------- หน้า Flags ----------
    private fun buildFlagsPage(initialQuery: String): LinearLayout {
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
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
        page.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

        val lv = ListView(this).apply {
            this.adapter = ad
            divider = null
            dividerHeight = dp(6)
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        page.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))

        val addName = field("ชื่อ flag")
        val addVal = field("ค่า")
        val addBtn = TextView(this).apply {
            text = "＋"; textSize = 20f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = box(th().accent, 14)
            setOnClickListener {
                val n = addName.text.toString().trim()
                if (n.isNotEmpty()) {
                    FlagStore.set(this@FloatService, n, FlagStore.parse(addVal.text.toString()))
                    addName.text.clear(); addVal.text.clear(); ad.reload()
                }
            }
        }
        UiTheme.pressable(addBtn)
        val addRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        addRow.addView(addName, LinearLayout.LayoutParams(0, -2, 1.3f))
        addRow.addView(addVal, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        addRow.addView(addBtn, LinearLayout.LayoutParams(dp(40), dp(38)).apply { leftMargin = dp(6) })
        page.addView(addRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        return page
    }

    // ---------- Adapter ----------
    private inner class FlagAdapter : BaseAdapter() {
        var items: List<String> = emptyList()

        fun reload() {
            val all = FlagStore.names(this@FloatService)
            val q = query.trim().lowercase()
            items = if (q.isEmpty()) all else all.filter { it.lowercase().contains(q) }
            notifyDataSetChanged()
            updateTitle()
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
            val t = th()
            root.gravity = Gravity.CENTER_VERTICAL
            root.setPadding(dp(10), dp(6), dp(8), dp(6))
            root.background = box(UiTheme.card, 16, Color.WHITE, 2)

            name.textSize = 12.5f
            name.setTextColor(UiTheme.text)
            name.maxLines = 2
            name.ellipsize = TextUtils.TruncateAt.END

            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            sw.thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
            sw.trackTintList = ColorStateList(states, intArrayOf(t.accent, Color.parseColor("#C7D8F0")))
            sw.setOnCheckedChangeListener { _, c ->
                if (!binding) FlagStore.set(this@FloatService, key, c)
            }

            edit.textSize = 12.5f
            edit.setTextColor(UiTheme.text)
            edit.setSingleLine()
            edit.inputType = InputType.TYPE_CLASS_TEXT
            edit.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            edit.background = box(Color.WHITE, 10, UiTheme.line, 1)
            edit.setPadding(dp(8), dp(4), dp(8), dp(4))
            edit.setOnEditorActionListener { _, _, _ -> commit(); false }
            edit.setOnFocusChangeListener { _, has -> if (!has) commit() }

            del.text = "✕"
            del.textSize = 12f
            del.gravity = Gravity.CENTER
            del.setTextColor(Color.WHITE)
            del.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(UiTheme.pink) }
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
            hidePanel(false)
            showPanel(q)
        }
    }

    override fun onDestroy() {
        watching = false
        hidePanel(false)
        bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        bubble = null
        super.onDestroy()
    }
}
