package com.example.lanarpscanner

object OuiDatabase {
    private val macRegex = Regex("(?i)^([0-9a-f]{2}[:-]){5}[0-9a-f]{2}$")
    private val compactMacRegex = Regex("(?i)^[0-9a-f]{12}$")

    fun normalizeMac(raw: String?): String? {
        val cleaned = raw?.trim() ?: return null
        val formatted = when {
            macRegex.matches(cleaned) -> cleaned.replace('-', ':').uppercase()
            compactMacRegex.matches(cleaned) -> cleaned.uppercase().chunked(2).joinToString(":")
            else -> return null
        }
        if (formatted == "00:00:00:00:00:00" || formatted == "FF:FF:FF:FF:FF:FF") return null
        return formatted
    }

    fun isLocallyAdministered(mac: String?): Boolean {
        val normalized = normalizeMac(mac) ?: return false
        val firstOctet = normalized.substring(0, 2).toIntOrNull(16) ?: return false
        return (firstOctet and 0x02) != 0
    }

    fun lookupVendor(mac: String?): String {
        val normalized = normalizeMac(mac) ?: return "Не определён"
        val oui = normalized.take(8)
        OUI[oui]?.let { return it }
        if (isLocallyAdministered(normalized)) {
            return "Случайный MAC (приватность ОС)"
        }
        return "Неизвестный производитель"
    }

