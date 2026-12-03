package com.example.flagoverlay

import java.util.concurrent.Executors

/** เขียน/อ่าน/ลบไฟล์ ClientAppSettings.json ผ่าน Root หรือ Shizuku ตามโหมดที่เลือก */
object RootWriter {
    const val PATH = "/data/local/tmp/ClientAppSettings.json"
    private val exec = Executors.newSingleThreadExecutor()

    fun write(json: String): Boolean = Privileged.run("cat > $PATH && chmod 666 $PATH", json).ok

    fun delete(): Boolean = Privileged.run("rm -f $PATH").ok

    /** คืนค่า null ถ้าไม่มีไฟล์หรือยังไม่เชื่อมต่อ */
    fun read(): String? {
        val r = Privileged.run("cat $PATH")
        return if (r.ok) r.out else null
    }

    /** เขียนเบื้องหลัง คิวต่อกันทีละงาน ไม่บล็อก UI */
    fun writeAsync(json: String) { exec.execute { write(json) } }
}
