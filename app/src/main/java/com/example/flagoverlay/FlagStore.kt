package com.example.flagoverlay

import android.content.Context
import org.json.JSONObject

/** เก็บโปรไฟล์ flag เป็น JSON: ค่าเป็น Boolean หรือ String */
object FlagStore {
    private const val PREF = "flags"
    private const val KEY = "json"

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun load(c: Context): JSONObject =
        try { JSONObject(prefs(c).getString(KEY, "{}")!!) } catch (e: Exception) { JSONObject() }

    private fun save(c: Context, o: JSONObject) = prefs(c).edit().putString(KEY, o.toString()).apply()

    fun set(c: Context, name: String, value: Any) { save(c, load(c).put(name, value)) }
    fun remove(c: Context, name: String) { val o = load(c); o.remove(name); save(c, o) }
    fun export(c: Context): String = load(c).toString(2)
    fun import(c: Context, text: String): Boolean =
        try { save(c, JSONObject(text)); true } catch (e: Exception) { false }

    /** แปลงข้อความเป็น Boolean ถ้าเป็น true/false ไม่งั้นเป็น String */
    fun parse(v: String): Any = when (v.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> v
    }
}
