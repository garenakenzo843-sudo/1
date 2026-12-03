package com.example.flagoverlay

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        fun btn(t: String, f: () -> Unit) = root.addView(Button(this).apply { text = t; setOnClickListener { f() } })

        btn("1) ให้สิทธิ์แสดงทับแอปอื่น") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        btn("2) เปิดปุ่มลอย") {
            if (Settings.canDrawOverlays(this)) startForegroundService(Intent(this, FloatService::class.java))
            else Toast.makeText(this, "ยังไม่ได้ให้สิทธิ์", Toast.LENGTH_SHORT).show()
        }
        btn("ปิดปุ่มลอย") { stopService(Intent(this, FloatService::class.java)) }
        btn("Export (คัดลอก JSON)") {
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("flags", FlagStore.export(this)))
            Toast.makeText(this, "คัดลอกแล้ว", Toast.LENGTH_SHORT).show()
        }
        btn("Import (วาง JSON จากคลิปบอร์ด)") {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            Toast.makeText(this, if (FlagStore.import(this, t)) "นำเข้าแล้ว" else "JSON ไม่ถูกต้อง", Toast.LENGTH_SHORT).show()
        }
        setContentView(root)
    }
}
