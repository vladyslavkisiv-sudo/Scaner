# LAN ARP Scanner (Android)

A rootless Android LAN discovery prototype written in Kotlin.

## Build an APK automatically with GitHub Actions

1. Create a new **public or private** repository on GitHub.
2. Upload the contents of this project folder to the repository (the `.github/workflows/build-apk.yml` file must be included).
3. Open the repository's **Actions** tab and select **Build Android APK**.
4. Press **Run workflow** (or push a commit to the `main` branch).
5. When the workflow finishes successfully, open its run and find **Artifacts** at the bottom.
6. Download `LAN-ARP-Scanner-debug`, unzip it, and install `app-debug.apk` on your Android phone. If Android asks, allow installation from that source.

The generated debug APK is suitable for testing and personal installation. It is not a Play Store release build and is not signed with a private release key.

## Current implementation
- Detects the Wi-Fi IPv4 subnet from its actual netmask (not hard-coded to /24); limits scans to 4094 hosts for safety.
- Uses Android reachability checks and TCP connection attempts to trigger kernel neighbor resolution.
- Reads `/proc/net/arp` if Android permits access.
- Resolves reverse DNS hostnames.
- Checks a short list of common TCP ports using bounded parallel workers.
- Provides a cancellable custom TCP port-range scan with progress reporting and strict range validation.
- Uses a small offline OUI starter map for vendor labels; unknown prefixes are reported honestly.
- Dark native Android UI.

## Important limitations
Android apps without root cannot freely inject raw Ethernet ARP frames. This prototype uses kernel neighbor discovery indirectly; it is not equivalent to a raw ARP broadcast scanner. Devices that do not respond to ICMP/TCP probes may not be discovered. `/proc/net/arp` visibility varies by Android build. Android may also restrict access to MAC addresses and network details. The bundled OUI map is still intentionally small; vendor recognition is best-effort and a complete IEEE registry is not bundled yet.

## Reliability and security notes\n- Long-running scans run off the UI thread and can be cancelled; the ping process is explicitly terminated on Stop and when the activity is destroyed.\n- TCP port scans use a bounded batch queue instead of creating a task for every port at once.\n- Cleartext traffic is not globally enabled in the app manifest.\n- Rootless discovery remains best-effort: a device that does not answer probes and is absent from the neighbor cache cannot be guaranteed to appear.\n\n## Build locally

Open this folder in Android Studio (recent version), allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compileSdk 35, minSdk 26, Gradle 8.9, and JDK 17.

No special permissions or root access are requested. Scanning is intended for networks you own or are authorized to assess.
