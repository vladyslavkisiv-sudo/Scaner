package com.example.lanarpscanner

enum class DeviceType(val label: String) {
    ROUTER("Роутер / Шлюз"),
    THIS_DEVICE("Это устройство"),
    PC("Компьютер / ПК"),
    APPLE("Apple"),
    PHONE("Смартфон / Планшет"),
    TV_MEDIA("ТВ / Медиа"),
    PRINTER("Принтер"),
    SERVER_IOT("Сервер / IoT"),
    UNKNOWN("Сетевое устройство")
}

enum class DiscoverySource(val tag: String) {
    SELF("SELF"),
    ARP("ARP"),
    NETBIOS("NetBIOS"),
    MDNS("mDNS"),
    SSDP("SSDP"),
    DNS("DNS"),
    HTTP("HTTP"),
    TCP("TCP"),
    ICMP("ICMP")
}

data class NetworkInfo(
    val localIp: String,
    val prefixLength: Int,
    val subnetCidr: String,
    val scanCidr: String,
    val networkAddress: Long,
    val broadcastAddress: Long,
    val scanStartAddress: Long,
    val scanEndAddress: Long,
    val gatewayIp: String?,
    val dnsServers: List<String>,
    val interfaceName: String?,
    val hostCount: Int,
    val isSegmented: Boolean
)

data class Device(
    val ip: String,
    val mac: String? = null,
    val macSource: String? = null,
    val isRandomizedMac: Boolean = false,
    val vendor: String = "Не определён",
    val hostname: String? = null,
    val friendlyName: String? = null,
    val modelInfo: String? = null,
    val openPorts: List<Int> = emptyList(),
    val latencyMs: Int? = null,
    val deviceType: DeviceType = DeviceType.UNKNOWN,
    val isGateway: Boolean = false,
    val isSelf: Boolean = false,
    val sources: Set<DiscoverySource> = emptySet(),
    val services: List<String> = emptyList(),
    val enriched: Boolean = false
) {
    val displayName: String
        get() = when {
            !friendlyName.isNullOrBlank() -> friendlyName
            !hostname.isNullOrBlank() -> hostname
            !modelInfo.isNullOrBlank() -> modelInfo
            isGateway -> "Роутер / Шлюз"
            isSelf -> "Это устройство"
            else -> ip
        }

    val primaryWebUrl: String?
        get() = when {
            443 in openPorts -> "https://$ip"
            80 in openPorts -> "http://$ip"
            8443 in openPorts -> "https://$ip:8443"
            8080 in openPorts -> "http://$ip:8080"
            8123 in openPorts -> "http://$ip:8123"
            8000 in openPorts -> "http://$ip:8000"
            else -> null
        }
}

data class ScanProgress(
    val stage: String,
    val progress: Float,
    val foundCount: Int,
    val arpRestricted: Boolean = false
)

object PortCatalog {
    val commonScanPorts = listOf(
        21, 22, 23, 25, 53, 80, 110, 135, 139, 143,
        443, 445, 548, 554, 631, 993, 995, 1883,
        3000, 3306, 3389, 5000, 5432, 5555, 5900,
        8000, 8008, 8080, 8123, 8443, 9100, 62078
    )

    private val names = mapOf(
        20 to "FTP-Data",
        21 to "FTP",
        22 to "SSH",
        23 to "Telnet",
        25 to "SMTP",
        53 to "DNS",
        67 to "DHCP",
        80 to "HTTP",
        110 to "POP3",
        111 to "RPCBind",
        123 to "NTP",
        135 to "MS-RPC",
        137 to "NetBIOS",
        139 to "NetBIOS-SSN",
        143 to "IMAP",
        161 to "SNMP",
        389 to "LDAP",
        443 to "HTTPS",
        445 to "SMB",
        465 to "SMTPS",
        515 to "LPD",
        548 to "AFP",
        554 to "RTSP",
        587 to "SMTP-Sub",
        631 to "IPP/Print",
        853 to "DoT",
        993 to "IMAPS",
        995 to "POP3S",
        1433 to "MSSQL",
        1883 to "MQTT",
        1900 to "SSDP",
        2049 to "NFS",
        2222 to "SSH-Alt",
        3000 to "Web/Dev",
        3306 to "MySQL",
        3389 to "RDP",
        5000 to "UPnP/Web",
        5001 to "Synology",
        5353 to "mDNS",
        5432 to "PostgreSQL",
        5555 to "ADB",
        5900 to "VNC",
        6379 to "Redis",
        7000 to "AirPlay",
        8000 to "HTTP-Alt",
        8008 to "Cast/HTTP",
        8080 to "HTTP-Proxy",
        8081 to "HTTP-Alt",
        8123 to "Home Assistant",
        8443 to "HTTPS-Alt",
        8888 to "HTTP-Alt",
        9000 to "Web/Admin",
        9090 to "Admin/API",
        9100 to "JetDirect",
        27017 to "MongoDB",
        62078 to "Apple-Sync"
    )

    fun serviceName(port: Int): String = names[port] ?: "TCP"

    fun formatPort(port: Int): String {
        val name = names[port]
        return if (name != null) "$port · $name" else "$port"
    }

    fun isWebPort(port: Int): Boolean = port in setOf(80, 443, 3000, 5000, 5001, 8000, 8080, 8081, 8123, 8443, 8888, 9000, 9090)

    fun webUrl(host: String, port: Int): String {
        val scheme = if (port == 443 || port == 8443 || port == 5001) "https" else "http"
        return if ((scheme == "http" && port == 80) || (scheme == "https" && port == 443)) {
            "$scheme://$host"
        } else {
            "$scheme://$host:$port"
        }
    }
}
