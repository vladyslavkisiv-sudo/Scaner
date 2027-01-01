package com.example.lanarpscanner

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class NetworkScanner(private val context: Context) {

    private val fastDiscoveryPorts = listOf(80, 443, 445, 135, 22, 62078, 5353)

    @Suppress("DEPRECATION")
    fun getNetworkInfo(): NetworkInfo? {
        val connectivity = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (connectivity != null) {
            val active = connectivity.activeNetwork
            val wifiNetwork = sequenceOf(active)
                .filterNotNull()
                .plus(connectivity.allNetworks.asSequence())
                .distinct()
                .firstOrNull { net ->
                    val caps = connectivity.getNetworkCapabilities(net)
                    caps != null && (
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                        )
                }

            if (wifiNetwork != null) {
                val props = connectivity.getLinkProperties(wifiNetwork)
                val ipv4Link = props?.linkAddresses?.firstOrNull { addr ->
                    val ip = addr.address
                    ip is Inet4Address && !ip.isLoopbackAddress && !ip.isLinkLocalAddress
                }
                if (ipv4Link != null && props != null) {
                    val ipAddr = ipv4Link.address as Inet4Address
                    val localIp = ipAddr.hostAddress ?: return null
                    val prefix = ipv4Link.prefixLength.coerceIn(8, 30)
                    val gatewayIp = props.routes
                        .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                        ?.gateway
                        ?.hostAddress
                    val dnsServers = props.dnsServers
                        .filterIsInstance<Inet4Address>()
                        .mapNotNull { it.hostAddress }
                        .distinct()

                    return buildNetworkInfo(
                        localIp = localIp,
                        prefixLength = prefix,
                        gatewayIp = gatewayIp,
                        dnsServers = dnsServers,
                        interfaceName = props.interfaceName
                    )
                }
            }
        }

        // Fallback via NetworkInterface if ConnectivityManager did not return a Wi-Fi LinkAddress
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidate = interfaces
                .filter { it.isUp && !it.isLoopback }
                .sortedByDescending { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 1 else 0 }
                .firstNotNullOfOrNull { nif ->
                    nif.interfaceAddresses.firstOrNull { ia ->
                        val a = ia.address
                        a is Inet4Address && !a.isLoopbackAddress && !a.isLinkLocalAddress
                    }?.let { nif.name to it }
                } ?: return@runCatching null

            val localIp = candidate.second.address.hostAddress ?: return@runCatching null
            val prefix = candidate.second.networkPrefixLength.toInt().coerceIn(8, 30)
            buildNetworkInfo(
                localIp = localIp,
                prefixLength = prefix,
                gatewayIp = null,
                dnsServers = emptyList(),
                interfaceName = candidate.first
            )
        }.getOrNull()
    }

    private fun buildNetworkInfo(
        localIp: String,
        prefixLength: Int,
        gatewayIp: String?,
        dnsServers: List<String>,
        interfaceName: String?
    ): NetworkInfo {
        val localLong = ipToLong(localIp)
        val mask = (0xFFFFFFFFL shl (32 - prefixLength)) and 0xFFFFFFFFL
        val network = localLong and mask
        val broadcast = network or (mask xor 0xFFFFFFFFL)

        // Cap very large corporate/public subnets (e.g. /16) to the local /24 segment around this device
        val isSegmented = prefixLength < 22
        val (scanStart, scanEnd, scanCidr) = if (isSegmented) {
            val local24Net = localLong and 0xFFFFFF00L
            val local24Bcast = local24Net or 0xFFL
            Triple(local24Net + 1L, local24Bcast - 1L, "${longToIp(local24Net)}/24")
        } else {
            Triple(network + 1L, broadcast - 1L, "${longToIp(network)}/$prefixLength")
        }

        val resolvedGateway = gatewayIp?.takeIf { it != "0.0.0.0" } ?: longToIp(network + 1L)
        val hostCount = ((scanEnd - scanStart) + 1L).coerceAtLeast(0L).toInt()

        return NetworkInfo(
            localIp = localIp,
            prefixLength = prefixLength,
            subnetCidr = "${longToIp(network)}/$prefixLength",
            scanCidr = scanCidr,
            networkAddress = network,
            broadcastAddress = broadcast,
            scanStartAddress = scanStart,
            scanEndAddress = scanEnd,
            gatewayIp = resolvedGateway,
            dnsServers = dnsServers,
            interfaceName = interfaceName,
            hostCount = hostCount,
            isSegmented = isSegmented
        )
    }

    fun scanNetwork(
        isCancelled: () -> Boolean,
        onNetworkInfo: (NetworkInfo) -> Unit,
        onProgress: (ScanProgress) -> Unit,
        onDeviceUpdate: (Device) -> Unit
    ): List<Device> {
        val info = getNetworkInfo()
            ?: throw IllegalStateException("Wi-Fi не подключён или IPv4-адрес не получен.")
        onNetworkInfo(info)

        val devicesMap = ConcurrentHashMap<String, Device>()
        val localModel = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
            .joinToString(" ")
            .trim()
            .ifBlank { "Android" }

        // Immediately emit this device
        val selfDevice = Device(
            ip = info.localIp,
            mac = readSelfMac(info.interfaceName),
            macSource = "Локальный интерфейс",
            vendor = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            hostname = localModel,
            friendlyName = localModel,
            latencyMs = 0,
            deviceType = DeviceType.THIS_DEVICE,
            isSelf = true,
            sources = setOf(DiscoverySource.SELF),
            enriched = true
        )
        devicesMap[info.localIp] = selfDevice
        onDeviceUpdate(selfDevice)

        val scanLabel = if (info.isSegmented) {
            "Подсеть ${info.subnetCidr} (сегмент ${info.scanCidr})"
        } else {
            "Подсеть ${info.scanCidr}"
        }
        onProgress(ScanProgress("$scanLabel — запуск mDNS, SSDP и поиска узлов…", 0.05f, devicesMap.size))

        val pool = Executors.newFixedThreadPool(48)
        val auxPool = Executors.newFixedThreadPool(2)

        try {
            // Start passive/multicast mDNS + SSDP in parallel with active host sweep
            val mdnsFuture = auxPool.submit(Callable {
                ProtocolProbes.discoverMdns(context, durationMs = 2000L, isCancelled = isCancelled)
            })
            val ssdpFuture = auxPool.submit(Callable {
                ProtocolProbes.discoverSsdp(context, durationMs = 1800L, isCancelled = isCancelled)
            })

            val targets = (info.scanStartAddress..info.scanEndAddress)
                .map(::longToIp)
                .filter { it != info.localIp }
                .toMutableList()
            if (info.gatewayIp != null && info.gatewayIp != info.localIp && info.gatewayIp !in targets) {
                targets.add(0, info.gatewayIp)
            }

            val totalTargets = targets.size.coerceAtLeast(1)
            val checked = AtomicInteger(0)
            val responsiveMeta = ConcurrentHashMap<String, ProbeHit>()

            val probeTasks = targets.map { ip ->
                Callable {
                    if (isCancelled()) return@Callable null
                    val hit = probeHostAlive(ip, isCancelled)
                    val done = checked.incrementAndGet()
                    if (hit != null) {
                        responsiveMeta[ip] = hit
                        val isGw = ip == info.gatewayIp
                        val initial = Device(
                            ip = ip,
                            latencyMs = hit.latencyMs,
                            openPorts = hit.openPorts.sorted(),
                            isGateway = isGw,
                            deviceType = if (isGw) DeviceType.ROUTER else DeviceType.UNKNOWN,
                            sources = hit.sources
                        )
                        devicesMap[ip] = initial
                        onDeviceUpdate(initial)
                    }
                    if (done % 12 == 0 || done == totalTargets) {
                        val frac = 0.08f + 0.48f * (done.toFloat() / totalTargets)
                        onProgress(ScanProgress("Поиск узлов: $done / $totalTargets…", frac, devicesMap.size))
                    }
                    hit
                }
            }

            val futures = probeTasks.map { pool.submit(it) }
            for (f in futures) {
                if (isCancelled()) break
                runCatching { f.get() }
            }

            if (isCancelled()) return sortedDevices(devicesMap)

            onProgress(ScanProgress("Сбор mDNS, SSDP и ARP-таблицы…", 0.60f, devicesMap.size))
            val mdnsResults = runCatching { mdnsFuture.get() }.getOrDefault(emptyMap())
            val ssdpResults = runCatching { ssdpFuture.get() }.getOrDefault(emptyMap())

            Thread.sleep(150)
            val (arpEntries, arpRestricted) = readNeighborTable()

            // Merge all IPs discovered by any protocol
            val allCandidateIps = linkedSetOf<String>()
            allCandidateIps.addAll(responsiveMeta.keys)
            info.gatewayIp?.takeIf { it != info.localIp }?.let { allCandidateIps.add(it) }
            allCandidateIps.addAll(mdnsResults.keys.filter { it != info.localIp && isInNetwork(it, info) })
            allCandidateIps.addAll(ssdpResults.keys.filter { it != info.localIp && isInNetwork(it, info) })
            allCandidateIps.addAll(arpEntries.keys.filter { it != info.localIp && isInNetwork(it, info) })

            val enrichTotal = allCandidateIps.size.coerceAtLeast(1)
            val enrichedCount = AtomicInteger(0)
            onProgress(
                ScanProgress(
                    stage = "Анализ ${allCandidateIps.size} узлов (NetBIOS, DNS, порты)…",
                    progress = 0.65f,
                    foundCount = allCandidateIps.size + 1,
                    arpRestricted = arpRestricted
                )
            )

            val localDnsTargets = buildList {
                info.gatewayIp?.let { add(it) }
                addAll(info.dnsServers.filter { isPrivateIp(it) })
            }.distinct()

            val enrichTasks = allCandidateIps.map { ip ->
                Callable {
                    if (isCancelled()) return@Callable null
                    val device = enrichDevice(
                        ip = ip,
                        info = info,
                        hit = responsiveMeta[ip],
                        arpMac = arpEntries[ip],
                        mdns = mdnsResults[ip],
                        ssdp = ssdpResults[ip],
                        localDnsTargets = localDnsTargets,
                        isCancelled = isCancelled
                    )
                    devicesMap[ip] = device
                    onDeviceUpdate(device)
                    val done = enrichedCount.incrementAndGet()
                    val frac = 0.65f + 0.34f * (done.toFloat() / enrichTotal)
                    onProgress(
                        ScanProgress(
                            stage = "Определение имён и портов: $done / $enrichTotal…",
                            progress = frac,
                            foundCount = devicesMap.size,
                            arpRestricted = arpRestricted
                        )
                    )
                    device
                }
            }

            val enrichFutures = enrichTasks.map { pool.submit(it) }
            for (f in enrichFutures) {
                if (isCancelled()) break
                runCatching { f.get() }
            }

            val finalList = sortedDevices(devicesMap)
            onProgress(
                ScanProgress(
                    stage = if (isCancelled()) "Сканирование остановлено" else "Готово · найдено устройств: ${finalList.size}",
                    progress = 1f,
                    foundCount = finalList.size,
                    arpRestricted = arpRestricted
                )
            )
            return finalList
        } finally {
            pool.shutdownNow()
            auxPool.shutdownNow()
        }
    }

    private fun enrichDevice(
        ip: String,
        info: NetworkInfo,
        hit: ProbeHit?,
        arpMac: String?,
        mdns: MdnsHostInfo?,
        ssdp: SsdpHostInfo?,
        localDnsTargets: List<String>,
        isCancelled: () -> Boolean
    ): Device {
        val sources = mutableSetOf<DiscoverySource>()
        hit?.sources?.let { sources.addAll(it) }
        if (arpMac != null) sources.add(DiscoverySource.ARP)
        if (mdns != null) sources.add(DiscoverySource.MDNS)
        if (ssdp != null) sources.add(DiscoverySource.SSDP)

        // 1. NetBIOS probe (gives BOTH Windows/NAS/Printer Hostname AND MAC!)
        val netbios = if (!isCancelled()) ProtocolProbes.probeNetBios(ip, timeoutMs = 320) else null
        if (netbios != null) sources.add(DiscoverySource.NETBIOS)

        // 2. Hostname cascade: NetBIOS -> mDNS -> Direct Gateway DNS PTR -> mDNS Reverse PTR -> Java canonicalHostName
        var hostname: String? = netbios?.hostname ?: mdns?.hostname
        if (hostname == null && !isCancelled()) {
            for (dns in localDnsTargets) {
                val ptr = ProtocolProbes.queryDnsPtr(ip, dns, timeoutMs = 300)
                if (ptr != null) {
                    hostname = ptr
                    sources.add(DiscoverySource.DNS)
                    break
                }
            }
        }
        if (hostname == null && !isCancelled()) {
            val mdnsPtr = ProtocolProbes.queryMdnsReversePtr(ip, timeoutMs = 260)
            if (mdnsPtr != null) {
                hostname = mdnsPtr
                sources.add(DiscoverySource.MDNS)
            }
        }
        if (hostname == null && !isCancelled()) {
            val sysHost = runCatching { InetAddress.getByName(ip).canonicalHostName }.getOrNull()
                ?.trim()?.trimEnd('.')
                ?.takeIf { it != ip && !it.endsWith(".in-addr.arpa", ignoreCase = true) }
            if (sysHost != null) {
                hostname = sysHost.removeSuffix(".local").removeSuffix(".lan")
                sources.add(DiscoverySource.DNS)
            }
        }

        // 3. MAC address cascade: ARP/Neighbor -> NetBIOS Unit ID -> mDNS TXT -> SSDP UDN
        val (mac, macSource) = when {
            arpMac != null -> arpMac to "ARP"
            netbios?.mac != null -> netbios.mac to "NetBIOS"
            mdns?.mac != null -> mdns.mac to "mDNS"
            ssdp?.mac != null -> ssdp.mac to "SSDP"
            else -> null to null
        }

        // 4. Open common TCP ports
        val openPorts = mutableSetOf<Int>()
        hit?.openPorts?.let { openPorts.addAll(it) }
        for (port in PortCatalog.commonScanPorts) {
            if (isCancelled()) break
            if (port in openPorts) continue
            if (tryConnect(ip, port, timeoutMs = 150)) {
                openPorts.add(port)
                sources.add(DiscoverySource.TCP)
            }
        }

        // 5. HTTP banner / HTML <title> if a web port is open
        val httpPort = listOf(80, 8080, 8000, 8123).firstOrNull { it in openPorts }
        val httpBanner = if (httpPort != null && !isCancelled()) {
            ProtocolProbes.probeHttpBanner(ip, httpPort, timeoutMs = 420)
        } else {
            null
        }
        if (httpBanner != null) sources.add(DiscoverySource.HTTP)

        // 6. Friendly name, model & vendor synthesis
        val friendlyName = ssdp?.friendlyName
            ?: mdns?.friendlyName
            ?: httpBanner?.title

        val modelParts = listOfNotNull(
            ssdp?.manufacturer?.takeIf { m -> ssdp.modelName?.contains(m, ignoreCase = true) != true },
            ssdp?.modelName,
            mdns?.modelInfo,
            httpBanner?.server?.takeIf { ssdp?.modelName == null && mdns?.modelInfo == null }
        ).distinct()
        val modelInfo = modelParts.joinToString(" · ").ifBlank { null }

        val isRandomized = OuiDatabase.isLocallyAdministered(mac)
        val ssdpManufacturer = ssdp?.manufacturer?.takeIf { it.isNotBlank() }
        val vendor = when {
            mac != null -> OuiDatabase.lookupVendor(mac)
            ssdpManufacturer != null -> ssdpManufacturer
            else -> inferVendorFromMetadata(hostname, friendlyName, modelInfo, openPorts, mdns?.services.orEmpty())
        }

        val isGateway = ip == info.gatewayIp
        val services = buildList {
            mdns?.services?.let { addAll(it) }
            if (netbios?.workgroup != null) add("WG: ${netbios.workgroup}")
        }.distinct()

        val deviceType = classifyDevice(
            isGateway = isGateway,
            vendor = vendor,
            hostname = hostname,
            friendlyName = friendlyName,
            modelInfo = modelInfo,
            openPorts = openPorts,
            services = services,
            hasNetBios = netbios != null,
            isRandomizedMac = isRandomized
        )

        return Device(
            ip = ip,
            mac = mac,
            macSource = macSource,
            isRandomizedMac = isRandomized,
            vendor = vendor,
            hostname = hostname,
            friendlyName = friendlyName,
            modelInfo = modelInfo,
            openPorts = openPorts.sorted(),
            latencyMs = hit?.latencyMs,
            deviceType = deviceType,
            isGateway = isGateway,
            isSelf = false,
            sources = sources,
            services = services,
            enriched = true
        )
    }

    /**
     * Fast concurrent TCP/UDP port scanner with bounded batches and clean cancellation.
     */
    fun scanPorts(
        host: String,
        startPort: Int,
        endPort: Int,
        isCancelled: () -> Boolean,
        onProgress: (scanned: Int, total: Int) -> Unit,
        onOpenPort: (Int) -> Unit,
        protocol: ScanProtocol = ScanProtocol.TCP
    ) {
        require(startPort in 1..65535 && endPort in startPort..65535) {
            "Некорректный диапазон портов (допустимо 1–65535)"
        }
        // Resolve host once upfront so 1000+ sockets don't repeat DNS lookups
        val resolvedAddress = InetAddress.getByName(host)
        val total = endPort - startPort + 1
        val pool = Executors.newFixedThreadPool(64)
        var completed = 0

        try {
            for (batchStart in startPort..endPort step 128) {
                if (isCancelled() || Thread.currentThread().isInterrupted) break
                val batchEnd = minOf(batchStart + 127, endPort)
                val tasks = (batchStart..batchEnd).map { port ->
                    Callable {
                        if (isCancelled() || Thread.currentThread().isInterrupted) return@Callable null
                        if (protocol == ScanProtocol.TCP) {
                            if (tryConnectAddress(resolvedAddress, port, timeoutMs = 260)) port else null
                        } else {
                            probeUdp(resolvedAddress, port, timeoutMs = 450)
                        }
                    }
                }
                val futures = pool.invokeAll(tasks)
                for (future in futures) {
                    if (isCancelled() || Thread.currentThread().isInterrupted) break
                    val open = runCatching { future.get() }.getOrNull()
                    completed++
                    if (open != null) onOpenPort(open)
                }
                onProgress(completed, total)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun probeUdp(address: InetAddress, port: Int, timeoutMs: Int): Int? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val payload = when (port) {
                53 -> byteArrayOf(
                    0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                    0x07, 0x65, 0x78, 0x61, 0x6d, 0x70, 0x6c, 0x65,
                    0x03, 0x63, 0x6f, 0x6d, 0x00, 0x00, 0x01, 0x00, 0x01
                )
                123 -> ByteArray(48).apply { this[0] = 0x1B }
                else -> byteArrayOf(0x00)
            }
            socket.send(DatagramPacket(payload, payload.size, address, port))
            val buf = ByteArray(2048)
            val response = DatagramPacket(buf, buf.size)
            socket.receive(response)
            port
        }
    }.getOrNull()

    private data class ProbeHit(
        val latencyMs: Int,
        val openPorts: Set<Int>,
        val sources: Set<DiscoverySource>
    )

    /**
     * Checks whether a host is alive via ICMP reachability OR TCP SYN/RST response.
     * Treating ECONNREFUSED (TCP RST) as alive allows detecting phones and firewalled PCs
     * that ignore ICMP and keep ports closed!
     */
    private fun probeHostAlive(ip: String, isCancelled: () -> Boolean): ProbeHit? {
        val startNanos = System.nanoTime()
        val openPorts = mutableSetOf<Int>()
        val sources = mutableSetOf<DiscoverySource>()

        val reachable = runCatching { InetAddress.getByName(ip).isReachable(160) }.getOrDefault(false)
        if (reachable) {
            sources.add(DiscoverySource.ICMP)
            val ms = ((System.nanoTime() - startNanos) / 1_000_000L).toInt().coerceAtLeast(1)
            return ProbeHit(latencyMs = ms, openPorts = openPorts, sources = sources)
        }

        for (port in fastDiscoveryPorts) {
            if (isCancelled()) return null
            val t0 = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 130)
                    openPorts.add(port)
                    sources.add(DiscoverySource.TCP)
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).toInt().coerceAtLeast(1)
                    return ProbeHit(latencyMs = ms, openPorts = openPorts, sources = sources)
                }
            } catch (e: ConnectException) {
                val msg = e.message?.lowercase().orEmpty()
                if ("refused" in msg || "econnrefused" in msg) {
                    // TCP RST received -> host is definitely alive on the LAN!
                    sources.add(DiscoverySource.TCP)
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).toInt().coerceAtLeast(1)
                    return ProbeHit(latencyMs = ms, openPorts = openPorts, sources = sources)
                }
            } catch (_: Exception) {
                // timeout / host unreachable
            }
        }
        return null
    }

    private fun readNeighborTable(): Pair<Map<String, String>, Boolean> {
        val result = mutableMapOf<String, String>()
        var procDenied = false

        // 1. Try /proc/net/arp (works on Android 8-9 and rooted/custom ROMs)
        try {
            val file = File("/proc/net/arp")
            if (file.canRead()) {
                file.forEachLine { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4 && parts[0].matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) {
                        val mac = OuiDatabase.normalizeMac(parts[3])
                        if (mac != null) result[parts[0]] = mac
                    }
                }
            } else {
                procDenied = true
            }
        } catch (_: Exception) {
            procDenied = true
        }

        // 2. Fallback to `ip neigh show` (works on Android 10 and some vendor builds)
        var ipNeighDenied = false
        if (result.isEmpty()) {
            try {
                val process = ProcessBuilder("/system/bin/ip", "neigh", "show")
                    .redirectErrorStream(true)
                    .start()
                val finished = process.waitFor(2, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    ipNeighDenied = true
                } else {
                    val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                    val exitCode = process.exitValue()
                    if (exitCode != 0 || output.contains("Permission denied", ignoreCase = true)) {
                        ipNeighDenied = true
                    }
                    val lineRegex = Regex("""(\d+\.\d+\.\d+\.\d+)\s+.*lladdr\s+([0-9a-fA-F:]{17})""")
                    for (line in output.lines()) {
                        val m = lineRegex.find(line) ?: continue
                        val mac = OuiDatabase.normalizeMac(m.groupValues[2])
                        if (mac != null) result[m.groupValues[1]] = mac
                    }
                }
            } catch (_: Exception) {
                ipNeighDenied = true
            }
        }

        val restricted = result.isEmpty() && (procDenied || ipNeighDenied || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        return result to restricted
    }

    private fun readSelfMac(interfaceName: String?): String? = runCatching {
        val nif = if (interfaceName != null) {
            NetworkInterface.getByName(interfaceName)
        } else {
            NetworkInterface.getByName("wlan0")
        }
        val hw = nif?.hardwareAddress ?: return@runCatching null
        if (hw.size != 6) return@runCatching null
        val raw = hw.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
        OuiDatabase.normalizeMac(raw)?.takeIf { it != "02:00:00:00:00:00" }
    }.getOrNull()

    private fun tryConnect(ip: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), timeoutMs) }
        true
    } catch (_: Exception) {
        false
    }

    private fun tryConnectAddress(address: InetAddress, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(address, port), timeoutMs) }
        true
    } catch (_: Exception) {
        false
    }

    private fun inferVendorFromMetadata(
        hostname: String?,
        friendlyName: String?,
        modelInfo: String?,
        openPorts: Set<Int>,
        services: Set<String>
    ): String {
        val text = listOfNotNull(hostname, friendlyName, modelInfo).joinToString(" ").lowercase()
        return when {
            62078 in openPorts || "AirPlay" in services || "Apple" in services || "iphone" in text || "ipad" in text || "macbook" in text -> "Apple"
            "samsung" in text || "galaxy" in text -> "Samsung"
            "xiaomi" in text || "redmi" in text || "poco" in text || "mi-" in text -> "Xiaomi"
            "huawei" in text || "honor" in text -> "Huawei"
            "pixel" in text || "chromecast" in text || "Chromecast" in services -> "Google"
            "keenetic" in text -> "Keenetic"
            "tp-link" in text || "archer" in text || "deco" in text -> "TP-Link"
            "mikrotik" in text || "routeros" in text -> "MikroTik"
            "asus" in text -> "ASUS"
            "synology" in text -> "Synology"
            "sony" in text || "playstation" in text || "bravia" in text -> "Sony"
            "lg" in text || "webos" in text -> "LG"
            "esp" in text || "ESPHome" in services -> "Espressif / IoT"
            "raspberry" in text -> "Raspberry Pi"
            "windows" in text || "desktop-" in text || "laptop-" in text -> "Windows PC"
            else -> "Не определён"
        }
    }

    private fun classifyDevice(
        isGateway: Boolean,
        vendor: String,
        hostname: String?,
        friendlyName: String?,
        modelInfo: String?,
        openPorts: Set<Int>,
        services: List<String>,
        hasNetBios: Boolean,
        isRandomizedMac: Boolean
    ): DeviceType {
        if (isGateway) return DeviceType.ROUTER
        val text = listOfNotNull(vendor, hostname, friendlyName, modelInfo).joinToString(" ").lowercase()
        return when {
            631 in openPorts || 9100 in openPorts || "Принтер" in services || "printer" in text || "epson" in text || "brother" in text || "canon" in text ->
                DeviceType.PRINTER
            "Chromecast" in services || "Android TV" in services || 8008 in openPorts || "tv" in text || "bravia" in text || "webos" in text || "roku" in text || "sonos" in text ->
                DeviceType.TV_MEDIA
            62078 in openPorts || "Apple" in services || "AirPlay" in services || vendor == "Apple" || "iphone" in text || "ipad" in text || "macbook" in text ->
                DeviceType.APPLE
            3389 in openPorts || 445 in openPorts || 135 in openPorts || hasNetBios || "desktop-" in text || "laptop-" in text || "windows" in text ->
                DeviceType.PC
            5555 in openPorts || "android" in text || "galaxy" in text || "pixel" in text || "redmi" in text || "poco" in text || isRandomizedMac ->
                DeviceType.PHONE
            22 in openPorts || 8123 in openPorts || 1883 in openPorts || 554 in openPorts || 5000 in openPorts || "ESPHome" in services || "synology" in text || "raspberry" in text ->
                DeviceType.SERVER_IOT
            53 in openPorts && (80 in openPorts || 443 in openPorts) ->
                DeviceType.ROUTER
            else -> DeviceType.UNKNOWN
        }
    }

    private fun isInNetwork(ip: String, info: NetworkInfo): Boolean {
        val v = runCatching { ipToLong(ip) }.getOrNull() ?: return false
        return v > info.networkAddress && v < info.broadcastAddress
    }

    private fun isPrivateIp(ip: String): Boolean =
        ip.startsWith("192.168.") || ip.startsWith("10.") ||
            (ip.startsWith("172.") && (ip.split('.').getOrNull(1)?.toIntOrNull() ?: -1) in 16..31)

    private fun sortedDevices(map: Map<String, Device>): List<Device> =
        map.values.sortedWith(
            compareByDescending<Device> { it.isGateway }
                .thenByDescending { it.isSelf }
                .thenBy { ipToLong(it.ip) }
        )

    companion object {
        fun ipToLong(ip: String): Long =
            ip.split('.').fold(0L) { acc, part -> (acc shl 8) or (part.toLongOrNull() ?: 0L) }

        fun longToIp(value: Long): String =
            listOf(24, 16, 8, 0).joinToString(".") { ((value shr it) and 0xFFL).toString() }
    }
}
