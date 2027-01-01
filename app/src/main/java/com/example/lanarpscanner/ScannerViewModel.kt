package com.example.lanarpscanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

enum class AppTab(val label: String) {
    SCANNER("Сеть"),
    PING("Ping"),
    PORTS("Порты"),
    SSH("SSH")
}

enum class DeviceFilter(val label: String) {
    ALL("Все"),
    WITH_PORTS("С портами"),
    NAMED("С именем"),
    INFRA("Сетевые / ПК")
}

enum class ScanProtocol(val label: String) {
    TCP("TCP"),
    UDP("UDP")
}

data class LanUiState(
    val networkInfo: NetworkInfo? = null,
    val devices: List<Device> = emptyList(),
    val isScanning: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "Нажмите «Сканировать», чтобы найти устройства в Wi-Fi",
    val errorText: String? = null,
    val arpRestricted: Boolean = false,
    val searchQuery: String = "",
    val filter: DeviceFilter = DeviceFilter.ALL,
    val selectedDeviceIp: String? = null
)

data class PingUiState(
    val host: String = "192.168.1.1",
    val isRunning: Boolean = false,
    val lines: List<String> = emptyList(),
    val sent: Int = 0,
    val received: Int = 0,
    val minMs: Double? = null,
    val avgMs: Double? = null,
    val maxMs: Double? = null
) {
    val lossPercent: Int
        get() = if (sent <= 0) 0 else (((sent - received).coerceAtLeast(0) * 100) / sent)
}

data class PortScanUiState(
    val host: String = "192.168.1.1",
    val startPort: String = "1",
    val endPort: String = "1024",
    val protocol: ScanProtocol = ScanProtocol.TCP,
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val scanned: Int = 0,
    val total: Int = 0,
    val statusText: String = "Выберите пресет или введите диапазон портов",
    val errorText: String? = null,
    val openPorts: List<Int> = emptyList()
)

