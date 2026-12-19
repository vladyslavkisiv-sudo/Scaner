package com.example.lanarpscanner

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class MainActivity : Activity() {
    private val bg = 0xFF101820.toInt()
    private val panel = 0xFF1B2833.toInt()
    private val panelDark = 0xFF141E26.toInt()
    private val accent = 0xFF55D6BE.toInt()
    private val danger = 0xFFFF6B6B.toInt()
    private val mainText = 0xFFEAF2F5.toInt()
    private val muted = 0xFF9FB0BA.toInt()

    private val worker: ExecutorService = Executors.newFixedThreadPool(4)
    private var lanTask: Future<*>? = null
    private var pingTask: Future<*>? = null
    private var portTask: Future<*>? = null
    private val pingProcess = AtomicReference<Process?>(null)

    private lateinit var screenTitle: TextView
    private lateinit var contentContainer: FrameLayout

    private lateinit var lanView: View
    private lateinit var pingView: View
    private lateinit var portView: View

    private lateinit var lanStatus: TextView
    private lateinit var lanResults: LinearLayout
    private lateinit var lanScanBtn: Button

    private lateinit var pingHostInput: EditText
    private lateinit var pingStartBtn: Button
    private lateinit var pingStopBtn: Button
    private lateinit var pingLog: TextView
    private val pingRunning = AtomicBoolean(false)

    private lateinit var portHostInput: EditText
    private lateinit var portStartInput: EditText
    private lateinit var portEndInput: EditText
    private lateinit var portScanBtn: Button
    private lateinit var portStopBtn: Button
    private lateinit var portStatus: TextView
    private lateinit var portResults: LinearLayout
    private val portRunning = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(14))
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        screenTitle = text("LAN ARP Scanner", 22f, mainText, true)
        titleCol.addView(screenTitle)
        titleCol.addView(text("Локальная сеть · без Root", 12f, muted, false))
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))

        val menuBtn = Button(this).apply {
            text = "☰ Меню"
            setTextColor(0xFF071B19.toInt())
            setBackgroundColor(accent)
            isAllCaps = false
            textSize = 14f
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { showModeMenu(it) }
        }
        topBar.addView(menuBtn, LinearLayout.LayoutParams(-2, dp(44)))
        root.addView(topBar)

        contentContainer = FrameLayout(this)
        root.addView(contentContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        lanView = buildLanView()
        pingView = buildPingView()
        portView = buildPortView()

        contentContainer.addView(lanView)
        contentContainer.addView(pingView)
        contentContainer.addView(portView)

        switchMode(0)
        setContentView(root)
    }

    private fun showModeMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 0, 0, "LAN / ARP-сканер")
        popup.menu.add(0, 1, 1, "Ping (утилита)")
        popup.menu.add(0, 2, 2, "Сканер портов")
        popup.setOnMenuItemClickListener { item ->
            switchMode(item.itemId)
            true
        }
        popup.show()
    }

    private fun switchMode(mode: Int) {
        lanView.visibility = if (mode == 0) View.VISIBLE else View.GONE
        pingView.visibility = if (mode == 1) View.VISIBLE else View.GONE
        portView.visibility = if (mode == 2) View.VISIBLE else View.GONE

        screenTitle.text = when (mode) {
            0 -> "LAN ARP Scanner"
            1 -> "Ping"
            else -> "Сканер портов"
        }
    }

    private fun buildLanView(): View {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        layout.addView(text("Режим: ARP / neighbor discovery • TCP: common ports", 12f, accent, true))
        lanStatus = text("Готов к сканированию. Подключитесь к Wi-Fi.", 14f, muted, false).apply {
            setPadding(0, dp(10), 0, dp(12))
        }
        layout.addView(lanStatus)

        lanScanBtn = primaryButton("СКАНИРОВАТЬ СЕТЬ") { startLanScan() }
        layout.addView(lanScanBtn, LinearLayout.LayoutParams(-1, dp(50)))

        layout.addView(text("ОБНАРУЖЕННЫЕ УСТРОЙСТВА (нажми для выбора)", 11f, muted, true).apply {
            setPadding(0, dp(16), 0, dp(8))
        })

        lanResults = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(lanResults) }
        layout.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return layout
    }

    private fun startLanScan() {
        lanTask?.cancel(true)
        lanScanBtn.isEnabled = false
        lanStatus.text = "Сканирование…"
        lanResults.removeAllViews()
        lanTask = worker.submit {
            try {
                val devices = NetworkScanner(applicationContext).scan { msg ->
                    runOnUiThread { lanStatus.text = msg }
                }
                runOnUiThread {
                    lanStatus.text = "Завершено. Устройств: ${devices.size}"
                    if (devices.isEmpty()) {
                        lanResults.addView(text("Устройства не обнаружены. Некоторые устройства могут блокировать проверки.", 14f, muted, false))
                    }
                    devices.forEach { addDeviceCard(it) }
                    lanScanBtn.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    lanStatus.text = e.message ?: "Ошибка сканирования"
                    lanScanBtn.isEnabled = true
                }
            }
        }
    }

    private fun addDeviceCard(d: Device) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
            setOnClickListener {
                val popup = PopupMenu(this@MainActivity, this)
                popup.menu.add(0, 1, 0, "Отправить Ping на ${d.ip}")
                popup.menu.add(0, 2, 1, "Сканировать порты на ${d.ip}")
                popup.setOnMenuItemClickListener { item ->
                    if (item.itemId == 1) {
                        pingHostInput.setText(d.ip)
                        switchMode(1)
                    } else if (item.itemId == 2) {
                        portHostInput.setText(d.ip)
                        switchMode(2)
                    }
                    true
                }
                popup.show()
            }
        }
        card.addView(text(d.ip, 18f, accent, true))
        card.addView(text("MAC: ${d.mac}", 13f, mainText, false))
        card.addView(text("Производитель: ${d.vendor}", 13f, mainText, false))
        card.addView(text("Hostname: ${d.hostname}", 13f, mainText, false))
        card.addView(text("Открытые TCP: ${if (d.openPorts.isEmpty()) "не обнаружены" else d.openPorts.joinToString(", ")}", 13f, mainText, false))
        val lp = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        lanResults.addView(card, lp)
    }

    private fun buildPingView(): View {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        layout.addView(text("IP-адрес или домен:", 13f, muted, false))
        pingHostInput = inputField("192.168.1.1", InputType.TYPE_CLASS_TEXT)
        layout.addView(pingHostInput, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6); bottomMargin = dp(12) })

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pingStartBtn = primaryButton("СТАРТ PING") { startPing() }
        pingStopBtn = dangerButton("СТОП") { stopPing() }.apply { isEnabled = false }
        btnRow.addView(pingStartBtn, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        btnRow.addView(pingStopBtn, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) })
        layout.addView(btnRow)

        layout.addView(text("РЕЗУЛЬТАТ:", 11f, muted, true).apply { setPadding(0, dp(16), 0, dp(8)) })

        pingLog = text("Нажмите «Старт Ping» для запуска…", 13f, mainText, false).apply {
            setBackgroundColor(panel)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            typeface = Typeface.MONOSPACE
        }
        val scroll = ScrollView(this).apply { addView(pingLog) }
        layout.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return layout
    }

    private fun stopPing() {
        pingRunning.set(false)
        pingProcess.getAndSet(null)?.let { process ->
            runCatching { process.inputStream.close() }
            process.destroy()
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun startPing() {
        val host = pingHostInput.text.toString().trim()
        if (host.isEmpty()) return

        if (pingRunning.get()) return
        pingRunning.set(true)
        pingStartBtn.isEnabled = false
        pingStopBtn.isEnabled = true
        pingLog.text = "Запуск ping $host ...\n"

        pingTask = worker.submit {
            var process: Process? = null
            try {
                val started = ProcessBuilder("/system/bin/ping", "-c", "20", host)
                    .redirectErrorStream(true)
                    .start()
                process = started
                pingProcess.set(started)
                val reader = BufferedReader(InputStreamReader(started.inputStream))
                var line: String? = null
                while (pingRunning.get() && reader.readLine().also { line = it } != null) {
                    val currentLine = line ?: ""
                    runOnUiThread { pingLog.append("$currentLine\n") }
                }
                if (!pingRunning.get()) started.destroy()
            } catch (e: Exception) {
                runOnUiThread { pingLog.append("Ошибка: ${e.message}\n") }
            } finally {
                runCatching { process?.inputStream?.close() }
                pingProcess.set(null)
                pingRunning.set(false)
                runOnUiThread {
                    pingStartBtn.isEnabled = true
                    pingStopBtn.isEnabled = false
                    pingLog.append("\n--- Готово ---")
                }
            }
        }
    }

    private fun buildPortView(): View {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        layout.addView(text("Целевой IP-адрес:", 13f, muted, false))
        portHostInput = inputField("192.168.1.1", InputType.TYPE_CLASS_TEXT)
        layout.addView(portHostInput, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(6); bottomMargin = dp(10) })

        val rangeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        portStartInput = inputField("1", InputType.TYPE_CLASS_NUMBER)
        portEndInput = inputField("1024", InputType.TYPE_CLASS_NUMBER)
        rangeRow.addView(portStartInput, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        rangeRow.addView(portEndInput, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) })
        layout.addView(text("Диапазон портов (От / До):", 13f, muted, false))
        layout.addView(rangeRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(12) })

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        portScanBtn = primaryButton("СКАНИРОВАТЬ ПОРТЫ") { startPortScan() }
        portStopBtn = dangerButton("СТОП") { portRunning.set(false); portTask?.cancel(true) }.apply { isEnabled = false }
        btnRow.addView(portScanBtn, LinearLayout.LayoutParams(0, dp(48), 2f).apply { rightMargin = dp(6) })
        btnRow.addView(portStopBtn, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) })
        layout.addView(btnRow)

        portStatus = text("Готов к сканированию портов.", 13f, muted, false).apply { setPadding(0, dp(12), 0, dp(8)) }
        layout.addView(portStatus)

        portResults = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(portResults) }
        layout.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return layout
    }

    private fun startPortScan() {
        val host = portHostInput.text.toString().trim()
        val startPort = portStartInput.text.toString().toIntOrNull()
        val endPort = portEndInput.text.toString().toIntOrNull()
        if (host.isBlank() || startPort == null || endPort == null ||
            startPort !in 1..65535 || endPort !in startPort..65535) {
            portStatus.text = "Введите адрес и корректный диапазон портов (1–65535)."
            return
        }
        if (portRunning.get()) return
        portRunning.set(true)
        portScanBtn.isEnabled = false
        portStopBtn.isEnabled = true
        portResults.removeAllViews()
        portStatus.text = "Сканирование $host ($startPort–$endPort)..."

        portTask = worker.submit {
            var openCount = 0
            try {
                NetworkScanner(applicationContext).scanPorts(
                    host, startPort, endPort,
                    cancelled = { !portRunning.get() || Thread.currentThread().isInterrupted },
                    onProgress = { done, total ->
                        runOnUiThread { portStatus.text = "Проверено: $done / $total · открыто: $openCount" }
                    },
                    onOpen = { foundPort ->
                        openCount++
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                val row = text("• Порт $foundPort — ОТКРЫТ", 15f, accent, true).apply {
                                    setBackgroundColor(panel)
                                    setPadding(dp(12), dp(10), dp(12), dp(10))
                                }
                                portResults.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
                            }
                        }
                    }
                )
            } catch (e: Exception) {
                runOnUiThread { portStatus.text = "Ошибка: ${e.message ?: "сканирование прервано"}" }
            } finally {
                portRunning.set(false)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        portStatus.text = if (openCount > 0) "Завершено. Открытых портов: $openCount" else "Завершено. Открытых портов не найдено."
                        portScanBtn.isEnabled = true
                        portStopBtn.isEnabled = false
                    }
                }
            }
        }
    }

    private fun primaryButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(0xFF071B19.toInt())
        setBackgroundColor(accent)
        isAllCaps = false
        textSize = 14f
        setOnClickListener { onClick() }
    }

    private fun dangerButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(mainText)
        setBackgroundColor(danger)
        isAllCaps = false
        textSize = 14f
        setOnClickListener { onClick() }
    }

    private fun inputField(defaultValue: String, type: Int) = EditText(this).apply {
        setText(defaultValue)
        inputType = type
        setTextColor(mainText)
        setHintTextColor(muted)
        setBackgroundColor(panelDark)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        textSize = 15f
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.START
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    override fun onDestroy() {
        super.onDestroy()
        stopPing()
        portRunning.set(false)
        lanTask?.cancel(true)
        pingTask?.cancel(true)
        portTask?.cancel(true)
        worker.shutdownNow()
    }
}
