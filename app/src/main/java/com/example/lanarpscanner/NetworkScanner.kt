package com.example.lanarpscanner

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Rootless LAN discovery. TCP connection attempts and reachability checks ask the
 * Android kernel to resolve neighbors; /proc/net/arp is then read when accessible.
 * This is not raw Ethernet ARP injection and cannot guarantee discovery of silent hosts.
 */
class NetworkScanner(private val context: Context) {
    private val commonPorts = listOf(21, 22, 23, 25, 53, 80, 110, 139, 443, 445, 554, 631, 993, 995, 3389, 8080, 8443)

    fun scan(onProgress: (String) -> Unit): List<Device> {
        val range = getLocalRange() ?: throw IllegalStateException("Не удалось определить Wi-Fi подсеть. Подключитесь к Wi-Fi.")
        onProgress("Подсеть: ${range.first}.* — проверка узлов…")
        val workers = Executors.newFixedThreadPool(48)
        try {
            val hosts = (1..254).map { "${range.first}.$it" }.filter { it != range.second }
            val discovery = hosts.map { ip -> Callable {
                // Any successful connect or ICMP reachability may populate the neighbor cache.
                val alive = InetAddress.getByName(ip).isReachable(220) ||
                    tryConnect(ip, 80, 180) || tryConnect(ip, 443, 180) || tryConnect(ip, 22, 180)
                if (alive) ip else null
            } }
            val responsive = workers.invokeAll(discovery).mapNotNull { runCatching { it.get() }.getOrNull() }.toMutableSet()

            // Give the kernel a moment to finish neighbor resolution, then read its ARP cache.
            Thread.sleep(250)
            val arpEntries = readArpTable()
            responsive.addAll(arpEntries.keys)
            responsive.remove(range.second)
            onProgress("Найдено узлов: ${responsive.size}. Проверка TCP-портов…")

            val tasks = responsive.map { ip -> Callable {
                val mac = arpEntries[ip] ?: "—"
                val ports = commonPorts.filter { tryConnect(ip, it, 220) }
                val hostname = runCatching { InetAddress.getByName(ip).canonicalHostName }
                    .getOrNull()?.takeIf { it != ip } ?: "—"
                Device(ip, mac, vendorFor(mac), hostname, ports)
            } }
            return workers.invokeAll(tasks).mapNotNull { runCatching { it.get() }.getOrNull() }.sortedBy { ipToLong(it.ip) }
        } finally {
            workers.shutdownNow()
        }
    }

    private fun getLocalRange(): Pair<String, String>? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val dhcp = wifi.dhcpInfo ?: return null
        val ip = intToIp(dhcp.ipAddress)
        val mask = dhcp.netmask.takeIf { it != 0 } ?: 0x00FFFFFF
        val network = dhcp.ipAddress and mask
        val prefix = intToIp(network).substringBeforeLast('.')
        return prefix to ip
    }

    private fun readArpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        runCatching {
            File("/proc/net/arp").forEachLine { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 4 && parts[0].matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) {
                    val mac = parts[3]
                    if (mac.matches(Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")) && mac != "00:00:00:00:00:00") {
                        result[parts[0]] = mac.uppercase()
                    }
                }
            }
        }
        return result
    }

    private fun tryConnect(ip: String, port: Int, timeout: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), timeout) }
        true
    } catch (_: Exception) { false }

    private fun vendorFor(mac: String): String {
        if (mac == "—" || mac.length < 8) return "Не определён"
        val oui = mac.take(8).uppercase()
        return OUI[oui] ?: "Неизвестный производитель"
    }

    private fun intToIp(value: Int): String = listOf(0, 8, 16, 24).joinToString(".") { ((value shr it) and 0xff).toString() }
    private fun ipToLong(ip: String): Long = ip.split('.').fold(0L) { acc, part -> (acc shl 8) or part.toLong() }

    companion object {
        // Small offline starter OUI map. Expandable with an IEEE OUI database asset.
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
