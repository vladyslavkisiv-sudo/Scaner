package com.example.lanarpscanner

import android.content.Context
import android.net.wifi.WifiManager
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import kotlin.random.Random

data class NetBiosResult(
    val hostname: String? = null,
    val workgroup: String? = null,
    val mac: String? = null
)

data class MdnsHostInfo(
    val ip: String,
    val hostname: String? = null,
    val friendlyName: String? = null,
    val modelInfo: String? = null,
    val mac: String? = null,
    val services: Set<String> = emptySet()
)

data class SsdpHostInfo(
    val ip: String,
    val friendlyName: String? = null,
    val manufacturer: String? = null,
    val modelName: String? = null,
    val serverHeader: String? = null,
    val mac: String? = null
)

data class HttpBannerInfo(
    val title: String? = null,
    val server: String? = null
)

object ProtocolProbes {
    private val mdnsAddress: InetAddress by lazy { InetAddress.getByName("224.0.0.251") }
    private val ssdpAddress: InetAddress by lazy { InetAddress.getByName("239.255.255.250") }

    private val mdnsServiceQueries = listOf(
        "_services._dns-sd._udp.local",
        "_workstation._tcp.local",
        "_http._tcp.local",
        "_smb._tcp.local",
        "_ssh._tcp.local",
        "_airplay._tcp.local",
        "_raop._tcp.local",
        "_companion-link._tcp.local",
        "_googlecast._tcp.local",
        "_androidtvremote2._tcp.local",
        "_ipp._tcp.local",
        "_printer._tcp.local",
        "_hap._tcp.local",
        "_esphomelib._tcp.local",
        "_adb-tls-connect._tcp.local"
    )

