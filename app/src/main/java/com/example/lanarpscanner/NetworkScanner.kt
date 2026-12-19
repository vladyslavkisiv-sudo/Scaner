package com.example.lanarpscanner

import android.content.Context
import android.net.wifi.WifiManager
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Rootless LAN discovery. Android resolves neighbors through normal IP traffic;
 * this does not inject raw Ethernet ARP frames.
 */
class NetworkScanner(private val context: Context) {
    private val commonPorts = listOf(21, 22, 23, 25, 53, 80, 110, 139, 443, 445, 554, 631, 993, 995, 3389, 8080, 8443)

    fun scan(onProgress: (String) -> Unit): List<Device> {
        val subnet = getLocalSubnet()
            ?: throw IllegalStateException("Не удалось определить IPv4-подсеть Wi-Fi. Проверьте подключение.")
        val addressSlots = 1L shl (32 - subnet.prefix)
        val hostShift = (subnet.prefix / 8) * 8
        val count = addressSlots - 2L
        if (count !in 1L..4094L) {
            throw IllegalStateException("Подсеть содержит $count адресов. Для безопасности сканирование ограничено 4094 узлами.")
        }

        val hosts = (1L until addressSlots)
            .map { subnet.network + (it shl hostShift) }
            .filter { it != subnet.local }
            .map(::longToIp)
        onProgress("Подсеть ${longToIp(subnet.network)}/${subnet.prefix}: проверка ${hosts.size} адресов…")

        val pool = Executors.newFixedThreadPool(64)
        try {
            val probeTasks = hosts.map { ip -> Callable {
                val reachable = runCatching { InetAddress.getByName(ip).isReachable(250) }.getOrDefault(false) ||
                    tryConnect(ip, 80, 250) || tryConnect(ip, 443, 250) || tryConnect(ip, 22, 250)
                if (reachable) ip else null
            } }
            val responsive = pool.invokeAll(probeTasks).mapNotNull {
                runCatching { it.get() }.getOrNull()
            }.toMutableSet()

            Thread.sleep(200)
            val arp = readArpTable()
            responsive.addAll(arp.keys.filter { ip ->
                val value = ipToLong(ip)
                value > subnet.network && value < subnet.broadcast && value != subnet.local
            })
            onProgress("Найдено узлов: ${responsive.size}. Проверка служб…")

            val deviceTasks = responsive.map { ip -> Callable {
                val mac = arp[ip] ?: "—"
                val ports = commonPorts.filter { tryConnect(ip, it, 250) }
                val hostname = runCatching { InetAddress.getByName(ip).canonicalHostName }
                    .getOrNull()?.takeIf { it != ip && !it.endsWith(".in-addr.arpa") } ?: "—"
                Device(ip, mac, vendorFor(mac), hostname, ports)
            } }
            return pool.invokeAll(deviceTasks).mapNotNull { runCatching { it.get() }.getOrNull() }
                .sortedBy { ipToLong(it.ip) }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Concurrent TCP connect scan with bounded workers and cancellation. */
    fun scanPorts(
        host: String,
        startPort: Int,
        endPort: Int,
        cancelled: () -> Boolean,
        onProgress: (Int, Int) -> Unit,
        onOpen: (Int) -> Unit
    ) {
        require(startPort in 1..65535 && endPort in startPort..65535) { "Некорректный диапазон портов" }
        val pool = Executors.newFixedThreadPool(64)
        try {
            val total = endPort - startPort + 1
            var completed = 0
            // Keep only a small batch of futures in memory, even for a 1–65535 scan.
            for (batchStart in startPort..endPort step 128) {
                if (cancelled() || Thread.currentThread().isInterrupted) break
                val batchEnd = minOf(batchStart + 127, endPort)
                val tasks = (batchStart..batchEnd).map { port -> Callable {
                    if (cancelled() || Thread.currentThread().isInterrupted) null
                    else if (tryConnect(host, port, 350)) port else null
                } }
                val results = pool.invokeAll(tasks)
                for (future in results) {
                    if (cancelled() || Thread.currentThread().isInterrupted) break
                    val openPort = runCatching { future.get() }.getOrNull()
                    completed++
                    if (openPort != null) onOpen(openPort)
                }
                onProgress(completed, total)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private data class Subnet(val network: Long, val broadcast: Long, val local: Long, val prefix: Int)

    @Suppress("DEPRECATION")
    private fun getLocalSubnet(): Subnet? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val dhcp = wifi.dhcpInfo ?: return null
        if (dhcp.ipAddress == 0 || dhcp.netmask == 0) return null
        // WifiInfo/DhcpInfo store IPv4 octets in little-endian integer order.
        val ip = dhcp.ipAddress.toLong() and 0xffffffffL
        val mask = dhcp.netmask.toLong() and 0xffffffffL
        val prefix = java.lang.Long.bitCount(mask)
        if (prefix !in 1..30 || !isContiguousMask(mask)) return null
        val network = ip and mask
        val broadcast = network or (mask xor 0xffffffffL)
        if (ip <= network || ip >= broadcast) return null
        return Subnet(network, broadcast, ip, prefix)
    }

    private fun isContiguousMask(mask: Long): Boolean {
        val networkOrder = ((mask and 0xffL) shl 24) or
            (((mask shr 8) and 0xffL) shl 16) or
            (((mask shr 16) and 0xffL) shl 8) or
            ((mask shr 24) and 0xffL)
        val inverse = networkOrder xor 0xffffffffL
        return (inverse and (inverse + 1L)) == 0L
    }
    private fun readArpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        runCatching {
            File("/proc/net/arp").forEachLine { line ->
                val parts = line.trim().split(Regex("\\\\s+"))
                if (parts.size >= 4 && IPV4.matches(parts[0])) {
                    val mac = parts[3]
                    if (MAC.matches(mac) && mac != "00:00:00:00:00:00") result[parts[0]] = mac.uppercase()
                }
            }
        }
        return result
    }

    private fun tryConnect(host: String, port: Int, timeout: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), timeout) }
        true
    } catch (_: Exception) { false }

