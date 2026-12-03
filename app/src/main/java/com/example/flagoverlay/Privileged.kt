package com.example.flagoverlay

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/** รันคำสั่งด้วยสิทธิ์ระดับระบบ: เลือกได้ระหว่าง Root (su) กับ Shizuku (สิทธิ์ shell) */
object Privileged {
    const val ROOT = 0
    const val SHIZUKU = 1
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    class Result(val ok: Boolean, val out: String)

    /** shizuku: 0 ไม่ได้ติดตั้ง, 1 ติดตั้งแต่ยังไม่ทำงาน, 2 ทำงานแต่ยังไม่ให้สิทธิ์, 3 พร้อมใช้ */
    class Status(val root: Boolean, val shizuku: Int)

    private var app: Context? = null
    fun init(c: Context) { if (app == null) app = c.applicationContext }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("priv", Context.MODE_PRIVATE)
    fun mode(c: Context): Int = prefs(c).getInt("mode", ROOT)
    fun setMode(c: Context, m: Int) { prefs(c).edit().putInt("mode", m).apply() }
    fun modeName(m: Int) = if (m == SHIZUKU) "Shizuku" else "Root"

    /** รันคำสั่งตามโหมดที่เลือก (เรียกจากเธรดเบื้องหลังเท่านั้น) */
    fun run(cmd: String, stdin: String? = null): Result {
        val c = app ?: return Result(false, "not initialized")
        return if (mode(c) == SHIZUKU) runShizuku(cmd, stdin) else runRoot(cmd, stdin)
    }

    private fun runRoot(cmd: String, stdin: String?): Result = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        if (stdin != null) p.outputStream.use { it.write(stdin.toByteArray(Charsets.UTF_8)) }
        else p.outputStream.close()
        val out = p.inputStream.bufferedReader().readText()
        Result(p.waitFor() == 0, out)
    } catch (e: Exception) { Result(false, e.message ?: "") }

    private fun runShizuku(cmd: String, stdin: String?): Result = try {
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Result(false, "shizuku not ready")
        } else {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", "($cmd) 2>&1"), null, null) as Process
            if (stdin != null) p.outputStream.use { it.write(stdin.toByteArray(Charsets.UTF_8)) }
            else p.outputStream.close()
            val out = p.inputStream.bufferedReader().readText()
            Result(p.waitFor() == 0, out)
        }
    } catch (e: Exception) { Result(false, e.message ?: "") }

    // ---------- เช็คสถานะ ----------
    fun rootAvailable(): Boolean = try {
        val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        p.outputStream.close()
        if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroy(); false }
        else p.inputStream.bufferedReader().readText().contains("uid=0")
    } catch (e: Exception) { false }

    fun shizukuState(c: Context): Int {
        val installed = try { c.packageManager.getPackageInfo(SHIZUKU_PKG, 0); true } catch (e: Exception) { false }
        val alive = try { Shizuku.pingBinder() } catch (e: Exception) { false }
        if (!alive) return if (installed) 1 else 0
        val granted = try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (e: Exception) { false }
        return if (granted) 3 else 2
    }

    /** เรียกจากเธรดเบื้องหลัง (เช็ค root อาจรอผู้ใช้กดอนุญาตได้นานสุด 10 วินาที) */
    fun check(c: Context): Status = Status(rootAvailable(), shizukuState(c))
}
