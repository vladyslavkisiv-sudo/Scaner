package com.example.lanarpscanner

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = 0xFF101820.toInt()
    private val panel = 0xFF1B2833.toInt()
    private val accent = 0xFF55D6BE.toInt()
    private val mainText = 0xFFEAF2F5.toInt()
    private val muted = 0xFF9FB0BA.toInt()
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private lateinit var scanButton: Button
    private val ui = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 22, 20, 12); setBackgroundColor(bg) }
        val title = text("LAN ARP Scanner", 26f, mainText, true)
        root.addView(title)
        root.addView(text("Локальное обнаружение устройств · без Root", 13f, muted, false).apply { setPadding(0, 5, 0, 18) })

        val info = text("Режим: ARP / neighbor discovery     •     TCP: common ports", 12f, accent, true)
        root.addView(info)
        status = text("Готов к сканированию. Подключитесь к Wi-Fi.", 14f, muted, false).apply { setPadding(0, 18, 0, 14) }
        root.addView(status)

        scanButton = Button(this).apply {
            text = "СКАНИРОВАТЬ СЕТЬ"
            setTextColor(0xFF071B19.toInt())
            setBackgroundColor(accent)
            isAllCaps = false
            textSize = 16f
            setOnClickListener { startScan() }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(-1, 54))
        root.addView(text("ОБНАРУЖЕННЫЕ УСТРОЙСТВА", 12f, muted, true).apply { setPadding(0, 24, 0, 10) })

        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun startScan() {
        scanButton.isEnabled = false
        status.text = "Сканирование…"
        results.removeAllViews()
        ui.execute {
            try {
                val devices = NetworkScanner(applicationContext).scan { message -> runOnUiThread { status.text = message } }
                runOnUiThread {
                    status.text = "Завершено. Устройств: ${devices.size}"
                    if (devices.isEmpty()) addEmpty("Устройства не обнаружены. Некоторые устройства могут блокировать проверки.")
                    devices.forEach { addDevice(it) }
                    scanButton.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = e.message ?: "Ошибка сканирования"; scanButton.isEnabled = true }
            }
        }
    }

    private fun addDevice(d: Device) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(panel)
        }
        card.addView(text(d.ip, 18f, accent, true))
        card.addView(text("MAC: ${d.mac}", 13f, mainText, false))
        card.addView(text("Производитель: ${d.vendor}", 13f, mainText, false))
        card.addView(text("Hostname: ${d.hostname}", 13f, mainText, false))
        card.addView(text("Открытые TCP: ${if (d.openPorts.isEmpty()) "не обнаружены" else d.openPorts.joinToString(", ")}", 13f, mainText, false))
        val lp = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 9 }
        results.addView(card, lp)
    }

    private fun addEmpty(message: String) { results.addView(text(message, 14f, muted, false)) }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.START
    }

    override fun onDestroy() { super.onDestroy(); ui.shutdownNow() }
}
