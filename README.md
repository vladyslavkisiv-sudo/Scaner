# NetTools SSH (Android · Jetpack Compose)

Rootless Android LAN discovery, Ping, concurrent TCP/UDP Port Scanner, and interactive **SSH Terminal** written in Kotlin with Jetpack Compose and Material 3.

> **Side-by-side install:** Uses a dedicated application ID (`com.vladyslavkisiv.nettoolsssh`) and app name (`NetTools SSH`) so it can be installed alongside the older `LAN Scanner` (`com.example.lanarpscanner`) without conflicts.

## Download APK

Every push to `main` automatically builds and publishes the latest debug APK:
- **Direct APK download (GitHub Releases):** `https://github.com/vladyslavkisiv-sudo/Scaner/releases/download/latest/NetTools-SSH-debug.apk`
- **GitHub Actions Artifact:** open the **Actions** tab → **Build Android APK** → download `NetTools-SSH-debug`.

## Key Features
- **Modern Jetpack Compose + Material 3 dark UI** with 4 bottom navigation tabs (`Сеть`, `Ping`, `Порты`, `SSH`), modular screens, live streaming results, search & filter reset, and a device detail sheet with quick actions (`Ping`, `Порты`, `SSH`, Copy IP/MAC, Open in Browser).
- **Interactive SSH Terminal (`SSH` tab):**
  - Persistent PTY shell session powered by JSch (`com.github.mwiede:jsch`) that stays alive across tab switches.
  - Password and Private Key (PEM / OpenSSH + optional passphrase) authentication.
  - **Trust-On-First-Use (TOFU) host-key verification:** verifies and stores SHA-256 server fingerprints locally and warns loudly if a saved host's key changes.
  - Clean ANSI stripping, quick keys (`Ctrl+C`, `Ctrl+D`, `Tab`, `ls -la`, `uname -a`, `df -h`, `clear`), and one-tap log copy.
- **Accurate Wi-Fi subnet detection** via `ConnectivityManager.getLinkProperties()` (custom CIDR masks, gateway & DNS detection, automatic `/24` scoping for large subnets).
- **Multi-protocol rootless LAN discovery:** NetBIOS Node Status (UDP 137), mDNS/Bonjour (UDP 5353), SSDP/UPnP (UDP 1900 with strict sender-IP validation), direct Gateway DNS PTR (UDP 53), HTTP banners, TCP RST detection, and ARP/neighbor fallback with bounded timeout.
- **Concurrent TCP / UDP Port Scanner** (64 workers, presets, service labels, progress bar, instant stop).
- **Interactive Ping utility** with strict host validation (blocks flag injection), live Sent/Loss/Min-Avg-Max stats, and monospace console.
- **Automated CI:** builds debug APK and runs JUnit tests (`:app:testDebugUnitTest`) on every PR and push to `main`.

## Build Locally
Open this folder in Android Studio (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk 35, minSdk 26, Gradle 8.9, JDK 17) and run `:app:assembleDebug` or `:app:testDebugUnitTest`.
