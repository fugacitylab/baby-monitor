# Baby Monitor (Android)

A private, zero-cloud Android baby monitor app built with Kotlin, Jetpack Compose, and CameraX. Works across Android devices (Android 8.0 / API 26 through Android 15+) on your local Wi-Fi network — plus includes an embedded PIN-protected browser viewer so any phone, tablet, or laptop on Wi-Fi can watch too.

## Capabilities

- **Dual-Role Single APK**: Install the same APK on two Android devices — set one as **Baby Unit** (crib camera & mic) and one as **Parent Unit** (live viewer & alerts).
- **Multi-Mode Night Vision**:
  - **IR Monochrome** and **Green NVG** modes with adaptive dark-room contrast stretching, gamma boost, low-light noise smoothing, and hardware CameraX exposure boost.
  - **Auto Night Vision** automatically switches on when the nursery goes dark and off when lights come on.
  - Adjustable **Low-Light Gain (1.2x–4.0x)**.
- **Two-Way Audio (Talk-Back)**:
  - Continuous 16kHz nursery audio streaming with live dB level meter.
  - **Hold-to-Talk** button on Parent Unit with automatic echo/mic ducking on Baby Unit.
- **Smart Cry / Sound & Motion Detection**:
  - Adjustable sensitivity (`Off / Low / Medium / High`) for both sound/cry and visual motion detection.
  - Instant vibration, push notification alerts, and timestamped Alert Timeline.
- **6 Built-In Lullabies & Soothing Sounds**:
  - White Noise, Gentle Rain, Ocean Shush, Womb Heartbeat, Twinkle Star, and Brahms' Lullaby — remotely controllable with volume & sleep timer (`15m / 30m / 60m / Continuous`).
- **Nursery Controls & Power Safety**:
  - Remote Flashlight/Torch, Soft Amber Screen Nightlight Glow, Front/Back Camera Flip, Pinch-to-Zoom (1x–4x), and One-Tap Gallery Snapshots (`Pictures/BabyMonitor`).
  - **Stealth Dim Mode** blacks out the Baby Unit screen to keep the nursery dark while keeping streaming alive via Foreground Service + WakeLock.
  - Live Baby Unit Battery %, Charging status, Temperature telemetry, Low-Battery warning, and automatic Wi-Fi reconnect alarm.
- **Private & Easy Pairing**:
  - 100% local Wi-Fi (video/audio never leaves your home network).
  - Automatic mDNS Wi-Fi discovery, **QR Code pairing**, manual IP+PIN entry, and an embedded **Web Viewer** at `http://<baby-unit-ip>:8443`.

## Download & Install on Android

1. Open the **Releases** section of this private repository on your Android phone.
2. Download `BabyMonitor-v1.0.0.apk`.
3. Tap the downloaded APK and allow **Install unknown apps** if prompted.
4. Install on both Android devices connected to the same Wi-Fi network:
   - Open **Baby Unit** on the nursery device.
   - Open **Parent Unit** on your device and either tap the auto-discovered nursery or scan the QR code.

## Building from Source

```bash
./gradlew assembleDebug
# or with keystore.properties configured:
./gradlew assembleRelease
```
