package com.babymonitor.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Range
import android.util.Size
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brightness2
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.babymonitor.app.audio.AudioCaptureEngine
import com.babymonitor.app.audio.AudioPlaybackEngine
import com.babymonitor.app.audio.LullabySynthesizer
import com.babymonitor.app.camera.NightVisionProcessor
import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.AlertType
import com.babymonitor.app.model.LullabyType
import com.babymonitor.app.model.MonitorCommand
import com.babymonitor.app.model.NightVisionMode
import com.babymonitor.app.model.PowerProfile
import com.babymonitor.app.model.SensitivityLevel
import com.babymonitor.app.model.TelemetryData
import com.babymonitor.app.network.BabyMonitorServer
import com.babymonitor.app.network.NetworkUtils
import com.babymonitor.app.network.NsdDiscoveryManager
import com.babymonitor.app.service.MonitorForegroundService
import com.babymonitor.app.ui.components.ControlActionTile
import com.babymonitor.app.ui.components.LullabyPickerDialog
import com.babymonitor.app.ui.components.MonitorSettingsDialog
import com.babymonitor.app.ui.components.PairingQrDialog
import com.babymonitor.app.ui.components.SoundLevelMeter
import com.babymonitor.app.ui.components.TelemetryHudBar
import com.babymonitor.app.ui.components.formatTemp
import com.babymonitor.app.ui.theme.MidnightBg
import com.babymonitor.app.ui.theme.MidnightBorder
import com.babymonitor.app.ui.theme.MidnightSurface
import com.babymonitor.app.ui.theme.MoonbeamAmber
import com.babymonitor.app.ui.theme.SereneEmerald
import com.babymonitor.app.ui.theme.SkyTeal
import com.babymonitor.app.ui.theme.TextPrimary
import com.babymonitor.app.ui.theme.TextSecondary
import com.babymonitor.app.util.SleepTracker
import com.babymonitor.app.util.TelemetryProvider
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun BabyUnitScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("baby_monitor_prefs", Context.MODE_PRIVATE) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    var permissionsGranted by remember {
        mutableStateOf(
            requiredPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionsGranted = requiredPermissions.all { perm ->
            result[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    LaunchedEffect(Unit) {
        if (!permissionsGranted) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    if (!permissionsGranted) {
        PermissionRequestPane(
            title = "Camera & Microphone Access",
            description = "Baby Unit needs camera and microphone permissions to stream Night Vision video, classify crying & motion, and play talk-back audio.",
            onGrant = { permissionLauncher.launch(requiredPermissions) },
            onBack = onBack
        )
        return
    }

    // Core configuration & state (persist PIN across restarts so Pixel PWA / bookmarks stay paired!)
    val deviceName = remember { NetworkUtils.getDeviceFriendlyName() }
    val pairingPin = remember {
        val saved = prefs.getString("baby_pairing_pin", null)
        if (!saved.isNullOrBlank() && saved.length == 6) {
            saved
        } else {
            NetworkUtils.generatePin().also { newPin ->
                prefs.edit().putString("baby_pairing_pin", newPin).apply()
            }
        }
    }
    val qrSessionToken = remember { System.currentTimeMillis() }
    var ipAddress by remember { mutableStateOf(NetworkUtils.getLocalIpv4Address()) }
    var useFahrenheit by remember { mutableStateOf(prefs.getBoolean("use_fahrenheit", false)) }

    var nightVisionMode by remember { mutableStateOf(NightVisionMode.OFF) }
    var preferredNightMode by remember { mutableStateOf(NightVisionMode.IR_MONO) }
    var autoNightVision by remember { mutableStateOf(true) }
    var nightVisionGain by remember { mutableFloatStateOf(2.2f) }
    var temporalDenoise by remember { mutableStateOf(true) }
    var powerProfile by remember { mutableStateOf(PowerProfile.BALANCED) }
    var thermalThrottled by remember { mutableStateOf(false) }

    var torchEnabled by remember { mutableStateOf(false) }
    var screenNightlight by remember { mutableStateOf(false) }
    var stealthDimMode by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }

    var activeLullaby by remember { mutableStateOf(LullabyType.NONE) }
    var lullabyVolume by remember { mutableFloatStateOf(0.55f) }
    var lullabyTimerMinutes by remember { mutableIntStateOf(0) }
    var autoSootheOnCry by remember { mutableStateOf(false) }
    var autoSootheLullaby by remember { mutableStateOf(LullabyType.WOMB_HEARTBEAT) }

    var soundSensitivity by remember { mutableStateOf(SensitivityLevel.MEDIUM) }
    var motionSensitivity by remember { mutableStateOf(SensitivityLevel.MEDIUM) }
    var minSafeTempC by remember { mutableFloatStateOf(18.0f) }
    var maxSafeTempC by remember { mutableFloatStateOf(25.0f) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var connectedParents by remember { mutableIntStateOf(0) }
    var connectedWebViewers by remember { mutableIntStateOf(0) }
    var parentTalking by remember { mutableStateOf(false) }
    var liveSoundDb by remember { mutableFloatStateOf(24f) }
    var isCryingNow by remember { mutableStateOf(false) }
    var liveMotionScore by remember { mutableFloatStateOf(0f) }
    var ambientLuminance by remember { mutableIntStateOf(128) }
    var telemetry by remember { mutableStateOf(TelemetryData(deviceName = deviceName)) }

    var showQrDialog by remember { mutableStateOf(false) }
    var showLullabyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var lastCryAlertMs by remember { mutableLongStateOf(0L) }
    var lastSoundAlertMs by remember { mutableLongStateOf(0L) }
    var lastMotionAlertMs by remember { mutableLongStateOf(0L) }
    var lastLowBatteryAlertMs by remember { mutableLongStateOf(0L) }
    var lastTempAlertMs by remember { mutableLongStateOf(0L) }
    var lastThermalAlertMs by remember { mutableLongStateOf(0L) }
    var darkSinceMs by remember { mutableLongStateOf(0L) }
    var brightSinceMs by remember { mutableLongStateOf(0L) }

    val frameCounter = remember { AtomicInteger(0) }
    val processor = remember { NightVisionProcessor() }
    val sleepTracker = remember { SleepTracker() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val telemetryProvider = remember { TelemetryProvider(context) }
    val nsdManager = remember { NsdDiscoveryManager(context) }

    val qrBitmap = remember(ipAddress, pairingPin, qrSessionToken) {
        val uri = NetworkUtils.buildPairingUri(
            host = ipAddress,
            streamPort = NetworkUtils.DEFAULT_STREAM_PORT,
            webPort = NetworkUtils.DEFAULT_WEB_PORT,
            pin = pairingPin,
            name = deviceName,
            sessionToken = qrSessionToken
        )
        NetworkUtils.generateQrBitmap(uri, 512)
    }

    val lullabySynth = remember {
        LullabySynthesizer(onStoppedByTimer = {
            activeLullaby = LullabyType.NONE
            lullabyTimerMinutes = 0
        })
    }

    var audioCaptureRef by remember { mutableStateOf<AudioCaptureEngine?>(null) }

    val talkBackPlayback = remember {
        AudioPlaybackEngine(onActiveStateChanged = { talking ->
            parentTalking = talking
            audioCaptureRef?.muted = talking
        })
    }

    val server = remember {
        BabyMonitorServer(
            pin = pairingPin,
            streamPort = NetworkUtils.DEFAULT_STREAM_PORT,
            webPort = NetworkUtils.DEFAULT_WEB_PORT,
            onCommand = { cmd ->
                ContextCompat.getMainExecutor(context).execute {
                    when (cmd.action) {
                        MonitorCommand.SET_NIGHT_VISION -> {
                            val target = NightVisionMode.fromName(cmd.value)
                            autoNightVision = false
                            nightVisionMode = target
                            if (target != NightVisionMode.OFF) preferredNightMode = target
                        }
                        MonitorCommand.SET_AUTO_NIGHT -> {
                            autoNightVision = cmd.value.equals("true", ignoreCase = true)
                        }
                        MonitorCommand.SET_NV_GAIN -> {
                            nightVisionGain = cmd.floatValue.coerceIn(1.2f, 4.2f)
                        }
                        MonitorCommand.SET_TEMPORAL_DENOISE -> {
                            temporalDenoise = cmd.value.equals("true", ignoreCase = true)
                        }
                        MonitorCommand.SET_POWER_PROFILE -> {
                            powerProfile = PowerProfile.fromName(cmd.value)
                        }
                        MonitorCommand.TOGGLE_TORCH -> {
                            if (!useFrontCamera) torchEnabled = !torchEnabled
                        }
                        MonitorCommand.TOGGLE_NIGHTLIGHT -> {
                            screenNightlight = !screenNightlight
                            if (screenNightlight) stealthDimMode = false
                        }
                        MonitorCommand.FLIP_CAMERA -> {
                            useFrontCamera = !useFrontCamera
                            if (useFrontCamera) torchEnabled = false
                            processor.resetMotionBaseline()
                        }
                        MonitorCommand.PLAY_LULLABY -> {
                            val type = LullabyType.fromName(cmd.value)
                            activeLullaby = type
                            lullabyTimerMinutes = cmd.intValue
                            if (type != LullabyType.NONE) autoSootheLullaby = type
                            lullabySynth.play(type, lullabyVolume, cmd.intValue)
                        }
                        MonitorCommand.SET_LULLABY_VOLUME -> {
                            lullabyVolume = cmd.floatValue.coerceIn(0.1f, 1.0f)
                            lullabySynth.setVolume(lullabyVolume)
                        }
                        MonitorCommand.SET_AUTO_SOOTHE -> {
                            autoSootheOnCry = cmd.value.equals("true", ignoreCase = true)
                        }
                        MonitorCommand.SET_SOUND_SENSITIVITY -> {
                            soundSensitivity = SensitivityLevel.fromName(cmd.value)
                            audioCaptureRef?.cryThresholdDb = soundSensitivity.soundThresholdDb
                        }
                        MonitorCommand.SET_MOTION_SENSITIVITY -> {
                            motionSensitivity = SensitivityLevel.fromName(cmd.value)
                        }
                        MonitorCommand.SET_SAFE_TEMP_RANGE -> {
                            minSafeTempC = cmd.floatValue.coerceIn(10f, 24f)
                            maxSafeTempC = cmd.intValue.toFloat().coerceIn(22f, 34f)
                        }
                    }
                }
            },
            onTalkBackAudio = { pcm ->
                talkBackPlayback.enqueue(pcm)
            },
            onViewerCountChanged = { nativeCount, webCount ->
                ContextCompat.getMainExecutor(context).execute {
                    connectedParents = nativeCount
                    connectedWebViewers = webCount
                }
            }
        )
    }

    // Keep screen on & apply Stealth OLED Blackout / Warm Nightlight brightness
    DisposableEffect(stealthDimMode, screenNightlight) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val lp = window?.attributes
        if (lp != null) {
            lp.screenBrightness = when {
                stealthDimMode -> 0.01f
                screenNightlight -> 0.45f
                else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            window.attributes = lp
        }
        onDispose { }
    }

    // Lifecycle setup & cleanup
    DisposableEffect(Unit) {
        telemetryProvider.start()
        talkBackPlayback.start()
        server.start()
        nsdManager.registerBabyUnit(
            serviceName = deviceName,
            streamPort = NetworkUtils.DEFAULT_STREAM_PORT,
            webPort = NetworkUtils.DEFAULT_WEB_PORT
        )
        MonitorForegroundService.start(
            context = context,
            role = MonitorForegroundService.ROLE_BABY,
            title = "Baby Unit Pro Streaming",
            subtitle = "PIN: $pairingPin • http://$ipAddress:${NetworkUtils.DEFAULT_WEB_PORT}"
        )

        val capture = AudioCaptureEngine { pcmBytes, db, isSustainedCry ->
            liveSoundDb = db
            isCryingNow = isSustainedCry

            // Save Wi-Fi radio power when nobody is listening
            if (server.hasActiveAudioListeners()) {
                server.broadcastAudioFrame(pcmBytes)
            }

            val now = System.currentTimeMillis()
            val sens = soundSensitivity
            if (sens != SensitivityLevel.OFF && !parentTalking && activeLullaby == LullabyType.NONE) {
                if (isSustainedCry && now - lastCryAlertMs > 18_000L) {
                    lastCryAlertMs = now
                    lastSoundAlertMs = now
                    server.broadcastAlert(
                        AlertEvent(
                            type = AlertType.CRY,
                            message = "Sustained baby crying detected (${db.toInt()} dB)",
                            intensity = db.toInt()
                        )
                    )
                    if (autoSootheOnCry) {
                        ContextCompat.getMainExecutor(context).execute {
                            val soothe = if (autoSootheLullaby == LullabyType.NONE) {
                                LullabyType.WOMB_HEARTBEAT
                            } else {
                                autoSootheLullaby
                            }
                            activeLullaby = soothe
                            lullabyTimerMinutes = 15
                            lullabySynth.play(soothe, lullabyVolume, 15)
                        }
                    }
                } else if (db >= (sens.soundThresholdDb + 5f) && now - lastSoundAlertMs > 14_000L) {
                    lastSoundAlertMs = now
                    server.broadcastAlert(
                        AlertEvent(
                            type = AlertType.SOUND,
                            message = "Sudden nursery noise (${db.toInt()} dB)",
                            intensity = db.toInt()
                        )
                    )
                }
            }
        }.apply {
            cryThresholdDb = soundSensitivity.soundThresholdDb
        }
        audioCaptureRef = capture
        capture.start()

        onDispose {
            capture.stop()
            audioCaptureRef = null
            talkBackPlayback.stop()
            lullabySynth.stop()
            server.stop()
            nsdManager.unregisterBabyUnit()
            telemetryProvider.stop()
            processor.release()
            cameraExecutor.shutdown()
            MonitorForegroundService.stop(context)

            activity?.window?.let { win ->
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = win.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
    }

    // Bind CameraX with Camera2 low-light AE FPS range optimization & Smart Power Governor
    DisposableEffect(useFrontCamera) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            val provider = providerFuture.get()
            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val analysisBuilder = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)

            // Allow longer sensor shutter integration (down to 8fps) so dark rooms gather 2-3x more light
            runCatching {
                Camera2Interop.Extender(analysisBuilder)
                    .setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                        Range(8, 18)
                    )
            }

            val analysis = analysisBuilder.build()

            var lastFrameProcessedMs = 0L
            analysis.setAnalyzer(cameraExecutor) { image ->
                try {
                    val now = System.currentTimeMillis()
                    val hasViewers = server.hasActiveVideoViewers()
                    val needPreview = !stealthDimMode && !screenNightlight

                    // SMART POWER & THERMAL GOVERNOR
                    val effectiveProfile = if (thermalThrottled) PowerProfile.ECO else powerProfile
                    val targetFps = when {
                        !hasViewers && !needPreview -> 2 // Ultra-low-power sensor-only mode!
                        !hasViewers -> 5 // Local preview idle
                        else -> effectiveProfile.targetFps
                    }
                    val minIntervalMs = (1000L / targetFps.coerceAtLeast(1))
                    if (now - lastFrameProcessedMs < minIntervalMs) return@setAnalyzer
                    lastFrameProcessedMs = now

                    val processed = processor.process(
                        image = image,
                        mode = nightVisionMode,
                        gain = nightVisionGain,
                        temporalDenoise = temporalDenoise,
                        mirrorHorizontal = useFrontCamera,
                        jpegQuality = effectiveProfile.jpegQuality,
                        needEncodeJpeg = hasViewers,
                        needPreviewBitmap = needPreview,
                        downscaleHalf = effectiveProfile == PowerProfile.ECO
                    )

                    ambientLuminance = processed.ambientLuminance
                    liveMotionScore = processed.motionScore
                    if (hasViewers || needPreview) {
                        frameCounter.incrementAndGet()
                    }

                    // Auto Night Vision hysteresis
                    if (autoNightVision) {
                        if (nightVisionMode == NightVisionMode.OFF) {
                            if (processed.ambientLuminance < 40) {
                                if (darkSinceMs == 0L) darkSinceMs = now
                                if (now - darkSinceMs > 2600L) {
                                    nightVisionMode = preferredNightMode
                                    darkSinceMs = 0L
                                }
                            } else {
                                darkSinceMs = 0L
                            }
                        } else {
                            if (processed.ambientLuminance > 74) {
                                if (brightSinceMs == 0L) brightSinceMs = now
                                if (now - brightSinceMs > 3600L) {
                                    nightVisionMode = NightVisionMode.OFF
                                    brightSinceMs = 0L
                                }
                            } else {
                                brightSinceMs = 0L
                            }
                        }
                    }

                    // Motion alert trigger
                    val mSens = motionSensitivity
                    if (mSens != SensitivityLevel.OFF &&
                        processed.motionScore >= mSens.motionThreshold &&
                        now - lastMotionAlertMs > 15_000L
                    ) {
                        lastMotionAlertMs = now
                        server.broadcastAlert(
                            AlertEvent(
                                type = AlertType.MOTION,
                                message = "Movement detected in crib (${processed.motionScore.toInt()}%)",
                                intensity = processed.motionScore.toInt()
                            )
                        )
                    }

                    processed.jpegBytes?.let { server.broadcastVideoFrame(it) }

                    processed.previewBitmap?.let { bmp ->
                        ContextCompat.getMainExecutor(context).execute {
                            previewBitmap = bmp
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    image.close()
                }
            }

            runCatching {
                provider.unbindAll()
                cameraRef = provider.bindToLifecycle(lifecycleOwner, selector, analysis)
            }
        }

        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
        }
    }

    // Hardware CameraX torch + dark-room exposure boost
    LaunchedEffect(cameraRef, torchEnabled, nightVisionMode) {
        val cam = cameraRef ?: return@LaunchedEffect
        runCatching {
            if (cam.cameraInfo.hasFlashUnit()) {
                cam.cameraControl.enableTorch(torchEnabled && !useFrontCamera)
            }
        }
        runCatching {
            val expState = cam.cameraInfo.exposureState
            if (expState.isExposureCompensationSupported) {
                val range = expState.exposureCompensationRange
                val targetIndex = if (nightVisionMode != NightVisionMode.OFF) {
                    (range.upper * 0.78f).toInt().coerceIn(range.lower, range.upper)
                } else {
                    0.coerceIn(range.lower, range.upper)
                }
                cam.cameraControl.setExposureCompensationIndex(targetIndex)
            }
        }
    }

    // 1-second telemetry, sleep tracker, thermal guardian, and safe-temp alert loop
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            val fpsNow = frameCounter.getAndSet(0)
            val dev = telemetryProvider.read()
            val currentIp = NetworkUtils.getLocalIpv4Address()
            if (currentIp != "0.0.0.0") ipAddress = currentIp

            // Thermal & Low-Battery Auto-Eco Guardian
            val shouldThrottle = dev.batteryTempCelsius >= 41.0f ||
                (dev.batteryPercent <= 18 && !dev.isCharging)
            val now = System.currentTimeMillis()
            if (shouldThrottle && !thermalThrottled && dev.batteryTempCelsius >= 41.0f && now - lastThermalAlertMs > 300_000L) {
                lastThermalAlertMs = now
                server.broadcastAlert(
                    AlertEvent(
                        type = AlertType.THERMAL,
                        message = "Baby Unit warm (${formatTemp(dev.batteryTempCelsius, useFahrenheit)}) — switched to Eco cooling mode"
                    )
                )
            }
            thermalThrottled = shouldThrottle

            val sleepSummary = sleepTracker.tickOneSecond(
                soundDb = liveSoundDb,
                isCrying = isCryingNow,
                motionScore = liveMotionScore,
                soundThresholdDb = soundSensitivity.soundThresholdDb,
                motionThreshold = motionSensitivity.motionThreshold
            )

            val snap = TelemetryData(
                deviceName = deviceName,
                batteryPercent = dev.batteryPercent,
                isCharging = dev.isCharging,
                temperatureCelsius = dev.temperatureCelsius,
                isAmbientTempSensor = dev.isAmbientSensor,
                batteryTempCelsius = dev.batteryTempCelsius,
                thermalThrottled = thermalThrottled,
                soundLevelDb = liveSoundDb,
                isCrying = isCryingNow,
                motionScore = liveMotionScore,
                ambientLuminance = ambientLuminance,
                nightVisionMode = nightVisionMode,
                autoNightVision = autoNightVision,
                nightVisionGain = nightVisionGain,
                temporalDenoise = temporalDenoise,
                powerProfile = powerProfile,
                torchEnabled = torchEnabled,
                screenNightlightEnabled = screenNightlight,
                useFrontCamera = useFrontCamera,
                activeLullaby = activeLullaby,
                lullabyVolume = lullabyVolume,
                lullabyTimerMinutes = lullabyTimerMinutes,
                autoSootheOnCry = autoSootheOnCry,
                autoSootheLullaby = autoSootheLullaby,
                soundSensitivity = soundSensitivity,
                motionSensitivity = motionSensitivity,
                minSafeTempC = minSafeTempC,
                maxSafeTempC = maxSafeTempC,
                sleepState = sleepSummary.state,
                sleepStateDurationSec = sleepSummary.stateDurationSec,
                totalSleepSec = sleepSummary.totalSleepSec,
                wakeupCount = sleepSummary.wakeupCount,
                connectedParents = connectedParents,
                connectedWebViewers = connectedWebViewers,
                fps = fpsNow
            )
            telemetry = snap
            server.broadcastTelemetry(snap)

            // Low battery warning
            if (dev.batteryPercent <= 15 && !dev.isCharging && now - lastLowBatteryAlertMs > 180_000L) {
                lastLowBatteryAlertMs = now
                server.broadcastAlert(
                    AlertEvent(
                        type = AlertType.LOW_BATTERY,
                        message = "Baby Unit battery low (${dev.batteryPercent}%) — plug in charger",
                        intensity = dev.batteryPercent
                    )
                )
            }

            // Nursery Safe Temperature Range warning
            if ((dev.temperatureCelsius < minSafeTempC || dev.temperatureCelsius > maxSafeTempC) &&
                now - lastTempAlertMs > 300_000L
            ) {
                lastTempAlertMs = now
                val label = if (dev.temperatureCelsius > maxSafeTempC) "Nursery warm" else "Nursery cool"
                server.broadcastAlert(
                    AlertEvent(
                        type = AlertType.TEMPERATURE,
                        message = "$label: ${formatTemp(dev.temperatureCelsius, useFahrenheit)}",
                        intensity = dev.temperatureCelsius.toInt()
                    )
                )
            }
        }
    }

    val totalViewers = connectedParents + connectedWebViewers

    // Main Baby Unit UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val bmp = previewBitmap
        if (bmp != null && !stealthDimMode) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Baby Camera Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!stealthDimMode) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Initializing Nursery Camera...", color = TextSecondary, fontSize = 15.sp)
            }
        }

        // Top Bar Overlay
        if (!stealthDimMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B1120),
                        border = BorderStroke(1.dp, MidnightBorder)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xCC0B1120),
                        border = BorderStroke(1.dp, if (totalViewers > 0) SereneEmerald else MidnightBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (totalViewers > 0) SereneEmerald else MoonbeamAmber)
                            )
                            Text(
                                text = if (totalViewers > 0) {
                                    "$totalViewers Watching • ${powerProfile.label}"
                                } else {
                                    "Eco Standby • PIN $pairingPin"
                                },
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B1120),
                        border = BorderStroke(1.dp, SkyTeal.copy(alpha = 0.6f))
                    ) {
                        IconButton(onClick = { showQrDialog = true }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = "Pairing QR", tint = SkyTeal)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                TelemetryHudBar(
                    telemetry = telemetry,
                    useFahrenheit = useFahrenheit,
                    onToggleTempUnit = {
                        useFahrenheit = !useFahrenheit
                        prefs.edit().putBoolean("use_fahrenheit", useFahrenheit).apply()
                    }
                )

                if (parentTalking) {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = SkyTeal.copy(alpha = 0.92f)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = Color(0xFF061B2B), modifier = Modifier.size(16.dp))
                            Text("Parent Speaking...", color = Color(0xFF061B2B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Bottom Controls Sheet
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = Color(0xDC090E1A),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, MidnightBorder)
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showQrDialog = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PIN: ${pairingPin.chunked(3).joinToString(" ")}  •  $ipAddress",
                                color = MoonbeamAmber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Web (Video+Audio): http://$ipAddress:${NetworkUtils.DEFAULT_WEB_PORT}",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text("Tap QR", color = SkyTeal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(9.dp))
                    SoundLevelMeter(
                        levelDb = liveSoundDb,
                        thresholdDb = soundSensitivity.soundThresholdDb
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        ControlActionTile(
                            icon = Icons.Rounded.Bedtime,
                            label = nightVisionMode.shortLabel,
                            active = nightVisionMode != NightVisionMode.OFF,
                            accentColor = SereneEmerald,
                            onClick = {
                                autoNightVision = false
                                nightVisionMode = nightVisionMode.next()
                                if (nightVisionMode != NightVisionMode.OFF) {
                                    preferredNightMode = nightVisionMode
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            label = "Torch",
                            active = torchEnabled,
                            accentColor = MoonbeamAmber,
                            onClick = { if (!useFrontCamera) torchEnabled = !torchEnabled },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            active = useFrontCamera,
                            onClick = {
                                useFrontCamera = !useFrontCamera
                                if (useFrontCamera) torchEnabled = false
                                processor.resetMotionBaseline()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.MusicNote,
                            label = if (activeLullaby == LullabyType.NONE) "Lullaby" else "Playing",
                            active = activeLullaby != LullabyType.NONE,
                            accentColor = MoonbeamAmber,
                            onClick = { showLullabyDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.VisibilityOff,
                            label = "Dim",
                            active = stealthDimMode,
                            onClick = {
                                stealthDimMode = true
                                screenNightlight = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.Tune,
                            label = "Pro",
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Soft Warm Amber Screen Nightlight Overlay
        if (screenNightlight && !stealthDimMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD8FFB347))
                    .clickable { screenNightlight = false },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.LightMode, contentDescription = null, tint = Color(0xFF422006), modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Soft Nursery Nightlight Active", color = Color(0xFF422006), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Tap anywhere to dismiss", color = Color(0xFF713F12), fontSize = 13.sp)
                }
            }
        }

        // OLED Stealth Blackout Mode (saves maximum battery & keeps nursery pitch dark)
        if (stealthDimMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { stealthDimMode = false },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Brightness2, contentDescription = null, tint = Color(0xFF263248), modifier = Modifier.size(38.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (totalViewers > 0) "Stealth Streaming (${powerProfile.label})" else "Ultra-Low-Power Standby",
                        color = Color(0xFF394A67),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Keep open in Dim mode (don't lock with Power button)", color = Color(0xFF32435F), fontSize = 11.5.sp)
                    Text("Tap anywhere to wake screen", color = Color(0xFF28344B), fontSize = 11.sp)
                }
            }
        }
    }

    if (showQrDialog) {
        PairingQrDialog(
            ipAddress = ipAddress,
            streamPort = NetworkUtils.DEFAULT_STREAM_PORT,
            webPort = NetworkUtils.DEFAULT_WEB_PORT,
            pin = pairingPin,
            qrBitmap = qrBitmap,
            onDismiss = { showQrDialog = false }
        )
    }

    if (showLullabyDialog) {
        LullabyPickerDialog(
            activeLullaby = activeLullaby,
            volume = lullabyVolume,
            autoSootheOnCry = autoSootheOnCry,
            onSelectLullaby = { type, mins ->
                activeLullaby = type
                lullabyTimerMinutes = mins
                if (type != LullabyType.NONE) autoSootheLullaby = type
                lullabySynth.play(type, lullabyVolume, mins)
            },
            onVolumeChange = { vol ->
                lullabyVolume = vol
                lullabySynth.setVolume(vol)
            },
            onToggleAutoSoothe = { autoSootheOnCry = it },
            onDismiss = { showLullabyDialog = false }
        )
    }

    if (showSettingsDialog) {
        MonitorSettingsDialog(
            nightVisionMode = nightVisionMode,
            autoNightVision = autoNightVision,
            nightVisionGain = nightVisionGain,
            temporalDenoise = temporalDenoise,
            powerProfile = powerProfile,
            soundSensitivity = soundSensitivity,
            motionSensitivity = motionSensitivity,
            onNightVisionMode = { mode ->
                autoNightVision = false
                nightVisionMode = mode
                if (mode != NightVisionMode.OFF) preferredNightMode = mode
            },
            onAutoNightVision = { autoNightVision = it },
            onNightVisionGain = { nightVisionGain = it },
            onTemporalDenoise = { temporalDenoise = it },
            onPowerProfile = { powerProfile = it },
            onSoundSensitivity = {
                soundSensitivity = it
                audioCaptureRef?.cryThresholdDb = it.soundThresholdDb
            },
            onMotionSensitivity = { motionSensitivity = it },
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
fun PermissionRequestPane(
    title: String,
    description: String,
    onGrant: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightBg)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(description, color = TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onGrant,
            colors = ButtonDefaults.buttonColors(containerColor = SkyTeal),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Grant Permissions", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = MidnightSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Back", color = TextPrimary)
        }
    }
}