    /**
     * RFC 1002 NetBIOS Node Status (UDP 137) probe.
     * Works without root on Android 10-15 and returns BOTH Hostname and real MAC address
     * for Windows PCs, Samba/Linux hosts, NAS devices, and many network printers.
     */
    fun probeNetBios(ip: String, timeoutMs: Int = 350): NetBiosResult? = runCatching {
        val txId = Random.nextInt(1, 0xFFFF)
        val query = ByteArray(50)
        query[0] = ((txId shr 8) and 0xFF).toByte()
        query[1] = (txId and 0xFF).toByte()
        query[5] = 0x01 // QDCOUNT = 1
        query[12] = 0x20 // Encoded name length = 32
        query[13] = 'C'.code.toByte() // '*' = 0x2A -> 'A'+2, 'A'+10 = 'C','K'
        query[14] = 'K'.code.toByte()
        for (i in 15..44) query[i] = 'A'.code.toByte()
        query[45] = 0x00 // End of name
        query[46] = 0x00
        query[47] = 0x21 // NBSTAT
        query[48] = 0x00
        query[49] = 0x01 // IN

        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val target = InetAddress.getByName(ip)
            socket.send(DatagramPacket(query, query.size, target, 137))

            val buffer = ByteArray(1024)
            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            parseNetBiosResponse(buffer, response.length, txId)
        }
    }.getOrNull()

    private fun parseNetBiosResponse(buf: ByteArray, len: Int, expectedTxId: Int): NetBiosResult? {
        if (len < 57) return null
        val txId = readU16(buf, 0)
        val flags = readU16(buf, 2)
        if (txId != expectedTxId || (flags and 0x8000) == 0) return null

        val qdCount = readU16(buf, 4)
        val anCount = readU16(buf, 6)
        if (anCount < 1) return null

        var offset = 12
        repeat(qdCount) {
            offset = skipDnsName(buf, len, offset) + 4
            if (offset > len) return null
        }

        // Parse first Answer RR
        offset = skipDnsName(buf, len, offset)
        if (offset + 10 > len) return null
        val type = readU16(buf, offset)
        val rdLength = readU16(buf, offset + 8)
        offset += 10
        if (type != 0x0021 || offset >= len) return null

        val numNames = buf[offset].toInt() and 0xFF
        offset += 1

        var workstationName: String? = null
        var fileServerName: String? = null
        var fallbackName: String? = null
        var workgroup: String? = null

        val namesEnd = offset + numNames * 18
        if (namesEnd > len) return null

        for (i in 0 until numNames) {
            val rawName = String(buf, offset, 15, Charsets.ISO_8859_1)
                .replace("\u0000", "")
                .trim()
            val suffix = buf[offset + 15].toInt() and 0xFF
            val nameFlags = readU16(buf, offset + 16)
            val isGroup = (nameFlags and 0x8000) != 0
            offset += 18

            if (rawName.isNotEmpty() && rawName.all { it.code in 32..126 } && !rawName.startsWith("__")) {
                if (!isGroup) {
                    when (suffix) {
                        0x00 -> if (workstationName == null) workstationName = rawName
                        0x20 -> if (fileServerName == null) fileServerName = rawName
                        else -> if (fallbackName == null) fallbackName = rawName
                    }
                } else if (suffix == 0x00 && workgroup == null) {
                    workgroup = rawName
                }
            }
        }

        var mac: String? = null
        if (offset + 6 <= len && rdLength >= 1 + numNames * 18 + 6) {
            val rawMac = (0 until 6).joinToString(":") { idx ->
                "%02X".format(buf[offset + idx].toInt() and 0xFF)
            }
            mac = OuiDatabase.normalizeMac(rawMac)
        }

        val hostname = workstationName ?: fileServerName ?: fallbackName
        return if (hostname != null || mac != null) {
            NetBiosResult(hostname = hostname, workgroup = workgroup, mac = mac)
        } else {
            null
        }
    }

    /**
     * Direct UDP DNS PTR lookup against the local Wi-Fi router/DNS server.
     * Bypasses Android Private DNS (DoT) so local router DHCP hostnames can resolve.
     */
    fun queryDnsPtr(ip: String, dnsServer: String, timeoutMs: Int = 350): String? = runCatching {
        val reversed = ip.split('.').reversed().joinToString(".") + ".in-addr.arpa"
        val txId = Random.nextInt(1, 0xFFFF)
        val packetBytes = buildDnsQuery(reversed, qType = 12, txId = txId, recursionDesired = true, unicastResponse = false)

        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.send(DatagramPacket(packetBytes, packetBytes.size, InetAddress.getByName(dnsServer), 53))
            val buf = ByteArray(512)
            val resp = DatagramPacket(buf, buf.size)
            socket.receive(resp)

            val records = parseDnsRecords(buf, resp.length)
            records.firstOrNull { it.type == 12 && !it.targetName.isNullOrBlank() }
                ?.targetName
                ?.let(::cleanHostname)
        }
    }.getOrNull()

    /**
     * Targeted mDNS reverse-PTR query for a single IP (UDP 5353, 224.0.0.251).
     */
    fun queryMdnsReversePtr(ip: String, timeoutMs: Int = 320): String? = runCatching {
        val reversed = ip.split('.').reversed().joinToString(".") + ".in-addr.arpa"
        val query = buildDnsQuery(reversed, qType = 12, txId = 0, recursionDesired = false, unicastResponse = true)

        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            socket.send(DatagramPacket(query, query.size, mdnsAddress, 5353))
            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(1500)
            while (System.currentTimeMillis() < deadline) {
                val resp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(resp)
                    val records = parseDnsRecords(buf, resp.length)
                    val ptr = records.firstOrNull {
                        it.type == 12 &&
                            it.name.equals(reversed, ignoreCase = true) &&
                            !it.targetName.isNullOrBlank()
                    }
                    if (ptr != null) return@runCatching cleanHostname(ptr.targetName)
                } catch (_: SocketTimeoutException) {
                    break
                }
            }
            null
        }
    }.getOrNull()

    /**
     * Multicast mDNS / Bonjour discovery across common LAN services.
     * Acquires a temporary WifiManager.MulticastLock so Android delivers multicast packets.
     */
    fun discoverMdns(context: Context, durationMs: Long = 1700L, isCancelled: () -> Boolean): Map<String, MdnsHostInfo> {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifi?.createMulticastLock("lan_scanner_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val ipToHostnames = mutableMapOf<String, MutableSet<String>>()
        val hostToIp = mutableMapOf<String, String>()
        val instanceToTarget = mutableMapOf<String, String>()
        val instanceToService = mutableMapOf<String, String>()
        val instanceToTxt = mutableMapOf<String, MutableMap<String, String>>()
        val ipFromSender = mutableMapOf<String, MutableSet<String>>()

        try {
            val socket = MulticastSocket(5353).apply {
                reuseAddress = true
                soTimeout = 220
            }
            socket.use { ms ->
                runCatching { ms.joinGroup(mdnsAddress) }

                for (service in mdnsServiceQueries) {
                    if (isCancelled()) break
                    val q = buildDnsQuery(service, qType = 12, txId = 0, recursionDesired = false, unicastResponse = false)
                    runCatching { ms.send(DatagramPacket(q, q.size, mdnsAddress, 5353)) }
                }

                val deadline = System.currentTimeMillis() + durationMs
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < deadline && !isCancelled()) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        ms.receive(packet)
                        val senderIp = packet.address.hostAddress ?: continue
                        val records = parseDnsRecords(buf, packet.length)
                        for (rec in records) {
                            when (rec.type) {
                                1 -> { // A record
                                    val ip = rec.ipv4 ?: continue
                                    val host = rec.name.lowercase().removeSuffix(".")
                                    hostToIp[host] = ip
                                    cleanHostname(host)?.let {
                                        ipToHostnames.getOrPut(ip) { mutableSetOf() }.add(it)
                                    }
                                }
                                12 -> { // PTR record
                                    val target = rec.targetName?.removeSuffix(".") ?: continue
                                    if (rec.name.endsWith(".in-addr.arpa", ignoreCase = true)) {
                                        val ip = arpaToIpv4(rec.name)
                                        val host = cleanHostname(target)
                                        if (ip != null && host != null) {
                                            ipToHostnames.getOrPut(ip) { mutableSetOf() }.add(host)
                                        }
                                    } else {
                                        val serviceName = friendlyServiceLabel(rec.name)
                                        if (serviceName != null && !target.startsWith("_")) {
                                            instanceToService[target.lowercase()] = serviceName
                                            ipFromSender.getOrPut(senderIp) { mutableSetOf() }.add(target.lowercase())
                                        }
                                    }
                                }
                                33 -> { // SRV record
                                    val target = rec.targetName?.lowercase()?.removeSuffix(".") ?: continue
                                    val inst = rec.name.lowercase().removeSuffix(".")
                                    instanceToTarget[inst] = target
                                    ipFromSender.getOrPut(senderIp) { mutableSetOf() }.add(inst)
                                    friendlyServiceLabel(inst)?.let { svc ->
                                        instanceToService.putIfAbsent(inst, svc)
                                    }
                                }
                                16 -> { // TXT record
                                    val inst = rec.name.lowercase().removeSuffix(".")
                                    if (rec.txtPairs.isNotEmpty()) {
                                        instanceToTxt.getOrPut(inst) { mutableMapOf() }.putAll(rec.txtPairs)
                                        ipFromSender.getOrPut(senderIp) { mutableSetOf() }.add(inst)
                                    }
                                }
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        // continue until deadline
                    } catch (_: Exception) {
                        // ignore malformed packets
                    }
                }
                runCatching { ms.leaveGroup(mdnsAddress) }
            }
        } catch (_: Exception) {
            // Fallback unicast mDNS query if port 5353 bind fails
            runCatching {
                DatagramSocket().use { ds ->
                    ds.soTimeout = 200
                    for (service in mdnsServiceQueries.take(6)) {
                        val q = buildDnsQuery(service, qType = 12, txId = 0, recursionDesired = false, unicastResponse = true)
                        ds.send(DatagramPacket(q, q.size, mdnsAddress, 5353))
                    }
                    val deadline = System.currentTimeMillis() + 900L
                    val buf = ByteArray(4096)
                    while (System.currentTimeMillis() < deadline && !isCancelled()) {
                        val packet = DatagramPacket(buf, buf.size)
                        try {
                            ds.receive(packet)
                            for (rec in parseDnsRecords(buf, packet.length)) {
                                if (rec.type == 1 && rec.ipv4 != null) {
                                    cleanHostname(rec.name)?.let {
                                        ipToHostnames.getOrPut(rec.ipv4) { mutableSetOf() }.add(it)
                                    }
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                            break
                        }
                    }
                }
            }
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }

        val result = mutableMapOf<String, MdnsHostInfo>()

        // Populate direct A/PTR hits
        for ((ip, names) in ipToHostnames) {
            result[ip] = MdnsHostInfo(ip = ip, hostname = names.firstOrNull())
        }

        // Enrich from instances (SRV -> A or sender IP fallback)
        val allInstances = (instanceToTarget.keys + instanceToTxt.keys + instanceToService.keys).distinct()
        for (inst in allInstances) {
            val targetHost = instanceToTarget[inst]
            val resolvedIp = targetHost?.let { hostToIp[it] }
                ?: ipFromSender.entries.firstOrNull { inst in it.value }?.key
                ?: continue

            val txt = instanceToTxt[inst].orEmpty()
            val instanceLabel = inst.substringBefore("._").takeIf { it.isNotBlank() && !it.startsWith("_") }
                ?.replace("\\032", " ")
                ?.trim()
            val friendly = txt["fn"] ?: txt["ty"] ?: txt["n"] ?: instanceLabel
            val model = txt["md"] ?: txt["model"] ?: txt["am"] ?: txt["product"]
            val macCandidate = txt["deviceid"] ?: txt["mac"] ?: txt["id"]
            val mac = OuiDatabase.normalizeMac(macCandidate)
            val service = instanceToService[inst]
            val cleanTarget = cleanHostname(targetHost)

            val prev = result[resolvedIp] ?: MdnsHostInfo(ip = resolvedIp)
            result[resolvedIp] = prev.copy(
                hostname = prev.hostname ?: cleanTarget,
                friendlyName = prev.friendlyName ?: friendly?.takeIf { it.length in 2..64 },
                modelInfo = prev.modelInfo ?: model?.takeIf { it.length in 2..64 },
                mac = prev.mac ?: mac,
                services = if (service != null) prev.services + service else prev.services
            )
        }

        return result
    }

    /**
     * SSDP / UPnP discovery (UDP 1900) + raw Socket XML description parsing.
     * Works without root and without cleartext HTTP manifest flags.
     */
    fun discoverSsdp(context: Context, durationMs: Long = 1500L, isCancelled: () -> Boolean): Map<String, SsdpHostInfo> {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifi?.createMulticastLock("lan_scanner_ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val locationsByIp = mutableMapOf<String, String>()
        val serversByIp = mutableMapOf<String, String>()

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 200
                val queries = listOf(
                    "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: upnp:rootdevice\r\n\r\n",
                    "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ssdp:all\r\n\r\n"
                )
                for (q in queries) {
                    val bytes = q.toByteArray(Charsets.UTF_8)
                    runCatching { socket.send(DatagramPacket(bytes, bytes.size, ssdpAddress, 1900)) }
                }

                val deadline = System.currentTimeMillis() + durationMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline && !isCancelled()) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                        val ip = packet.address.hostAddress ?: continue
                        val text = String(buf, 0, packet.length, Charsets.UTF_8)
                        val headers = parseHeaders(text)
                        headers["location"]?.let { locationsByIp.putIfAbsent(ip, it) }
                        headers["server"]?.let { serversByIp.putIfAbsent(ip, it) }
                    } catch (_: SocketTimeoutException) {
                        // keep listening until deadline
                    }
                }
            }
        } catch (_: Exception) {
            // ignore
        } finally {
            runCatching { if (lock?.isHeld == true) lock.release() }
        }

        val results = mutableMapOf<String, SsdpHostInfo>()
        val allIps = (locationsByIp.keys + serversByIp.keys).distinct()
        for (ip in allIps) {
            if (isCancelled()) break
            val location = locationsByIp[ip]
            val xml = if (location != null) fetchLocalHttpText(location, expectedIp = ip, timeoutMs = 700, maxBytes = 32768) else null
            val friendlyName = xml?.let { extractXmlTag(it, "friendlyName") }
            val manufacturer = xml?.let { extractXmlTag(it, "manufacturer") }
            val modelName = xml?.let { extractXmlTag(it, "modelName") }
            val udn = xml?.let { extractXmlTag(it, "UDN") }
            val embeddedMac = udn?.let(::extractMacFromUdn)
                ?: xml?.let { extractXmlTag(it, "MACAddress") }?.let(OuiDatabase::normalizeMac)

            results[ip] = SsdpHostInfo(
                ip = ip,
                friendlyName = friendlyName,
                manufacturer = manufacturer,
                modelName = modelName,
                serverHeader = serversByIp[ip],
                mac = embeddedMac
            )
        }
        return results
    }

    /**
     * Lightweight raw-socket HTTP banner / HTML <title> grabber for local web UIs.
     */
    fun probeHttpBanner(ip: String, port: Int, timeoutMs: Int = 450): HttpBannerInfo? = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val req = "GET / HTTP/1.0\r\nHost: $ip\r\nUser-Agent: LanScanner/2.0\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()

            val raw = readUpTo(socket.getInputStream(), 8192)
            if (raw.isBlank()) return@runCatching null

            val splitIdx = raw.indexOf("\r\n\r\n").takeIf { it >= 0 } ?: raw.indexOf("\n\n")
            val headerPart = if (splitIdx > 0) raw.substring(0, splitIdx) else raw
            val bodyPart = if (splitIdx > 0) raw.substring(splitIdx + 2) else ""

            val headers = parseHeaders(headerPart)
            val server = headers["server"]?.trim()?.take(60)
            val titleMatch = Regex("(?is)<title[^>]*>(.*?)</title>").find(bodyPart)
            val rawTitle = titleMatch?.groupValues?.getOrNull(1)
                ?.replace(Regex("\\s+"), " ")
                ?.replace("&amp;", "&")
                ?.replace("&nbsp;", " ")
                ?.replace("&quot;", "\"")
                ?.trim()
                ?.take(64)

            val usefulTitle = rawTitle?.takeIf { title ->
                title.length >= 2 &&
                    !listOf("400", "401", "403", "404", "500", "502", "503", "301", "302", "index of", "untitled", "document", "redirect", "moved")
                        .any { bad -> title.lowercase().contains(bad) }
            }

            if (usefulTitle != null || !server.isNullOrBlank()) {
                HttpBannerInfo(title = usefulTitle, server = server)
            } else {
                null
            }
        }
    }.getOrNull()

    // --- Internal DNS / HTTP / XML helpers ---

    private data class DnsRecord(
        val name: String,
        val type: Int,
        val ipv4: String? = null,
        val targetName: String? = null,
        val txtPairs: Map<String, String> = emptyMap()
    )

    private fun buildDnsQuery(
        domain: String,
        qType: Int,
        txId: Int,
        recursionDesired: Boolean,
        unicastResponse: Boolean
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write((txId shr 8) and 0xFF)
        out.write(txId and 0xFF)
        out.write(if (recursionDesired) 0x01 else 0x00)
        out.write(0x00)
        out.write(0x00); out.write(0x01) // QDCOUNT = 1
        out.write(0x00); out.write(0x00) // ANCOUNT
        out.write(0x00); out.write(0x00) // NSCOUNT
        out.write(0x00); out.write(0x00) // ARCOUNT

        for (label in domain.trimEnd('.').split('.')) {
            if (label.isEmpty()) continue
            val bytes = label.toByteArray(Charsets.UTF_8)
            if (bytes.size > 63) continue
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00)
        out.write((qType shr 8) and 0xFF)
        out.write(qType and 0xFF)
        out.write(if (unicastResponse) 0x80 else 0x00)
        out.write(0x01) // IN
        return out.toByteArray()
    }

    private fun parseDnsRecords(buf: ByteArray, len: Int): List<DnsRecord> {
        if (len < 12) return emptyList()
        val qdCount = readU16(buf, 4)
        val anCount = readU16(buf, 6)
        val nsCount = readU16(buf, 8)
        val arCount = readU16(buf, 10)
        val totalRr = anCount + nsCount + arCount
        if (totalRr <= 0 || totalRr > 128) return emptyList()

        var offset = 12
        repeat(qdCount) {
            val next = skipDnsName(buf, len, offset)
            if (next < 0 || next + 4 > len) return emptyList()
            offset = next + 4
        }

        val records = mutableListOf<DnsRecord>()
        repeat(totalRr) {
            if (offset >= len) return records
            val (name, afterName) = readDnsName(buf, len, offset) ?: return records
            if (afterName + 10 > len) return records
            val type = readU16(buf, afterName)
            val rdLen = readU16(buf, afterName + 8)
            val rdataStart = afterName + 10
            val rdataEnd = rdataStart + rdLen
            if (rdataEnd > len) return records

            when (type) {
                1 -> { // A
                    if (rdLen == 4) {
                        val ip = "${buf[rdataStart].toInt() and 0xFF}.${buf[rdataStart + 1].toInt() and 0xFF}.${buf[rdataStart + 2].toInt() and 0xFF}.${buf[rdataStart + 3].toInt() and 0xFF}"
                        records.add(DnsRecord(name = name, type = 1, ipv4 = ip))
                    }
                }
                12 -> { // PTR
                    readDnsName(buf, len, rdataStart)?.first?.let { target ->
                        records.add(DnsRecord(name = name, type = 12, targetName = target))
                    }
                }
                33 -> { // SRV
                    if (rdLen > 6) {
                        readDnsName(buf, len, rdataStart + 6)?.first?.let { target ->
                            records.add(DnsRecord(name = name, type = 33, targetName = target))
                        }
                    }
                }
                16 -> { // TXT
                    val pairs = mutableMapOf<String, String>()
                    var p = rdataStart
                    while (p < rdataEnd) {
                        val slen = buf[p].toInt() and 0xFF
                        p++
                        if (slen == 0 || p + slen > rdataEnd) break
                        val entry = String(buf, p, slen, Charsets.UTF_8)
                        p += slen
                        val eq = entry.indexOf('=')
                        if (eq > 0 && eq < entry.length - 1) {
                            pairs[entry.substring(0, eq).lowercase()] = entry.substring(eq + 1).trim()
                        }
                    }
                    if (pairs.isNotEmpty()) {
                        records.add(DnsRecord(name = name, type = 16, txtPairs = pairs))
                    }
                }
            }
            offset = rdataEnd
        }
        return records
    }

    private fun readDnsName(buf: ByteArray, len: Int, startOffset: Int): Pair<String, Int>? {
        val labels = mutableListOf<String>()
        var offset = startOffset
        var nextOffset = -1
        var jumps = 0

        while (offset < len && jumps < 16) {
            val length = buf[offset].toInt() and 0xFF
            if (length == 0) {
                if (nextOffset == -1) nextOffset = offset + 1
                break
            }
            if ((length and 0xC0) == 0xC0) {
                if (offset + 1 >= len) return null
                val pointer = ((length and 0x3F) shl 8) or (buf[offset + 1].toInt() and 0xFF)
                if (nextOffset == -1) nextOffset = offset + 2
                offset = pointer
                jumps++
            } else {
                offset++
                if (offset + length > len) return null
                labels.add(String(buf, offset, length, Charsets.UTF_8))
                offset += length
            }
        }
        if (nextOffset == -1) return null
        return labels.joinToString(".") to nextOffset
    }

    private fun skipDnsName(buf: ByteArray, len: Int, startOffset: Int): Int {
        var offset = startOffset
        var safety = 0
        while (offset < len && safety++ < 64) {
            val length = buf[offset].toInt() and 0xFF
            if (length == 0) return offset + 1
            if ((length and 0xC0) == 0xC0) return offset + 2
            offset += 1 + length
        }
        return len
    }

    private fun readU16(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun arpaToIpv4(arpa: String): String? {
        val base = arpa.lowercase().removeSuffix(".").removeSuffix(".in-addr.arpa")
        val parts = base.split('.')
        if (parts.size != 4 || parts.any { (it.toIntOrNull() ?: -1) !in 0..255 }) return null
        return parts.reversed().joinToString(".")
    }

    private fun cleanHostname(raw: String?): String? {
        val cleaned = raw?.trim()?.trimEnd('.')?.removeSuffix(".local")?.removeSuffix(".lan")?.trim()
        if (cleaned.isNullOrBlank()) return null
        if (cleaned.endsWith(".in-addr.arpa", ignoreCase = true)) return null
        if (cleaned.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) return null
        return cleaned
    }

    private fun friendlyServiceLabel(name: String): String? {
        val lower = name.lowercase()
        return when {
            "_airplay" in lower || "_raop" in lower -> "AirPlay"
            "_companion-link" in lower || "_apple-mobdev" in lower -> "Apple"
            "_googlecast" in lower -> "Chromecast"
            "_androidtv" in lower -> "Android TV"
            "_ipp" in lower || "_printer" in lower -> "Принтер"
            "_smb" in lower -> "SMB"
            "_ssh" in lower -> "SSH"
            "_http" in lower -> "HTTP"
            "_hap" in lower -> "HomeKit"
            "_esphomelib" in lower -> "ESPHome"
            "_adb-tls" in lower -> "Android ADB"
            "_workstation" in lower -> "Workstation"
            else -> null
        }
    }

    private fun fetchLocalHttpText(urlStr: String, expectedIp: String, timeoutMs: Int, maxBytes: Int): String? = runCatching {
        if (!InputValidation.isAllowedSsdpLocation(urlStr, expectedIp)) return@runCatching null
        val uri = URI(urlStr)
        val host = uri.host ?: return@runCatching null
        val port = if (uri.port > 0) uri.port else 80
        val path = (uri.rawPath?.ifEmpty { "/" } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")

        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs
            val req = "GET $path HTTP/1.0\r\nHost: $host:$port\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val raw = readUpTo(socket.getInputStream(), maxBytes)
            val idx = raw.indexOf("\r\n\r\n").takeIf { it >= 0 } ?: raw.indexOf("\n\n")
            if (idx >= 0) raw.substring(idx + 2) else raw
        }
    }.getOrNull()

    private fun readUpTo(input: java.io.InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(2048)
        var total = 0
        while (total < maxBytes) {
            val read = try {
                input.read(buf, 0, minOf(buf.size, maxBytes - total))
            } catch (_: Exception) {
                -1
            }
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun parseHeaders(raw: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (line in raw.lines()) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                if (value.isNotEmpty()) map[key] = value
            }
        }
        return map
    }

    private fun extractXmlTag(xml: String, tag: String): String? {
        val regex = Regex("(?is)<(?:[a-zA-Z0-9_-]+:)?$tag[^>]*>(.*?)</(?:[a-zA-Z0-9_-]+:)?$tag>")
        return regex.find(xml)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractMacFromUdn(udn: String): String? {
        // UUID v1 UDN often ends with the device's 12-hex MAC node ID (uuid:xxxxxxxx-xxxx-1xxx-xxxx-AABBCCDDEEFF)
        val match = Regex("(?i)uuid:[0-9a-f]{8}-[0-9a-f]{4}-1[0-9a-f]{3}-[0-9a-f]{4}-([0-9a-f]{12})").find(udn)
            ?: return null
        return OuiDatabase.normalizeMac(match.groupValues[1])
    }
}
