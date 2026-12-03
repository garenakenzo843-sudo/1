package com.example.flagoverlay

import android.content.Context
import org.json.JSONObject

/** เก็บโปรไฟล์ flag (Boolean หรือ String) แคชไว้ในหน่วยความจำเพื่อให้ลื่นแม้มี flag เยอะ */
object FlagStore {
    private const val PREF = "flags"
    private const val KEY = "json"

    @Volatile var lastLocalWrite = 0L

    private var cache: LinkedHashMap<String, Any>? = null
    private var sorted: List<String>? = null

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun map(c: Context): LinkedHashMap<String, Any> {
        cache?.let { return it }
        val m = LinkedHashMap<String, Any>()
        try {
            val o = JSONObject(prefs(c).getString(KEY, "{}") ?: "{}")
            for (k in o.keys()) m[k] = o.get(k)
        } catch (e: Exception) { }
        cache = m
        return m
    }

    private fun json(c: Context): String {
        val o = JSONObject()
        for ((k, v) in map(c)) o.put(k, v)
        return o.toString()
    }

    private fun persist(c: Context) {
        lastLocalWrite = System.currentTimeMillis()
        val s = json(c)
        prefs(c).edit().putString(KEY, s).apply()
        if (isAuto(c)) RootWriter.writeAsync(s)
    }

    /** JSON แบบกะทัดรัด สำหรับเขียนลงไฟล์ ClientAppSettings.json */
    fun compact(c: Context): String = json(c)

    fun isWatch(c: Context): Boolean = prefs(c).getBoolean("watch", false)
    fun setWatch(c: Context, v: Boolean) { prefs(c).edit().putBoolean("watch", v).apply() }

    /** รับค่าจากไฟล์ที่ถูกแก้จากภายนอก: แทนที่ข้อมูลในแอปโดยไม่เขียนกลับลงไฟล์ คืน true ถ้ามีอะไรเปลี่ยน */
    fun applyExternal(c: Context, text: String): Boolean = try {
        val o = JSONObject(text)
        val m = LinkedHashMap<String, Any>()
        for (k in o.keys()) m[k] = o.get(k)
        if (m == map(c)) false else {
            cache = m
            sorted = null
            prefs(c).edit().putString(KEY, json(c)).apply()
            true
        }
    } catch (e: Exception) { false }

    fun isAuto(c: Context): Boolean = prefs(c).getBoolean("auto", false)
    fun setAuto(c: Context, v: Boolean) { prefs(c).edit().putBoolean("auto", v).apply() }

    fun names(c: Context): List<String> {
        sorted?.let { return it }
        val s = map(c).keys.sorted()
        sorted = s
        return s
    }

    fun get(c: Context, name: String): Any? = map(c)[name]

    fun set(c: Context, name: String, value: Any) {
        val m = map(c)
        if (!m.containsKey(name)) sorted = null
        m[name] = value
        persist(c)
    }

    fun remove(c: Context, name: String) {
        map(c).remove(name)
        sorted = null
        persist(c)
    }

    fun export(c: Context): String {
        val o = JSONObject()
        for (k in names(c)) o.put(k, map(c)[k])
        return o.toString(2)
    }

    fun import(c: Context, text: String): Boolean = try {
        val o = JSONObject(text)
        val m = LinkedHashMap<String, Any>()
        for (k in o.keys()) m[k] = o.get(k)
        cache = m
        sorted = null
        persist(c)
        true
    } catch (e: Exception) { false }

    /** แปลงข้อความเป็น Boolean ถ้าเป็น true/false ไม่งั้นเป็น String */
    fun parse(v: String): Any = when (v.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> v
    }
}
