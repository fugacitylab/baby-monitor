package com.babymonitor.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Size
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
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
import com.babymonitor.app.ui.theme.MidnightBg
import com.babymonitor.app.ui.theme.MidnightBorder
import com.babymonitor.app.ui.theme.MidnightSurface
import com.babymonitor.app.ui.theme.MoonbeamAmber
import com.babymonitor.app.ui.theme.SereneEmerald
import com.babymonitor.app.ui.theme.SkyTeal
import com.babymonitor.app.ui.theme.SoftCoral
import com.babymonitor.app.ui.theme.TextPrimary
import com.babymonitor.app.ui.theme.TextSecondary
import com.babymonitor.app.util.TelemetryProvider
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@Composable
fun BabyUnitScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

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
            description = "Baby Unit needs camera and microphone permissions to stream Night Vision video, detect crying/motion, and play talk-back audio.",
            onGrant = { permissionLauncher.launch(requiredPermissions) },
            onBack = onBack
        )
        return
    }

    // Core monitoring state
    val deviceName = remember { NetworkUtils.getDeviceFriendlyName() }
    val pairingPin = remember { NetworkUtils.generatePin() }
    var ipAddress by remember { mutableStateOf(NetworkUtils.getLocalIpv4Address()) }

    var nightVisionMode by remember { mutableStateOf(NightVisionMode.OFF) }
    var preferredNightMode by remember { mutableStateOf(NightVisionMode.IR_MONO) }
    var autoNightVision by remember { mutableStateOf(true) }
    var nightVisionGain by remember { mutableFloatStateOf(2.2f) }
    var torchEnabled by remember { mutableStateOf(false) }
    var screenNightlight by remember { mutableStateOf(false) }
    var stealthDimMode by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var activeLullaby by remember { mutableStateOf(LullabyType.NONE) }
    var lullabyVolume by remember { mutableFloatStateOf(0.55f) }
    var lullabyTimerMinutes by remember { mutableIntStateOf(0) }
    var soundSensitivity by remember { mutableStateOf(SensitivityLevel.MEDIUM) }
    var motionSensitivity by remember { mutableStateOf(SensitivityLevel.MEDIUM) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var connectedParents by remember { mutableIntStateOf(0) }
    var parentTalking by remember { mutableStateOf(false) }
    var liveSoundDb by remember { mutableFloatStateOf(24f) }
    var liveMotionScore by remember { mutableFloatStateOf(0f) }
    var ambientLuminance by remember { mutableIntStateOf(128) }
    var telemetry by remember { mutableStateOf(TelemetryData(deviceName = deviceName)) }

    var showQrDialog by remember { mutableStateOf(false) }
    var showLullabyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var lastSoundAlertMs by remember { mutableLongStateOf(0L) }
    var lastMotionAlertMs by remember { mutableLongStateOf(0L) }
    var lastLowBatteryAlertMs by remember { mutableLongStateOf(0L) }
    var darkSinceMs by remember { mutableLongStateOf(0L) }
    var brightSinceMs by remember { mutableLongStateOf(0L) }

    val frameCounter = remember { AtomicInteger(0) }
    val processor = remember { NightVisionProcessor() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val telemetryProvider = remember { TelemetryProvider(context) }
    val nsdManager = remember { NsdDiscoveryManager(context) }

    val qrBitmap = remember(ipAddress, pairingPin) {
        val uri = NetworkUtils.buildPairingUri(
            host = ipAddress,
            streamPort = NetworkUtils.DEFAULT_STREAM_PORT,
            pin = pairingPin,
            name = deviceName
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
            // Duck/mute nursery mic while parent speaks to prevent acoustic echo loop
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
                            nightVisionGain = cmd.floatValue.coerceIn(1.2f, 4.0f)
                        }
                        MonitorCommand.TOGGLE_TORCH -> {
                            torchEnabled = !torchEnabled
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
                            lullabySynth.play(type, lullabyVolume, cmd.intValue)
                        }
                        MonitorCommand.SET_LULLABY_VOLUME -> {
                            lullabyVolume = cmd.floatValue.coerceIn(0.1f, 1.0f)
                            lullabySynth.setVolume(lullabyVolume)
                        }
                        MonitorCommand.SET_SOUND_SENSITIVITY -> {
                            soundSensitivity = SensitivityLevel.fromName(cmd.value)
                        }
                        MonitorCommand.SET_MOTION_SENSITIVITY -> {
                            motionSensitivity = SensitivityLevel.fromName(cmd.value)
                        }
                    }
                }
            },
            onTalkBackAudio = { pcm ->
                talkBackPlayback.enqueue(pcm)
            },
            onClientCountChanged = { count ->
                ContextCompat.getMainExecutor(context).execute {
                    connectedParents = count
                }
            }
        )
    }

    // Keep screen on & handle stealth dim / soft screen nightlight brightness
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

    // Start & clean up server, audio engines, telemetry, NSD, foreground service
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
            title = "Baby Unit Streaming",
            subtitle = "PIN: $pairingPin • http://$ipAddress:${NetworkUtils.DEFAULT_WEB_PORT}"
        )

        val capture = AudioCaptureEngine { pcmBytes, db ->
            liveSoundDb = db
            server.broadcastAudioFrame(pcmBytes)

            val now = System.currentTimeMillis()
            val sens = soundSensitivity
            if (sens != SensitivityLevel.OFF &&
                db >= sens.soundThresholdDb &&
                !parentTalking &&
                activeLullaby == LullabyType.NONE &&
                now - lastSoundAlertMs > 12_000L
            ) {
                lastSoundAlertMs = now
                server.broadcastAlert(
                    AlertEvent(
                        type = AlertType.SOUND,
                        message = "Loud sound / crying detected (${db.toInt()} dB)",
                        intensity = db.toInt()
                    )
                )
            }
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

    // Bind CameraX whenever lens changes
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

            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            var lastFrameSentMs = 0L
            analysis.setAnalyzer(cameraExecutor) { image ->
                try {
                    val now = System.currentTimeMillis()
                    // Cap at ~14 FPS for silky-smooth, low-heat, low-bandwidth overnight monitoring
                    if (now - lastFrameSentMs < 68L) return@setAnalyzer
                    lastFrameSentMs = now

                    val processed = processor.process(
                        image = image,
                        mode = nightVisionMode,
                        gain = nightVisionGain,
                        mirrorHorizontal = useFrontCamera,
                        jpegQuality = 70
                    )

                    ambientLuminance = processed.ambientLuminance
                    liveMotionScore = processed.motionScore
                    frameCounter.incrementAndGet()

                    // Auto Night Vision hysteresis check
                    if (autoNightVision) {
                        if (nightVisionMode == NightVisionMode.OFF) {
                            if (processed.ambientLuminance < 38) {
                                if (darkSinceMs == 0L) darkSinceMs = now
                                if (now - darkSinceMs > 2800L) {
                                    nightVisionMode = preferredNightMode
                                    darkSinceMs = 0L
                                }
                            } else {
                                darkSinceMs = 0L
                            }
                        } else {
                            if (processed.ambientLuminance > 72) {
                                if (brightSinceMs == 0L) brightSinceMs = now
                                if (now - brightSinceMs > 3800L) {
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

                    server.broadcastVideoFrame(processed.jpegBytes)

                    ContextCompat.getMainExecutor(context).execute {
                        previewBitmap = processed.bitmap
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

    // Apply hardware CameraX torch + exposure compensation boost for true Night Vision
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
                    // Push sensor exposure toward max for genuine dark-room light gathering
                    (range.upper * 0.75f).toInt().coerceIn(range.lower, range.upper)
                } else {
                    0.coerceIn(range.lower, range.upper)
                }
                cam.cameraControl.setExposureCompensationIndex(targetIndex)
            }
        }
    }

    // Periodic telemetry & IP update loop (every 1 second)
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            val fpsNow = frameCounter.getAndSet(0)
            val dev = telemetryProvider.read()
            val currentIp = NetworkUtils.getLocalIpv4Address()
            if (currentIp != "0.0.0.0") ipAddress = currentIp

            val snap = TelemetryData(
                deviceName = deviceName,
                batteryPercent = dev.batteryPercent,
                isCharging = dev.isCharging,
                temperatureCelsius = dev.temperatureCelsius,
                isAmbientTempSensor = dev.isAmbientSensor,
                soundLevelDb = liveSoundDb,
                motionScore = liveMotionScore,
                ambientLuminance = ambientLuminance,
                nightVisionMode = nightVisionMode,
                autoNightVision = autoNightVision,
                nightVisionGain = nightVisionGain,
                torchEnabled = torchEnabled,
                screenNightlightEnabled = screenNightlight,
                useFrontCamera = useFrontCamera,
                activeLullaby = activeLullaby,
                lullabyVolume = lullabyVolume,
                lullabyTimerMinutes = lullabyTimerMinutes,
                soundSensitivity = soundSensitivity,
                motionSensitivity = motionSensitivity,
                connectedParents = connectedParents,
                fps = fpsNow
            )
            telemetry = snap
            server.broadcastTelemetry(snap)

            val now = System.currentTimeMillis()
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
        }
    }

    // Main Baby Unit UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Live processed preview (exact view parent sees, including Night Vision!)
        val bmp = previewBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Baby Camera Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Initializing Nursery Camera...", color = TextSecondary, fontSize = 15.sp)
            }
        }

        // Top Bar Overlay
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

                // Live / Parent count pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xCC0B1120),
                    border = BorderStroke(1.dp, if (connectedParents > 0) SereneEmerald else MidnightBorder)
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
                                .background(if (connectedParents > 0) SereneEmerald else MoonbeamAmber)
                        )
                        Text(
                            text = if (connectedParents > 0) {
                                "$connectedParents Parent Connected"
                            } else {
                                "Ready • PIN $pairingPin"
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
            TelemetryHudBar(telemetry = telemetry)

            if (parentTalking) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SkyTeal.copy(alpha = 0.9f)
                ) {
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
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Connection info strip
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
                            text = "Web Viewer: http://$ipAddress:${NetworkUtils.DEFAULT_WEB_PORT}",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text("Tap for QR", color = SkyTeal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(10.dp))
                SoundLevelMeter(
                    levelDb = liveSoundDb,
                    thresholdDb = soundSensitivity.soundThresholdDb
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        label = "More",
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.weight(1f)
                    )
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

        // Stealth Blackout Overlay (keeps nursery dark & saves OLED battery while streaming)
        if (stealthDimMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { stealthDimMode = false },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Brightness2, contentDescription = null, tint = Color(0xFF28344B), modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Stealth Monitoring Active", color = Color(0xFF3A4A68), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Camera & Mic Streaming • Tap to wake screen", color = Color(0xFF2B374F), fontSize = 12.sp)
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
            onSelectLullaby = { type, mins ->
                activeLullaby = type
                lullabyTimerMinutes = mins
                lullabySynth.play(type, lullabyVolume, mins)
            },
            onVolumeChange = { vol ->
                lullabyVolume = vol
                lullabySynth.setVolume(vol)
            },
            onDismiss = { showLullabyDialog = false }
        )
    }

    if (showSettingsDialog) {
        MonitorSettingsDialog(
            nightVisionMode = nightVisionMode,
            autoNightVision = autoNightVision,
            nightVisionGain = nightVisionGain,
            soundSensitivity = soundSensitivity,
            motionSensitivity = motionSensitivity,
            onNightVisionMode = { mode ->
                autoNightVision = false
                nightVisionMode = mode
                if (mode != NightVisionMode.OFF) preferredNightMode = mode
            },
            onAutoNightVision = { autoNightVision = it },
            onNightVisionGain = { nightVisionGain = it },
            onSoundSensitivity = { soundSensitivity = it },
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