    private fun vendorFor(mac: String): String {
        if (mac == "—" || mac.length < 8) return "Не определён"
        return OUI[mac.take(8).uppercase()] ?: "Неизвестный производитель"
    }

    // Convert between DHCP's little-endian IPv4 integer and dotted decimal.
    private fun longToIp(value: Long): String =
        (0..3).joinToString(".") { shift -> ((value shr (shift * 8)) and 0xffL).toString() }

    private fun ipToLong(ip: String): Long {
        val octets = ip.split('.').map { it.toLong() }
        return octets.indices.fold(0L) { acc, i -> acc or (octets[i] shl (i * 8)) }
    }

    companion object {
        private val IPV4 = Regex("\\\\d{1,3}(\\\\.\\\\d{1,3}){3}")
        private val MAC = Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")
        // Offline starter OUI table. An expanded IEEE database can be bundled as an asset.
        private val OUI = mapOf(
            "00:1A:11" to "Google", "3C:5A:B4" to "Google", "F4:F5:D8" to "Google",
            "00:1B:63" to "Apple", "3C:22:FB" to "Apple", "A4:5E:60" to "Apple",
            "00:1E:65" to "Samsung", "8C:71:F8" to "Samsung", "CC:3A:61" to "Samsung",
            "00:1D:7E" to "TP-Link", "50:C7:BF" to "TP-Link", "B0:4E:26" to "TP-Link",
            "00:1F:33" to "Microsoft", "7C:1E:52" to "Microsoft",
            "00:17:C8" to "Cisco", "00:1B:54" to "Cisco",
            "00:0C:29" to "VMware", "00:50:56" to "VMware"
        )
    }
}
