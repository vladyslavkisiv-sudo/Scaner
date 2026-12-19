# LAN Scanner (Android · Jetpack Compose)

Rootless Android LAN discovery, Ping, and concurrent TCP Port Scanner written in Kotlin with Jetpack Compose and Material 3.

## Download APK

Every push to `main` automatically builds and publishes the latest debug APK:
- **Direct APK download (GitHub Releases):** `https://github.com/vladyslavkisiv-sudo/Scaner/releases/download/latest/LAN-ARP-Scanner-debug.apk`
- **GitHub Actions Artifact:** open the **Actions** tab → **Build Android APK** → download `LAN-ARP-Scanner-debug`.

## Key Features
- **Modern Jetpack Compose + Material 3 dark UI** with bottom navigation (`Сеть`, `Ping`, `Порты`), live streaming results, search & filter chips, device type icons, and a detailed bottom sheet with quick actions (Copy IP/MAC, Open in Browser, Ping, Port Scan).
- **Accurate Wi-Fi subnet detection** via `ConnectivityManager.getLinkProperties()` (supports custom CIDR masks, gateway & DNS detection, and automatically scopes huge `/16` networks to the local `/24` segment).
- **Multi-protocol Hostname & MAC discovery (rootless):**
  - **NetBIOS Node Status (UDP 137)** — resolves Windows/NAS/printer hostnames and real MAC addresses even on Android 10–15.
  - **mDNS / Bonjour (UDP 5353)** with `WifiManager.MulticastLock` — discovers Apple, Chromecast, Android, printers, and IoT friendly names, models, and services.
  - **SSDP / UPnP (UDP 1900)** — reads UPnP device descriptions (`friendlyName`, `manufacturer`, `modelName`).
  - **Direct Gateway DNS PTR (UDP 53)** — queries the router's DNS directly to bypass Android Private DNS (DoT).
  - **HTTP banner / `<title>` grabber** for local web admin panels.
  - **ARP / Neighbor fallback** (`/proc/net/arp` → `ip neigh show`) on Android versions that permit access.
- **TCP RST (`Connection refused`) host detection** to catch firewalled PCs and smartphones that block ICMP.
- **Expanded offline OUI vendor database** + randomized MAC detection.
- **Fast concurrent TCP Port Scanner** (64 workers, presets, service name labels, progress bar, instant stop).
- **Interactive Ping utility** with live Sent/Loss/Min-Avg-Max stats and auto-scrolling monospace terminal.

## Important Android Limitations
On Android 10+ (API 29+) and especially Android 11+ (API 30+), SELinux restricts untrusted apps without root from reading `/proc/net/arp` and kernel neighbor tables. Where OS blocks ARP access, the app transparently explains the restriction and extracts MACs, hostnames, and vendor/model metadata from NetBIOS, mDNS, SSDP, DNS, and HTTP protocols instead.

## Build Locally
Open this folder in Android Studio (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk 35, minSdk 26, Gradle 8.9, JDK 17) and run `:app:assembleDebug`.