data class SshUiState(
    val host: String = "192.168.1.1",
    val port: String = "22",
    val username: String = "root",
    val password: String = "",
    val usePrivateKey: Boolean = false,
    val privateKeyPem: String = "",
    val privateKeyPassphrase: String = "",
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val statusText: String = "Введите данные сервера и нажмите «Подключиться»",
    val errorText: String? = null,
    val commandInput: String = "",
    val terminalLines: List<String> = emptyList(),
    val pendingHostKeyPrompt: HostKeyPrompt? = null,
    val trustedHostCount: Int = 0
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
    private val scanner = NetworkScanner(application.applicationContext)
    private val sshManager = SshSessionManager(application.applicationContext)

    private val _activeTab = MutableStateFlow(AppTab.SCANNER)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _lanState = MutableStateFlow(LanUiState())
    val lanState: StateFlow<LanUiState> = _lanState.asStateFlow()

    private val _pingState = MutableStateFlow(PingUiState())
    val pingState: StateFlow<PingUiState> = _pingState.asStateFlow()

    private val _portState = MutableStateFlow(PortScanUiState())
    val portState: StateFlow<PortScanUiState> = _portState.asStateFlow()

    private val _sshState = MutableStateFlow(
        SshUiState(trustedHostCount = sshManager.trustedHostCount())
    )
    val sshState: StateFlow<SshUiState> = _sshState.asStateFlow()

    private val lanCancelled = AtomicBoolean(false)
    private var lanJob: Job? = null

    private val pingRunningFlag = AtomicBoolean(false)
    private val activePingProcess = AtomicReference<Process?>(null)
    private var pingJob: Job? = null

    private val portCancelled = AtomicBoolean(false)
    private var portJob: Job? = null

    private var sshConnectJob: Job? = null

    private val pingTimeRegex = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)

    init {
        refreshNetworkInfo()
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun refreshNetworkInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            val info = scanner.getNetworkInfo()
            _lanState.update { it.copy(networkInfo = info) }
            val gw = info?.gatewayIp
            if (gw != null) {
                _pingState.update { state ->
                    if (state.host == "192.168.1.1") state.copy(host = gw) else state
                }
                _portState.update { state ->
                    if (state.host == "192.168.1.1") state.copy(host = gw) else state
                }
                _sshState.update { state ->
                    if (state.host == "192.168.1.1" && !state.isConnected) state.copy(host = gw) else state
                }
            }
        }
    }

    // --- LAN Scanner Actions ---

    fun startLanScan() {
        if (_lanState.value.isScanning) return
        lanCancelled.set(false)
        _lanState.update {
            it.copy(
                isScanning = true,
                progress = 0.02f,
                devices = emptyList(),
                errorText = null,
                arpRestricted = false,
                statusText = "Определение Wi-Fi подсети…"
            )
        }

        lanJob = viewModelScope.launch(Dispatchers.IO) {
            val deviceMap = linkedMapOf<String, Device>()
            try {
                val finalDevices = scanner.scanNetwork(
                    isCancelled = { lanCancelled.get() },
                    onNetworkInfo = { info ->
                        _lanState.update { it.copy(networkInfo = info) }
                        info.gatewayIp?.let { gw ->
                            _pingState.update { p -> if (p.host == "192.168.1.1") p.copy(host = gw) else p }
                            _portState.update { p -> if (p.host == "192.168.1.1") p.copy(host = gw) else p }
                            _sshState.update { s -> if (s.host == "192.168.1.1" && !s.isConnected) s.copy(host = gw) else s }
                        }
                    },
                    onProgress = { prog ->
                        _lanState.update {
                            it.copy(
                                statusText = prog.stage,
                                progress = prog.progress,
                                arpRestricted = prog.arpRestricted
                            )
                        }
                    },
                    onDeviceUpdate = { device ->
                        val sorted = synchronized(deviceMap) {
                            deviceMap[device.ip] = device
                            deviceMap.values.sortedWith(
                                compareByDescending<Device> { it.isGateway }
                                    .thenByDescending { it.isSelf }
                                    .thenBy { NetworkScanner.ipToLong(it.ip) }
                            )
                        }
                        _lanState.update { it.copy(devices = sorted) }
                    }
                )
                _lanState.update {
                    it.copy(
                        devices = finalDevices,
                        isScanning = false,
                        progress = 1f
                    )
                }
            } catch (e: Exception) {
                _lanState.update {
                    it.copy(
                        isScanning = false,
                        progress = 0f,
                        errorText = e.message ?: "Ошибка сканирования сети",
                        statusText = "Сканирование не выполнено"
                    )
                }
            }
        }
    }

    fun stopLanScan() {
        lanCancelled.set(true)
        _lanState.update { it.copy(statusText = "Остановка сканирования…") }
    }

    fun updateSearchQuery(query: String) {
        _lanState.update { it.copy(searchQuery = query) }
    }

    fun selectFilter(filter: DeviceFilter) {
        _lanState.update { it.copy(filter = filter) }
    }

    fun selectDevice(device: Device?) {
        _lanState.update { it.copy(selectedDeviceIp = device?.ip) }
    }

    fun openPingFor(ip: String) {
        _lanState.update { it.copy(selectedDeviceIp = null) }
        _pingState.update { it.copy(host = ip) }
        _activeTab.value = AppTab.PING
    }

    fun openPortScanFor(ip: String) {
        _lanState.update { it.copy(selectedDeviceIp = null) }
        _portState.update { it.copy(host = ip) }
        _activeTab.value = AppTab.PORTS
    }

    fun openSshFor(ip: String) {
        _lanState.update { it.copy(selectedDeviceIp = null) }
        if (!_sshState.value.isConnected && !_sshState.value.isConnecting) {
            _sshState.update { it.copy(host = ip, errorText = null) }
        }
        _activeTab.value = AppTab.SSH
    }

    // --- Ping Actions ---

    fun updatePingHost(host: String) {
        _pingState.update { it.copy(host = host) }
    }

    fun startPing() {
        val host = _pingState.value.host.trim()
        if (!InputValidation.isValidHost(host)) {
            _pingState.update {
                it.copy(lines = listOf("Некорректный IP или домен: \"$host\""))
            }
            return
        }
        if (_pingState.value.isRunning) return

        pingRunningFlag.set(true)
        _pingState.value = PingUiState(
            host = host,
            isRunning = true,
            lines = listOf("$ ping -c 20 $host")
        )

        pingJob = viewModelScope.launch(Dispatchers.IO) {
            val rtts = mutableListOf<Double>()
            var seqSent = 0
            try {
                val process = ProcessBuilder("/system/bin/ping", "-c", "20", host)
                    .redirectErrorStream(true)
                    .start()
                activePingProcess.set(process)

                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line: String?
                    while (pingRunningFlag.get()) {
                        line = reader.readLine() ?: break
                        val currentLine = line
                        val timeMatch = pingTimeRegex.find(currentLine)
                        if (timeMatch != null) {
                            val ms = timeMatch.groupValues[1].toDoubleOrNull()
                            if (ms != null) {
                                rtts.add(ms)
                                seqSent = maxOf(seqSent + 1, rtts.size)
                            }
                        } else if (currentLine.contains("icmp_seq=", ignoreCase = true) ||
                            currentLine.contains("timeout", ignoreCase = true) ||
                            currentLine.contains("unreachable", ignoreCase = true)
                        ) {
                            seqSent++
                        }

                        val min = rtts.minOrNull()
                        val max = rtts.maxOrNull()
                        val avg = if (rtts.isNotEmpty()) rtts.average() else null

                        _pingState.update { state ->
                            state.copy(
                                lines = state.lines + currentLine,
                                sent = maxOf(seqSent, rtts.size),
                                received = rtts.size,
                                minMs = min,
                                avgMs = avg,
                                maxMs = max
                            )
                        }
                    }
                }

                if (!pingRunningFlag.get()) {
                    process.destroy()
                }
            } catch (e: Exception) {
                if (pingRunningFlag.get()) {
                    _pingState.update { it.copy(lines = it.lines + "Ошибка: ${e.message}") }
                }
            } finally {
                activePingProcess.getAndSet(null)?.destroy()
                val stoppedManually = !pingRunningFlag.getAndSet(false)
                _pingState.update { state ->
                    state.copy(
                        isRunning = false,
                        lines = state.lines + if (stoppedManually) "--- Остановлено пользователем ---" else "--- Завершено ---"
                    )
                }
            }
        }
    }

    fun stopPing() {
        pingRunningFlag.set(false)
        activePingProcess.getAndSet(null)?.destroy()
    }

    // --- Port Scanner Actions ---

    fun updatePortHost(host: String) {
        _portState.update { it.copy(host = host, errorText = null) }
    }

    fun updatePortRange(start: String, end: String) {
        _portState.update { it.copy(startPort = start, endPort = end, errorText = null) }
    }

    fun selectScanProtocol(protocol: ScanProtocol) {
        if (_portState.value.isRunning) return
        _portState.update { it.copy(protocol = protocol, openPorts = emptyList(), errorText = null) }
    }

    fun applyPortPreset(start: Int, end: Int) {
        _portState.update {
            it.copy(
                startPort = start.toString(),
                endPort = end.toString(),
                errorText = null
            )
        }
    }

    fun startPortScan() {
        val state = _portState.value
        if (state.isRunning) return

        val host = state.host.trim()
        val start = state.startPort.trim().toIntOrNull()
        val end = state.endPort.trim().toIntOrNull()

        if (!InputValidation.isValidHost(host)) {
            _portState.update { it.copy(errorText = "Введите корректный IP-адрес или домен") }
            return
        }
        if (!InputValidation.isValidPortRange(start, end)) {
            _portState.update { it.copy(errorText = "Диапазон портов должен быть в пределах 1–65535 (От <= До)") }
            return
        }
        val safeStart = start!!
        val safeEnd = end!!

        portCancelled.set(false)
        val total = safeEnd - safeStart + 1
        _portState.update {
            it.copy(
                isRunning = true,
                progress = 0.01f,
                scanned = 0,
                total = total,
                openPorts = emptyList(),
                errorText = null,
                statusText = "Сканирование ${state.protocol.label} $host ($safeStart–$safeEnd)…"
            )
        }

        portJob = viewModelScope.launch(Dispatchers.IO) {
            val found = mutableListOf<Int>()
            val foundCount = AtomicInteger(0)
            try {
                scanner.scanPorts(
                    host = host,
                    startPort = safeStart,
                    endPort = safeEnd,
                    isCancelled = { portCancelled.get() },
                    onProgress = { done, all ->
                        val frac = (done.toFloat() / all.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val count = foundCount.get()
                        _portState.update {
                            it.copy(
                                scanned = done,
                                total = all,
                                progress = frac,
                                statusText = "Проверено $done из $all · открыто: $count"
                            )
                        }
                    },
                    onOpenPort = { port ->
                        val snapshot = synchronized(found) {
                            found.add(port)
                            found.sorted()
                        }
                        foundCount.set(snapshot.size)
                        _portState.update { it.copy(openPorts = snapshot) }
                    },
                    protocol = state.protocol
                )
                _portState.update { s ->
                    s.copy(
                        isRunning = false,
                        progress = if (portCancelled.get()) s.progress else 1f,
                        statusText = if (portCancelled.get()) {
                            "Остановлено · открытых портов: ${s.openPorts.size}"
                        } else {
                            "Готово · открытых портов: ${s.openPorts.size}"
                        }
                    )
                }
            } catch (e: Exception) {
                _portState.update {
                    it.copy(
                        isRunning = false,
                        errorText = e.message ?: "Не удалось подключиться к $host",
                        statusText = "Ошибка сканирования"
                    )
                }
            }
        }
    }

    fun stopPortScan() {
        portCancelled.set(true)
        _portState.update { it.copy(statusText = "Остановка…") }
    }

    // --- SSH Terminal Actions ---

    fun updateSshHost(host: String) {
        _sshState.update { it.copy(host = host, errorText = null) }
    }

    fun updateSshPort(port: String) {
        _sshState.update { it.copy(port = port.filter(Char::isDigit).take(5), errorText = null) }
    }

    fun updateSshUsername(username: String) {
        _sshState.update { it.copy(username = username, errorText = null) }
    }

    fun updateSshPassword(password: String) {
        _sshState.update { it.copy(password = password, errorText = null) }
    }

    fun toggleSshAuthMode(usePrivateKey: Boolean) {
        _sshState.update { it.copy(usePrivateKey = usePrivateKey, errorText = null) }
    }

    fun updateSshPrivateKey(pem: String) {
        _sshState.update { it.copy(privateKeyPem = pem, errorText = null) }
    }

    fun updateSshPrivateKeyPassphrase(passphrase: String) {
        _sshState.update { it.copy(privateKeyPassphrase = passphrase, errorText = null) }
    }

    fun updateSshCommandInput(cmd: String) {
        _sshState.update { it.copy(commandInput = cmd) }
    }

    fun connectSsh() {
        val state = _sshState.value
        if (state.isConnecting || state.isConnected) return

        val host = state.host.trim()
        val port = state.port.trim().toIntOrNull()
        val user = state.username.trim()

        if (!InputValidation.isValidHost(host)) {
            _sshState.update { it.copy(errorText = "Введите корректный IP-адрес или домен сервера") }
            return
        }
        if (!InputValidation.isValidPort(port)) {
            _sshState.update { it.copy(errorText = "Порт должен быть в диапазоне 1–65535") }
            return
        }
        if (user.isEmpty()) {
            _sshState.update { it.copy(errorText = "Укажите имя пользователя SSH") }
            return
        }
        if (state.usePrivateKey && state.privateKeyPem.isBlank()) {
            _sshState.update { it.copy(errorText = "Вставьте приватный ключ (PEM/OpenSSH)") }
            return
        }

        val safePort = port!!
        _sshState.update {
            it.copy(
                isConnecting = true,
                errorText = null,
                pendingHostKeyPrompt = null,
                statusText = "Подключение к $user@$host:$safePort…",
                terminalLines = it.terminalLines + "--- Подключение к $user@$host:$safePort ---"
            )
        }

        sshConnectJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                sshManager.connect(
                    host = host,
                    port = safePort,
                    username = user,
                    password = state.password,
                    privateKeyPem = if (state.usePrivateKey) state.privateKeyPem else null,
                    privateKeyPassphrase = if (state.usePrivateKey) state.privateKeyPassphrase else null,
                    onOutput = { chunk ->
                        _sshState.update { s ->
                            s.copy(terminalLines = InputValidation.appendTerminalChunk(s.terminalLines, chunk))
                        }
                    },
                    onHostKeyPrompt = { prompt ->
                        _sshState.update { s ->
                            s.copy(
                                pendingHostKeyPrompt = prompt,
                                statusText = if (prompt.isKeyChanged) {
                                    "Внимание: ключ сервера изменился!"
                                } else {
                                    "Подтвердите отпечаток SSH-ключа сервера"
                                }
                            )
                        }
                    },
                    onDisconnected = { reason ->
                        _sshState.update { s ->
                            val msg = reason?.let { "--- Отключено: $it ---" } ?: "--- Сессия завершена ---"
                            s.copy(
                                isConnected = false,
                                isConnecting = false,
                                statusText = reason ?: "Соединение закрыто",
                                terminalLines = s.terminalLines + msg
                            )
                        }
                    }
                )
                _sshState.update { s ->
                    s.copy(
                        isConnecting = false,
                        isConnected = true,
                        pendingHostKeyPrompt = null,
                        trustedHostCount = sshManager.trustedHostCount(),
                        statusText = "Подключено: $user@$host:$safePort"
                    )
                }
            } catch (e: SshSessionManager.HostKeyChangedException) {
                _sshState.update { s ->
                    s.copy(
                        isConnecting = false,
                        isConnected = false,
                        pendingHostKeyPrompt = e.prompt,
                        errorText = "Ключ хоста ${e.prompt.host}:${e.prompt.port} отличается от сохранённого.",
                        statusText = "Подключение отклонено из-за смены ключа"
                    )
                }
            } catch (e: Exception) {
                val msg = e.message?.ifBlank { null } ?: "Не удалось подключиться по SSH"
                _sshState.update { s ->
                    s.copy(
                        isConnecting = false,
                        isConnected = false,
                        pendingHostKeyPrompt = null,
                        errorText = msg,
                        statusText = "Ошибка подключения",
                        terminalLines = s.terminalLines + "Ошибка SSH: $msg"
                    )
                }
            }
        }
    }

    fun answerHostKeyPrompt(accept: Boolean) {
        val prompt = _sshState.value.pendingHostKeyPrompt ?: return
        _sshState.update { it.copy(pendingHostKeyPrompt = null) }
        if (prompt.isKeyChanged) {
            if (accept) {
                sshManager.removeTrustedHost(prompt.host, prompt.port)
                _sshState.update { it.copy(trustedHostCount = sshManager.trustedHostCount()) }
                connectSsh()
            }
        } else {
            sshManager.resolveHostKeyPrompt(accept)
        }
    }

    fun disconnectSsh() {
        sshConnectJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            sshManager.disconnect(notify = false)
            _sshState.update { s ->
                s.copy(
                    isConnecting = false,
                    isConnected = false,
                    pendingHostKeyPrompt = null,
                    statusText = "Отключено пользователем",
                    terminalLines = s.terminalLines + "--- Отключено пользователем ---"
                )
            }
        }
    }

    fun sendSshCommand(overrideCommand: String? = null) {
        val cmd = (overrideCommand ?: _sshState.value.commandInput)
        if (!_sshState.value.isConnected) return
        if (overrideCommand == null) {
            _sshState.update { it.copy(commandInput = "") }
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sshManager.sendCommand(cmd) }
                .onFailure { err ->
                    _sshState.update { s ->
                        s.copy(errorText = "Не удалось отправить команду: ${err.message}")
                    }
                }
        }
    }

    fun sendSshControl(sequence: String) {
        if (!_sshState.value.isConnected) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { sshManager.sendRaw(sequence) }
        }
    }

    fun clearSshTerminal() {
        _sshState.update { it.copy(terminalLines = emptyList()) }
    }

    fun clearTrustedSshHosts() {
        sshManager.clearTrustedHosts()
        _sshState.update {
            it.copy(
                trustedHostCount = 0,
                statusText = "Сохранённые отпечатки SSH-серверов очищены"
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        lanCancelled.set(true)
        portCancelled.set(true)
        stopPing()
        sshManager.disconnect(notify = false)
        lanJob?.cancel()
        pingJob?.cancel()
        portJob?.cancel()
        sshConnectJob?.cancel()
    }
}