    private val OUI: Map<String, String> = mapOf(
        // Apple
        "00:03:93" to "Apple", "00:1B:63" to "Apple", "00:1E:C2" to "Apple", "00:25:00" to "Apple",
        "04:0C:CE" to "Apple", "14:10:9F" to "Apple", "24:A0:74" to "Apple", "28:CF:E9" to "Apple",
        "3C:15:C2" to "Apple", "3C:22:FB" to "Apple", "40:6C:8F" to "Apple", "58:55:CA" to "Apple",
        "60:F8:1D" to "Apple", "70:56:81" to "Apple", "78:31:C1" to "Apple", "84:38:35" to "Apple",
        "88:66:5A" to "Apple", "90:8D:6C" to "Apple", "A4:5E:60" to "Apple", "A8:66:7F" to "Apple",
        "AC:BC:32" to "Apple", "B8:E8:56" to "Apple", "BC:52:B7" to "Apple", "C8:2A:14" to "Apple",
        "D0:03:4B" to "Apple", "DC:2B:2A" to "Apple", "E0:AC:CB" to "Apple", "F0:18:98" to "Apple",
        "F4:5C:89" to "Apple", "F8:1E:DF" to "Apple",

        // Google / Nest
        "00:1A:11" to "Google", "3C:5A:B4" to "Google", "54:60:09" to "Google", "94:EB:2C" to "Google",
        "A4:77:33" to "Google", "D8:6C:63" to "Google", "F4:F5:D8" to "Google", "F4:F5:E8" to "Google",
        "18:B4:30" to "Google Nest", "64:16:66" to "Google Nest",

        // Samsung
        "00:12:FB" to "Samsung", "00:1E:65" to "Samsung", "00:24:54" to "Samsung", "14:49:E0" to "Samsung",
        "20:64:32" to "Samsung", "34:23:BA" to "Samsung", "40:0E:85" to "Samsung", "50:CC:F8" to "Samsung",
        "5C:0A:5B" to "Samsung", "6C:2F:2C" to "Samsung", "78:47:1D" to "Samsung", "84:25:DB" to "Samsung",
        "8C:71:F8" to "Samsung", "94:35:0A" to "Samsung", "A0:82:1F" to "Samsung", "AC:5F:3E" to "Samsung",
        "B4:07:F9" to "Samsung", "BC:14:85" to "Samsung", "CC:3A:61" to "Samsung", "D0:22:BE" to "Samsung",
        "E4:92:FB" to "Samsung", "F0:25:B7" to "Samsung",

        // Xiaomi / Redmi / Poco
        "00:9E:C8" to "Xiaomi", "04:CF:8C" to "Xiaomi", "14:F6:5A" to "Xiaomi", "28:6C:07" to "Xiaomi",
        "34:CE:00" to "Xiaomi", "50:EC:50" to "Xiaomi", "64:09:80" to "Xiaomi", "64:B4:73" to "Xiaomi",
        "74:23:44" to "Xiaomi", "78:11:DC" to "Xiaomi", "7C:1D:D9" to "Xiaomi", "8C:BE:BE" to "Xiaomi",
        "98:FA:E3" to "Xiaomi", "A4:50:46" to "Xiaomi", "C4:0B:CB" to "Xiaomi", "D4:97:0B" to "Xiaomi",
        "F0:B4:29" to "Xiaomi", "F8:A4:5F" to "Xiaomi",

        // Huawei / Honor
        "00:18:82" to "Huawei", "00:25:9E" to "Huawei", "00:46:4B" to "Huawei", "04:F9:38" to "Huawei",
        "20:F3:A3" to "Huawei", "28:31:52" to "Huawei", "48:46:FB" to "Huawei", "54:89:98" to "Huawei",
        "70:72:3C" to "Huawei", "88:E3:AB" to "Huawei", "AC:E2:15" to "Huawei", "C8:D1:5E" to "Huawei",
        "D4:6A:A8" to "Huawei", "E0:24:7F" to "Huawei", "F4:55:9C" to "Huawei",

        // TP-Link
        "00:1D:7E" to "TP-Link", "14:CC:20" to "TP-Link", "18:A6:F7" to "TP-Link", "30:B5:C2" to "TP-Link",
        "50:C7:BF" to "TP-Link", "54:AF:97" to "TP-Link", "60:E3:27" to "TP-Link", "74:DA:88" to "TP-Link",
        "84:16:F9" to "TP-Link", "98:DA:C4" to "TP-Link", "A4:2B:B0" to "TP-Link", "B0:4E:26" to "TP-Link",
        "C0:25:E9" to "TP-Link", "D8:0D:17" to "TP-Link", "E8:DE:27" to "TP-Link", "F4:F2:6D" to "TP-Link",

        // ASUS
        "00:1A:92" to "ASUS", "04:92:26" to "ASUS", "10:BF:48" to "ASUS", "1C:87:2C" to "ASUS",
        "2C:56:DC" to "ASUS", "38:D5:47" to "ASUS", "40:B0:76" to "ASUS", "50:46:5D" to "ASUS",
        "60:45:CB" to "ASUS", "74:D0:2B" to "ASUS", "9C:5C:8E" to "ASUS", "AC:9E:17" to "ASUS",
        "B0:6E:BF" to "ASUS", "D8:50:E6" to "ASUS", "F4:6D:04" to "ASUS",

        // MikroTik / Ubiquiti / Keenetic / Zyxel / D-Link / Netgear / Cisco / Linksys
        "00:0C:42" to "MikroTik", "08:55:31" to "MikroTik", "18:FD:74" to "MikroTik", "2C:C8:1B" to "MikroTik",
        "48:8F:5A" to "MikroTik", "4C:5E:0C" to "MikroTik", "64:D1:54" to "MikroTik", "6C:3B:6B" to "MikroTik",
        "74:4D:28" to "MikroTik", "B8:69:F4" to "MikroTik", "CC:2D:E0" to "MikroTik", "D4:CA:6D" to "MikroTik",
        "DC:2C:6E" to "MikroTik", "E4:8D:8C" to "MikroTik",
        "00:15:6D" to "Ubiquiti", "04:18:D6" to "Ubiquiti", "18:E8:29" to "Ubiquiti", "24:A4:3C" to "Ubiquiti",
        "44:D9:E7" to "Ubiquiti", "68:72:51" to "Ubiquiti", "74:83:C2" to "Ubiquiti", "78:8A:20" to "Ubiquiti",
        "80:2A:A8" to "Ubiquiti", "B4:FB:E4" to "Ubiquiti", "DC:9F:DB" to "Ubiquiti", "F0:9F:C2" to "Ubiquiti",
        "50:FF:20" to "Keenetic", "E8:28:C1" to "Keenetic", "CC:5D:4E" to "Zyxel", "00:13:49" to "Zyxel",
        "00:1B:11" to "D-Link", "1C:7E:E5" to "D-Link", "28:10:7B" to "D-Link", "B8:A3:86" to "D-Link",
        "00:14:6C" to "Netgear", "20:4E:7F" to "Netgear", "44:94:FC" to "Netgear", "A0:21:B7" to "Netgear",
        "00:17:C8" to "Cisco", "00:1B:54" to "Cisco", "00:40:96" to "Cisco", "00:14:BF" to "Linksys",

        // PC / NIC / Intel / Realtek / Microsoft / Dell / HP / Lenovo
        "00:1B:21" to "Intel", "00:1E:64" to "Intel", "18:5E:0F" to "Intel", "3C:A9:F4" to "Intel",
        "48:51:B7" to "Intel", "5C:51:4F" to "Intel", "68:05:CA" to "Intel", "7C:B2:7D" to "Intel",
        "8C:8D:28" to "Intel", "94:65:9C" to "Intel", "A4:C4:94" to "Intel", "B4:B6:86" to "Intel",
        "D4:3B:04" to "Intel", "E8:B1:FC" to "Intel", "F8:63:3F" to "Intel",
        "00:E0:4C" to "Realtek", "52:54:00" to "QEMU/KVM", "00:1F:33" to "Microsoft", "7C:1E:52" to "Microsoft",
        "28:18:78" to "Microsoft", "C8:3F:26" to "Microsoft", "00:14:22" to "Dell", "18:03:73" to "Dell",
        "F0:1F:AF" to "Dell", "00:1E:0B" to "HP", "3C:D9:2B" to "HP", "9C:8E:99" to "HP",
        "00:21:CC" to "Lenovo", "28:D2:44" to "Lenovo", "54:EE:75" to "Lenovo", "98:FA:9B" to "Lenovo",

        // IoT / SBC / Smart Home / TV / Consoles / NAS / Printers
        "B8:27:EB" to "Raspberry Pi", "DC:A6:32" to "Raspberry Pi", "E4:5F:01" to "Raspberry Pi",
        "28:CD:C1" to "Raspberry Pi", "D8:3A:DD" to "Raspberry Pi",
        "18:FE:34" to "Espressif (ESP)", "24:0A:C4" to "Espressif (ESP)", "30:AE:A4" to "Espressif (ESP)",
        "3C:71:BF" to "Espressif (ESP)", "5C:CF:7F" to "Espressif (ESP)", "84:CC:A8" to "Espressif (ESP)",
        "A4:CF:12" to "Espressif (ESP)", "BC:DD:C2" to "Espressif (ESP)", "EC:FA:BC" to "Espressif (ESP)",
        "00:17:88" to "Philips Hue", "EC:B5:FA" to "Philips Hue",
        "00:0E:58" to "Sonos", "5C:AA:FD" to "Sonos", "94:9F:3E" to "Sonos", "B8:E9:37" to "Sonos",
        "00:11:32" to "Synology", "00:08:9B" to "QNAP",
        "00:04:1F" to "Sony", "00:1D:BA" to "Sony", "30:17:C8" to "Sony", "AC:9B:0A" to "Sony",
        "00:1C:62" to "LG", "10:F9:6F" to "LG", "34:FC:EF" to "LG", "64:99:5D" to "LG", "A8:23:FE" to "LG",
        "00:1B:A9" to "Brother", "30:05:5C" to "Brother", "00:26:AB" to "Epson", "00:1E:8F" to "Canon",
        "44:65:0D" to "Amazon", "74:C2:46" to "Amazon", "84:D6:D0" to "Amazon", "FC:65:DE" to "Amazon",
        "98:B6:E9" to "Nintendo", "B8:AE:6E" to "Nintendo", "00:0C:29" to "VMware", "00:50:56" to "VMware",
        "08:00:27" to "VirtualBox", "02:42:AC" to "Docker", "C0:EE:FB" to "OnePlus", "AC:37:43" to "HTC/OnePlus"
    )
}
