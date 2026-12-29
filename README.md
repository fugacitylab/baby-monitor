# Baby Monitor Pro (Android)

A specialist, private, zero-cloud Android baby monitor built with Kotlin, Jetpack Compose, and CameraX/Camera2. Engineered for **all-night battery efficiency**, **cool operation**, and **true low-light Night Vision** across Android 8.0 (API 26) through Android 15+ devices on local Wi-Fi — plus an embedded browser viewer with live video **and** live audio.

## Pro Capabilities (v2.0.0)

### 1. Specialist Night Vision Engine
- **4 Vision Modes**:
  - **Pro IR Monochrome** — crisp silver infrared baby-monitor view
  - **Starlight Color Night Vision** — lifts dark-room shadows while keeping natural colors & suppressing shadow chroma noise
  - **Green NVG** — classic phosphor-green night vision
  - **Standard Day Color**
- **Motion-Adaptive 3DNR Temporal Denoising**: Smooths stationary dark-room ISO grain across frames while snapping instantly on baby movement (zero ghosting).
- **Camera2 Low-Light Sensor Tuning**: Slows sensor AE frame-rate range (`8–18 fps`) + boosts hardware exposure compensation so dark rooms gather 2–3× more real light.
- **Auto Night Vision**: Automatically switches on when nursery lights turn off (with anti-flicker hysteresis) and off when lights return.
- **Adjustable Low-Light Gain (`1.2x–4.2x`)** with soft highlight knee so nursery nightlights never blow out the frame.

### 2. Overnight Battery Life & Thermal Performance
- **Zero-Allocation Direct-Rotated Pipeline**: Eliminates per-frame `Bitmap` & `Matrix` allocations to minimize GC pauses and CPU heat.
- **Zero-Viewer Sensor-Only Standby**: When no Parent Unit or Web Viewer is watching and Stealth Dim is active, automatically drops to **2 FPS `<1ms` Y-grid sensing** (no JPEG encoding, no UI rendering) — cutting CPU/battery usage dramatically while still monitoring motion & darkness.
- **3 Power Profiles**:
  - **Eco Overnight**: 7 FPS, half-scale resolution, cool all-night battery saver
  - **Balanced**: 12 FPS, 640×480 sweet spot
  - **HD Pro**: 16 FPS, high-clarity JPEG
- **Thermal & Low-Battery Auto-Eco Guardian**: Automatically steps down to Eco cooling mode if device battery reaches `41°C` or drops below `18%` unplugged, alerting the Parent Unit.
- **OLED Stealth Blackout Mode**: Turns Baby Unit screen black at 1% brightness and skips local preview rendering so the nursery stays dark and OLED power stays near zero.
- **VOX Smart Audio Gate**: Parent Unit stays completely silent (zero speaker hiss, lower radio/speaker drain) until nursery sound crosses threshold, then opens smoothly with a 5-second hang timer.

### 3. Pro Parenting & Safety Features
- **Acoustic Baby Cry Classifier**: Uses vocal frequency zero-crossing rate + 3.2s rolling cadence to distinguish sustained crying (`Baby Crying`) from brief coughs or door clicks (`Sound Detected`).
- **Auto-Soothe on Cry**: Optionally starts a gentle 15-minute soothing sound automatically when crying is detected.
- **6 Built-In Synthesized Lullabies & Soothing Sounds**: White Noise, Gentle Rain, Ocean Shush, Womb Heartbeat (68 BPM), Twinkle Star, and Brahms' Lullaby with remote volume & sleep timer (`15m / 30m / 60m / Continuous`).
- **Two-Way Audio (Hold-to-Talk)** with automatic nursery mic ducking to prevent echo loops.
- **Sleep Analytics & 60s Activity Sparkline**: Tracks `Sleeping / Stirring / Awake` duration, total session sleep, wakeups, and plots a live 60-second Sound + Motion waveform.
- **Built-In Feeding, Diaper, Nap & Medicine Care Log**: Quick 1-tap logging with elapsed timers (`Last Fed: 1h 45m ago`) right inside the Parent Unit.
- **Safe Nursery Temperature Monitoring (°C / °F)**: One-tap unit toggle with comfort coloring and warm/cool range alerts.
- **Auto-Snapshot on Cry & One-Tap Gallery Snapshots** saved to `Pictures/BabyMonitor`.
- **Embedded Web Viewer (`http://<baby-unit-ip>:8443`)**: PIN-protected live MJPEG video, **live browser WAV audio**, snapshot download, sleep status, power profile, night vision, and lullaby controls on any phone, tablet, or laptop.

## Download & Install on Android

1. Open the [**Releases**](https://github.com/fugacitylab/baby-monitor/releases/latest) page on your Android phone.
2. Download **`BabyMonitor-v2.0.0.apk`**.
3. Tap the downloaded APK and allow **Install unknown apps** if prompted.
4. Connect both Android devices to the same home Wi-Fi:
   - Open **Baby Unit** on the nursery device (tap **Dim** for overnight stealth mode).
   - Open **Parent Unit** on your device and tap the auto-discovered nursery or **Scan Baby Unit QR Code**.

## Building from Source

```bash
./gradlew assembleDebug
# or with keystore.properties configured:
./gradlew assembleRelease
```
