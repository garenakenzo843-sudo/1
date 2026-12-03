package com.example.flagoverlay

import java.util.concurrent.Executors

/** เขียน/ลบไฟล์ ClientAppSettings.json ด้วยสิทธิ์ root (su) */
object RootWriter {
    const val PATH = "/data/local/tmp/ClientAppSettings.json"
    private val exec = Executors.newSingleThreadExecutor()

    fun write(json: String): Boolean = try {
        val p = ProcessBuilder("su", "-c", "cat > $PATH && chmod 666 $PATH")
            .redirectErrorStream(true).start()
        p.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        p.waitFor() == 0
    } catch (e: Exception) { false }

    fun delete(): Boolean = try {
        ProcessBuilder("su", "-c", "rm -f $PATH").redirectErrorStream(true).start().waitFor() == 0
    } catch (e: Exception) { false }

    /** เขียนเบื้องหลัง คิวต่อกันทีละงาน ไม่บล็อก UI */
    fun writeAsync(json: String) { exec.execute { write(json) } }
}
