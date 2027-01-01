package com.example.lanarpscanner

import java.net.URI

object InputValidation {
    private val ipv4Regex = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
    private val ipv6Regex = Regex("""^[0-9a-fA-F:]{2,39}$""")
    private val hostnameRegex = Regex(
        """^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*\.?$"""
    )
    private val ansiCsiRegex = Regex("""\u001B\[[0-?]*[ -/]*[@-~]""")
    private val ansiOscRegex = Regex("""\u001B\][^\u0007\u001B]*(\u0007|\u001B\\)""")
    private val ansiSingleRegex = Regex("""\u001B[@-Z\\-_]""")

    /**
     * Validates an IPv4 address, IPv6 address, or DNS hostname.
     * Rejects leading hyphens so arguments cannot be interpreted as flags by `/system/bin/ping`.
     */
    fun isValidHost(raw: String): Boolean {
        val host = raw.trim()
        if (host.isEmpty() || host.length > 253) return false
        if (host.startsWith("-")) return false

        if (ipv4Regex.matches(host)) {
            return host.split('.').all { part ->
                val n = part.toIntOrNull()
                n != null && n in 0..255
            }
        }
        if (host.contains(':')) {
            return ipv6Regex.matches(host) && (!host.startsWith(":") || host.startsWith("::"))
        }
        return hostnameRegex.matches(host)
    }

    fun isValidPort(port: Int?): Boolean = port != null && port in 1..65535

    fun isValidPortRange(start: Int?, end: Int?): Boolean =
        start != null && end != null && start in 1..65535 && end in start..65535

    /**
     * Ensures SSDP LOCATION URLs only fetch HTTP descriptions from the exact responding LAN host.
     */
    fun isAllowedSsdpLocation(urlStr: String, senderIp: String): Boolean {
        val uri = runCatching { URI(urlStr.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("http", ignoreCase = true)) return false
        val host = uri.host?.trim()?.lowercase() ?: return false
        val expected = senderIp.trim().lowercase()
        if (host != expected) return false
        val port = uri.port
        return port == -1 || port in 1..65535
    }

    fun resultSummary(visible: Int, total: Int): String =
        if (visible == total) "Всего устройств: $total" else "Показано: $visible из $total"

    /**
     * Removes ANSI/VT100 escape codes for clean rendering inside a mobile monospace console.
     */
    fun stripAnsi(input: String): String {
        return input
            .replace(ansiOscRegex, "")
            .replace(ansiCsiRegex, "")
            .replace(ansiSingleRegex, "")
            .replace("\u0007", "")
            .replace("\r\n", "\n")
    }

    /**
     * Appends a streaming terminal chunk onto an existing line buffer, preserving prompts
     * that do not end with a newline and capping total memory usage.
     */
    fun appendTerminalChunk(
        existing: List<String>,
        chunk: String,
        maxLines: Int = 800
    ): List<String> {
        if (chunk.isEmpty()) return existing
        val normalized = stripAnsi(chunk)
        val parts = normalized.split('\n')
        val mutable = existing.toMutableList()

        for ((index, rawPart) in parts.withIndex()) {
            val part = if ('\r' in rawPart) rawPart.substringAfterLast('\r') else rawPart
            if (index == 0) {
                if (mutable.isEmpty()) {
                    mutable.add(part)
                } else {
                    val combined = mutable[mutable.lastIndex] + part
                    mutable[mutable.lastIndex] = if ('\r' in rawPart) part else combined
                }
            } else {
                mutable.add(part)
            }
        }

        return if (mutable.size > maxLines) {
            mutable.subList(mutable.size - maxLines, mutable.size).toList()
        } else {
            mutable
        }
    }
}
