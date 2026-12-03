package com.example.flagoverlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.Executors

/** ปรับโทนสีหน้าจอทั้งระบบผ่าน root (SurfaceFlinger color matrix) */
object ColorEngine {
    class Preset(val name: String, val r: Int, val g: Int, val b: Int, val sat: Float)

    val presets = listOf(
        Preset("ค่าเริ่มต้น", 1000, 1000, 1000, 1.0f),
        Preset("สดใส", 1000, 1000, 1000, 1.3f),
        Preset("อบอุ่น", 1000, 930, 800, 1.0f),
        Preset("เจ๋ง", 880, 960, 1000, 1.0f),
        Preset("AMOLED", 1000, 1000, 1000, 1.15f),
        Preset("กำหนดเอง", 1000, 1000, 1000, 1.0f)
    )
    const val CUSTOM = 5

    var sel = 0
        private set
    val vals = intArrayOf(1000, 1000, 1000)
    private var sat = 1f
    private var loaded = false
    private var warned = false
    private lateinit var app: Context
    private val handler = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()
    private val applyRun = Runnable { applyNow() }

    private fun prefs() = app.getSharedPreferences("color", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        app = c.applicationContext
        Privileged.init(c)
        loaded = true
        val p = prefs()
        sel = p.getInt("sel", 0).coerceIn(0, CUSTOM)
        if (sel < CUSTOM) {
            vals[0] = presets[sel].r; vals[1] = presets[sel].g; vals[2] = presets[sel].b
            sat = presets[sel].sat
        } else {
            vals[0] = p.getInt("r", 1000); vals[1] = p.getInt("g", 1000); vals[2] = p.getInt("b", 1000)
            sat = 1f
        }
    }

    fun choose(c: Context, i: Int) {
        load(c)
        if (i < 0 || i > CUSTOM) return
        sel = i
        if (i < CUSTOM) {
            val pr = presets[i]
            vals[0] = pr.r; vals[1] = pr.g; vals[2] = pr.b; sat = pr.sat
        }
        applyNow()
    }

    fun setChannel(c: Context, ch: Int, v: Int) {
        load(c)
        vals[ch] = v
        if (sel != CUSTOM) { sel = CUSTOM; sat = 1f }
        handler.removeCallbacks(applyRun)
        handler.postDelayed(applyRun, 120)
    }

    private fun applyNow() {
        prefs().edit().putInt("sel", sel).putInt("r", vals[0]).putInt("g", vals[1]).putInt("b", vals[2]).apply()
        val isDefault = vals[0] == 1000 && vals[1] == 1000 && vals[2] == 1000 && sat == 1f
        val cmd = if (isDefault) "service call SurfaceFlinger 1015 i32 0"
                  else "service call SurfaceFlinger 1015 i32 1 " + matrixArgs()
        exec.execute {
            val ok = su(cmd)
            if (!ok && !warned) {
                warned = true
                handler.post {
                    val m = Privileged.mode(app)
                    val msg = if (m == Privileged.SHIZUKU)
                        "ปรับสีผ่าน Shizuku ไม่สำเร็จ — ฟีเจอร์นี้ใช้ได้เฉพาะ Root บางเครื่อง"
                    else "ปรับสีไม่สำเร็จ (ตรวจสอบสิทธิ์ root หรืออุปกรณ์อาจไม่รองรับ)"
                    Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /** เมทริกซ์สี 4x4 (column-major) = ค่าเกนแต่ละช่อง × ความสดของสี */
    private fun matrixArgs(): String {
        val gain = FloatArray(3) { maxOf(vals[it], 100) / 1000f }   // กันจอดำสนิท
        val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
        val s = sat
        val sm = arrayOf(
            floatArrayOf((1 - s) * lr + s, (1 - s) * lg, (1 - s) * lb),
            floatArrayOf((1 - s) * lr, (1 - s) * lg + s, (1 - s) * lb),
            floatArrayOf((1 - s) * lr, (1 - s) * lg, (1 - s) * lb + s))
        val sb = StringBuilder()
        for (col in 0..3) for (row in 0..3) {
            val v = when {
                row < 3 && col < 3 -> gain[row] * sm[row][col]
                row == 3 && col == 3 -> 1f
                else -> 0f
            }
            sb.append("f ").append(String.format(Locale.US, "%.4f", v)).append(' ')
        }
        return sb.toString().trim()
    }

    private fun su(cmd: String): Boolean = Privileged.run(cmd).ok
}
