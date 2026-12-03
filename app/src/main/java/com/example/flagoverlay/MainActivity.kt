package com.example.flagoverlay

import android.app.Activity
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var t: UiTheme.T
    private var statusView: TextView? = null
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread { refreshStatus() } }
    private val binderListener = Shizuku.OnBinderReceivedListener { runOnUiThread { refreshStatus() } }
    private val deadListener = Shizuku.OnBinderDeadListener { runOnUiThread { refreshStatus() } }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun shizukuText(s: Int): String = when (s) {
        0 -> "ไม่ได้ติดตั้ง"
        1 -> "ติดตั้งแล้วแต่ยังไม่ได้เปิดใช้งาน (เปิดแอป Shizuku แล้วกด Start)"
        2 -> "ทำงานอยู่ แต่ยังไม่ได้ให้สิทธิ์แอปนี้"
        else -> "พร้อมใช้ ✅"
    }

    private fun buildStatus(st: Privileged.Status, mode: Int): String {
        val ready = if (mode == Privileged.SHIZUKU) st.shizuku == 3 else st.root
        val head = if (ready) "✅ เชื่อมต่อแล้ว: ${Privileged.modeName(mode)}"
                   else "⚠️ ยังไม่เชื่อมต่อ (โหมดที่เลือก: ${Privileged.modeName(mode)})"
        return head + "\nRoot: " + (if (st.root) "พร้อมใช้ ✅" else "ไม่พบหรือไม่ได้อนุญาต ❌") +
            "\nShizuku: " + shizukuText(st.shizuku)
    }

    private fun refreshStatus() {
        val tv = statusView ?: return
        tv.text = "กำลังเช็คสถานะ..."
        Thread {
            val st = Privileged.check(this)
            val txt = buildStatus(st, Privileged.mode(this))
            runOnUiThread { statusView?.text = txt }
        }.start()
    }
    private fun dp(v: Int) = UiTheme.dp(this, v)

    private fun runRoot(okMsg: String, f: () -> Boolean) {
        Thread {
            val ok = f()
            runOnUiThread {
                Toast.makeText(this, if (ok) okMsg else "ไม่สำเร็จ (กด \"เช็คสถานะ\" เพื่อดูว่าเชื่อมต่อ Root/Shizuku แล้วหรือยัง)",
                    Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun LinearLayout.btn(label: String, primary: Boolean = false, f: () -> Unit) {
        addView(UiTheme.button(this@MainActivity, t, label, primary, f),
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    }

    private fun sw(label: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch = Switch(this).apply {
        text = label; textSize = 14f; setTextColor(UiTheme.text); isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
        trackTintList = ColorStateList(states, intArrayOf(t.accent, Color.parseColor("#C7D8F0")))
        setPadding(dp(4), dp(8), dp(4), dp(8))
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        t = UiTheme.cur(this)
        Privileged.init(this)
        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener(deadListener)

        val frame = FrameLayout(this)
        frame.addView(UiTheme.bgView(this, t), FrameLayout.LayoutParams(-1, -1))
        frame.addView(View(this).apply { setBackgroundColor(Color.parseColor("#22FFFFFF")) },
            FrameLayout.LayoutParams(-1, -1))

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(44), dp(16), dp(32))
        }
        val cards = ArrayList<View>()

        col.addView(TextView(this).apply {
            text = "✦ Flag Overlay"; textSize = 28f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); setShadowLayer(8f, 0f, 2f, t.accentDark)
        })
        col.addView(TextView(this).apply {
            text = "จัดการ flag และโทนสีผ่านปุ่มลอย"; textSize = 13f
            setTextColor(Color.WHITE); setShadowLayer(6f, 0f, 1f, t.accentDark)
            setPadding(0, dp(2), 0, dp(4))
        })

        fun card(title: String, build: LinearLayout.() -> Unit) {
            val c = UiTheme.cardLayout(this)
            c.addView(TextView(this).apply {
                text = title; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(t.accentDark); setPadding(dp(4), 0, 0, dp(8))
            })
            c.build()
            col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            cards.add(c)
        }

        card("การเชื่อมต่อสิทธิ์ระบบ") {
            val row = LinearLayout(this@MainActivity)
            val chips = ArrayList<TextView>()
            fun styleChips() {
                val cur = Privileged.mode(this@MainActivity)
                for ((i, ch) in chips.withIndex()) {
                    val on = i == cur
                    ch.setTextColor(if (on) Color.WHITE else t.accentDark)
                    ch.background = UiTheme.box(this@MainActivity, if (on) t.accent else UiTheme.cardSoft, 16, Color.WHITE, 2)
                }
            }
            val labels = arrayOf("🔓 Root", "🔗 Shizuku")
            for (i in 0..1) {
                val chip = TextView(this@MainActivity).apply {
                    text = labels[i]; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER; setPadding(dp(4), dp(12), dp(4), dp(12))
                    setOnClickListener {
                        Privileged.setMode(this@MainActivity, i)
                        styleChips(); refreshStatus()
                    }
                }
                UiTheme.pressable(chip)
                chips.add(chip)
                row.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(6) })
            }
            addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })

            val sv = TextView(this@MainActivity).apply {
                textSize = 12.5f; setTextColor(UiTheme.text); setPadding(dp(4), dp(2), dp(4), dp(10))
                text = "ยังไม่ได้เช็คสถานะ"
            }
            statusView = sv
            addView(sv)
            btn("เช็คสถานะ", primary = true) { refreshStatus() }
            btn("ขอสิทธิ์ Shizuku") {
                try {
                    if (!Shizuku.pingBinder()) toast("Shizuku ยังไม่ทำงาน เปิดแอป Shizuku แล้วกด Start ก่อน")
                    else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) toast("ให้สิทธิ์แล้ว")
                    else Shizuku.requestPermission(1001)
                } catch (e: Exception) { toast("ขอสิทธิ์ไม่สำเร็จ") }
            }
            btn("เปิดแอป Shizuku") {
                val i = packageManager.getLaunchIntentForPackage(Privileged.SHIZUKU_PKG)
                if (i != null) startActivity(i) else toast("ยังไม่ได้ติดตั้ง Shizuku")
            }
            addView(TextView(this@MainActivity).apply {
                text = "Shizuku เขียนไฟล์ flag ได้ผ่านสิทธิ์ shell ส่วนการปรับสีหน้าจออาจใช้ได้เฉพาะ Root"
                textSize = 11.5f; setTextColor(UiTheme.dim); setPadding(dp(4), 0, 0, 0)
            })
            styleChips()
        }

        card("ปุ่มลอย") {
            btn("1) ให้สิทธิ์แสดงทับแอปอื่น") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            btn("2) เปิดปุ่มลอย", primary = true) {
                if (Settings.canDrawOverlays(this@MainActivity))
                    startForegroundService(Intent(this@MainActivity, FloatService::class.java))
                else Toast.makeText(this@MainActivity, "ยังไม่ได้ให้สิทธิ์", Toast.LENGTH_SHORT).show()
            }
            btn("ปิดปุ่มลอย") { stopService(Intent(this@MainActivity, FloatService::class.java)) }
        }

        card("ไฟล์ ClientAppSettings.json (ต้องใช้ root)") {
            addView(TextView(this@MainActivity).apply {
                text = RootWriter.PATH; textSize = 11.5f; setTextColor(UiTheme.dim)
                setPadding(dp(4), 0, 0, dp(8))
            })
            btn("เขียนไฟล์ตอนนี้", primary = true) {
                runRoot("เขียนไฟล์แล้ว") { RootWriter.write(FlagStore.compact(this@MainActivity)) }
            }
            btn("ลบไฟล์ (คืนค่าเดิม)") { runRoot("ลบไฟล์แล้ว") { RootWriter.delete() } }
            addView(sw("เขียนไฟล์อัตโนมัติทุกครั้งที่แก้ flag", FlagStore.isAuto(this@MainActivity)) { c ->
                FlagStore.setAuto(this@MainActivity, c)
                if (c) runRoot("เขียนไฟล์แล้ว") { RootWriter.write(FlagStore.compact(this@MainActivity)) }
            })
            addView(sw("อ่านไฟล์แบบเรียลไทม์ (แก้ไฟล์แล้วแอปอัปเดตตาม)", FlagStore.isWatch(this@MainActivity)) { c ->
                FlagStore.setWatch(this@MainActivity, c)
            })
        }

        card("สำรอง/ย้ายโปรไฟล์") {
            btn("Export (คัดลอก JSON)") {
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("flags", FlagStore.export(this@MainActivity)))
                Toast.makeText(this@MainActivity, "คัดลอกแล้ว", Toast.LENGTH_SHORT).show()
            }
            btn("Import (วาง JSON จากคลิปบอร์ด)") {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                val txt = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                Toast.makeText(this@MainActivity,
                    if (FlagStore.import(this@MainActivity, txt)) "นำเข้าแล้ว" else "JSON ไม่ถูกต้อง",
                    Toast.LENGTH_SHORT).show()
            }
        }

        card("ธีมพื้นหลัง") {
            val row = LinearLayout(this@MainActivity)
            val cur = UiTheme.all.indexOf(t)
            UiTheme.all.forEachIndexed { i, th ->
                val chip = TextView(this@MainActivity).apply {
                    text = th.name; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER; maxLines = 1
                    setPadding(dp(4), dp(12), dp(4), dp(12))
                    val on = i == cur
                    setTextColor(if (on) Color.WHITE else t.accentDark)
                    background = UiTheme.box(this@MainActivity, if (on) t.accent else UiTheme.cardSoft, 16, Color.WHITE, 2)
                    setOnClickListener { if (i != cur) { UiTheme.set(this@MainActivity, i); recreate() } }
                }
                UiTheme.pressable(chip)
                row.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) leftMargin = dp(6) })
            }
            addView(row)
            addView(TextView(this@MainActivity).apply {
                text = "ธีมใหม่จะใช้กับแผงลอยเมื่อเปิดแผงครั้งถัดไป"
                textSize = 11.5f; setTextColor(UiTheme.dim); setPadding(dp(4), dp(8), 0, 0)
            })
        }

        frame.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(col)
        }, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)

        // แอนิเมชันเปิดหน้า: การ์ดไหลขึ้นทีละใบ
        cards.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = dp(28).toFloat()
            v.animate().alpha(1f).translationY(0f).setDuration(420)
                .setStartDelay(70L * i + 80).setInterpolator(DecelerateInterpolator(1.7f)).start()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeBinderDeadListener(deadListener)
        super.onDestroy()
    }
}
