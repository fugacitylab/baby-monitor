package com.babymonitor.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.babymonitor.app.audio.AudioCaptureEngine
import com.babymonitor.app.audio.AudioPlaybackEngine
import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.LullabyType
import com.babymonitor.app.model.MonitorCommand
import com.babymonitor.app.model.NightVisionMode
import com.babymonitor.app.network.ConnectionState
import com.babymonitor.app.network.NetworkUtils
import com.babymonitor.app.network.NsdDiscoveryManager
import com.babymonitor.app.network.ParentMonitorClient
import com.babymonitor.app.service.MonitorForegroundService
import com.babymonitor.app.ui.components.AlertLogDialog
import com.babymonitor.app.ui.components.ControlActionTile
import com.babymonitor.app.ui.components.LullabyPickerDialog
import com.babymonitor.app.ui.components.MonitorSettingsDialog
import com.babymonitor.app.ui.components.QrScannerDialog
import com.babymonitor.app.ui.components.SoundLevelMeter
import com.babymonitor.app.ui.components.TelemetryHudBar
import com.babymonitor.app.ui.theme.MidnightBg
import com.babymonitor.app.ui.theme.MidnightBorder
import com.babymonitor.app.ui.theme.MidnightSurface
import com.babymonitor.app.ui.theme.MidnightSurfaceVariant
import com.babymonitor.app.ui.theme.MoonbeamAmber
import com.babymonitor.app.ui.theme.SereneEmerald
import com.babymonitor.app.ui.theme.SkyTeal
import com.babymonitor.app.ui.theme.SoftCoral
import com.babymonitor.app.ui.theme.TextPrimary
import com.babymonitor.app.ui.theme.TextSecondary
import com.babymonitor.app.util.SnapshotHelper

@Composable
fun ParentUnitScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("baby_monitor_prefs", Context.MODE_PRIVATE) }

    var hostInput by remember { mutableStateOf(prefs.getString("last_host", "") ?: "") }
    var portInput by remember { mutableStateOf(prefs.getString("last_port", NetworkUtils.DEFAULT_STREAM_PORT.toString()) ?: NetworkUtils.DEFAULT_STREAM_PORT.toString()) }
    var pinInput by remember { mutableStateOf(prefs.getString("last_pin", "") ?: "") }

    var audioMuted by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showLullabyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAlertLog by remember { mutableStateOf(false) }
    var unreadAlerts by remember { mutableIntStateOf(0) }
    val alerts = remember { mutableStateListOf<AlertEvent>() }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Permissions for Talk-Back Mic, QR Camera, and Notifications
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    val nsdManager = remember { NsdDiscoveryManager(context) }
    val discoveredUnits by nsdManager.discoveredUnits.collectAsState()

    val audioPlayback = remember { AudioPlaybackEngine() }

    val client = remember {
        ParentMonitorClient(
            onAudioReceived = { pcm ->
                audioPlayback.enqueue(pcm)
            },
            onAlertReceived = { alert ->
                ContextCompat.getMainExecutor(context).execute {
                    alerts.add(0, alert)
                    while (alerts.size > 60) alerts.removeAt(alerts.lastIndex)
                    unreadAlerts++
                    vibrateAlert(context)
                    MonitorForegroundService.postAlertNotification(context, alert)
                }
            }
        )
    }

    val talkBackCapture = remember {
        AudioCaptureEngine { pcmBytes, _ ->
            client.sendTalkBackAudio(pcmBytes)
        }
    }

    val connectionState by client.connectionState.collectAsState()
    val latestFrame by client.latestFrame.collectAsState()
    val telemetry by client.telemetry.collectAsState()

    // Start NSD discovery while disconnected
    DisposableEffect(Unit) {
        nsdManager.startDiscovery()
        audioPlayback.start()
        onDispose {
            nsdManager.stopDiscovery()
            talkBackCapture.stop()
            audioPlayback.stop()
            client.disconnect()
            MonitorForegroundService.stop(context)
        }
    }

    // Start foreground service while connected so alerts & background audio stay active
    LaunchedEffect(connectionState) {
        when (val st = connectionState) {
            is ConnectionState.Connected -> {
                MonitorForegroundService.start(
                    context = context,
                    role = MonitorForegroundService.ROLE_PARENT,
                    title = "Monitoring ${telemetry.deviceName}",
                    subtitle = "Connected to ${st.host} over Wi-Fi"
                )
            }
            is ConnectionState.Disconnected, is ConnectionState.AuthFailed -> {
                MonitorForegroundService.stop(context)
            }
            else -> Unit
        }
    }

    fun startConnection(host: String, port: Int, pin: String) {
        val cleanHost = host.trim()
        val cleanPin = pin.trim()
        if (cleanHost.isEmpty() || cleanPin.length < 4) {
            Toast.makeText(context, "Enter Baby Unit IP and 6-digit PIN", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit()
            .putString("last_host", cleanHost)
            .putString("last_port", port.toString())
            .putString("last_pin", cleanPin)
            .apply()
        client.connect(cleanHost, port, cleanPin)
    }

    val isSessionActive = connectionState is ConnectionState.Connected ||
        connectionState is ConnectionState.Connecting ||
        connectionState is ConnectionState.Reconnecting

    if (!isSessionActive) {
        // =====================================================================
        // CONNECTION HUB (Auto-Discovery + QR Scanner + Manual IP/PIN)
        // =====================================================================
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Spacer(Modifier.width(4.dp))
                Text("Connect Parent Unit", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))

            // Big Scan QR button
            Button(
                onClick = {
                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (hasCam) {
                        showQrScanner = true
                    } else {
                        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SkyTeal)
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Scan Baby Unit QR Code", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            if (connectionState is ConnectionState.AuthFailed) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftCoral.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SoftCoral),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Authentication failed: ${(connectionState as ConnectionState.AuthFailed).reason}",
                        color = SoftCoral,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Auto-discovered units on Wi-Fi
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "DISCOVERED ON YOUR WI-FI",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                IconButton(
                    onClick = { nsdManager.startDiscovery() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = SkyTeal, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(8.dp))
            if (discoveredUnits.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MidnightSurface,
                    border = BorderStroke(1.dp, MidnightBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = SkyTeal)
                        Text(
                            "Searching local Wi-Fi for Baby Units...",
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                discoveredUnits.forEach { unit ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable {
                                hostInput = unit.host
                                portInput = unit.streamPort.toString()
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = MidnightSurface,
                        border = BorderStroke(
                            1.dp,
                            if (hostInput == unit.host) SereneEmerald else MidnightBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = MoonbeamAmber, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(unit.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${unit.host}:${unit.streamPort}",
                                    color = SkyTeal,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text("Select", color = SereneEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Manual Connection Form
            Text(
                "PAIRING DETAILS",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MidnightSurface,
                border = BorderStroke(1.dp, MidnightBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyTeal,
                        unfocusedBorderColor = MidnightBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = SkyTeal,
                        unfocusedLabelColor = TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Baby Unit IP Address") },
                            placeholder = { Text("192.168.1.42") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(2.2f)
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Port") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("6-Digit Pairing PIN") },
                        placeholder = { Text("Shown on Baby Unit") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            startConnection(
                                host = hostInput,
                                port = portInput.toIntOrNull() ?: NetworkUtils.DEFAULT_STREAM_PORT,
                                pin = pinInput
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SereneEmerald)
                    ) {
                        Text("Start Monitoring", color = Color(0xFF042217), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }
            }
        }
    } else {
        // =====================================================================
        // LIVE PARENT MONITOR VIEW
        // =====================================================================
        val talkInteractionSource = remember { MutableInteractionSource() }
        val isTalking by talkInteractionSource.collectIsPressedAsState()

        LaunchedEffect(isTalking) {
            if (isTalking) {
                val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    audioPlayback.setMutedState(true)
                    talkBackCapture.start()
                } else {
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            } else {
                talkBackCapture.stop()
                audioPlayback.setMutedState(audioMuted)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Live Video Feed with Pinch-to-Zoom & Pan
            val bmp = latestFrame
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Live Nursery Feed",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                zoomScale = newScale
                                panOffset = if (newScale > 1f) {
                                    Offset(
                                        (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                        (panOffset.y + pan.y).coerceIn(-600f, 600f)
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                zoomScale = if (zoomScale > 1.2f) 1f else 2.2f
                                panOffset = Offset.Zero
                            })
                        }
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = SkyTeal)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (val st = connectionState) {
                            is ConnectionState.Connecting -> "Connecting to ${st.host}..."
                            is ConnectionState.Reconnecting -> "Reconnecting to ${st.host} (attempt ${st.attempt})..."
                            else -> "Waiting for first video frame..."
                        },
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            // Top HUD Overlay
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
                        IconButton(
                            onClick = {
                                client.disconnect()
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Disconnect", tint = TextPrimary)
                        }
                    }

                    // Live Status Badge
                    val isReconnecting = connectionState is ConnectionState.Reconnecting
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isReconnecting) SoftCoral.copy(alpha = 0.9f) else Color(0xCC0B1120),
                        border = BorderStroke(1.dp, if (isReconnecting) SoftCoral else MidnightBorder)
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
                                    .background(
                                        when {
                                            isReconnecting -> Color.White
                                            telemetry.nightVisionMode != NightVisionMode.OFF -> SereneEmerald
                                            else -> SkyTeal
                                        }
                                    )
                            )
                            Text(
                                text = when {
                                    isReconnecting -> "RECONNECTING..."
                                    zoomScale > 1.05f -> "${telemetry.deviceName} • ${String.format("%.1fx", zoomScale)}"
                                    else -> "${telemetry.deviceName} • ${telemetry.nightVisionMode.shortLabel}"
                                },
                                color = if (isReconnecting) Color(0xFF2A050D) else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Alert Timeline Button with Badge
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B1120),
                        border = BorderStroke(1.dp, if (unreadAlerts > 0) SoftCoral else MidnightBorder)
                    ) {
                        IconButton(
                            onClick = {
                                unreadAlerts = 0
                                showAlertLog = true
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadAlerts > 0) {
                                        Badge(containerColor = SoftCoral) {
                                            Text(unreadAlerts.coerceAtMost(99).toString(), fontSize = 10.sp)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.NotificationsActive,
                                    contentDescription = "Alerts",
                                    tint = if (unreadAlerts > 0) SoftCoral else TextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                TelemetryHudBar(telemetry = telemetry)

                if (connectionState is ConnectionState.Reconnecting) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftCoral.copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFF2A050D))
                            Text(
                                "Signal lost — attempting automatic Wi-Fi reconnect...",
                                color = Color(0xFF2A050D),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Bottom Control Dock
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = Color(0xE0090E1A),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                border = BorderStroke(1.dp, MidnightBorder)
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    SoundLevelMeter(
                        levelDb = telemetry.soundLevelDb,
                        thresholdDb = telemetry.soundSensitivity.soundThresholdDb
                    )

                    Spacer(Modifier.height(10.dp))

                    // Primary Row: Mute + Hold-to-Talk + Snapshot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                audioMuted = !audioMuted
                                audioPlayback.setMutedState(audioMuted)
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (audioMuted) SoftCoral else MidnightBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (audioMuted) SoftCoral.copy(alpha = 0.16f) else MidnightSurface
                            ),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(
                                if (audioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Audio",
                                tint = if (audioMuted) SoftCoral else TextPrimary
                            )
                        }

                        // Hold-to-Talk Button
                        Button(
                            onClick = { },
                            interactionSource = talkInteractionSource,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTalking) SereneEmerald else SkyTeal
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = Color(0xFF061B2B)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isTalking) "Speaking to Baby..." else "Hold to Talk",
                                color = Color(0xFF061B2B),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }

                        // Snapshot Button
                        OutlinedButton(
                            onClick = {
                                val frame = latestFrame
                                if (frame == null) {
                                    Toast.makeText(context, "No video frame yet", Toast.LENGTH_SHORT).show()
                                } else {
                                    SnapshotHelper.saveSnapshot(context, frame)
                                        .onSuccess { path ->
                                            Toast.makeText(context, "Saved snapshot: $path", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure {
                                            Toast.makeText(context, "Could not save snapshot", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MidnightBorder),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MidnightSurface),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Snapshot", tint = TextPrimary)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Remote Nursery Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        ControlActionTile(
                            icon = Icons.Rounded.Bedtime,
                            label = telemetry.nightVisionMode.shortLabel,
                            active = telemetry.nightVisionMode != NightVisionMode.OFF,
                            accentColor = SereneEmerald,
                            onClick = {
                                val next = telemetry.nightVisionMode.next()
                                client.sendCommand(MonitorCommand(MonitorCommand.SET_NIGHT_VISION, next.name))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = if (telemetry.torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            label = "Torch",
                            active = telemetry.torchEnabled,
                            accentColor = MoonbeamAmber,
                            onClick = { client.sendCommand(MonitorCommand(MonitorCommand.TOGGLE_TORCH)) },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.LightMode,
                            label = "Glow",
                            active = telemetry.screenNightlightEnabled,
                            accentColor = MoonbeamAmber,
                            onClick = { client.sendCommand(MonitorCommand(MonitorCommand.TOGGLE_NIGHTLIGHT)) },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.MusicNote,
                            label = if (telemetry.activeLullaby == LullabyType.NONE) "Lullaby" else "Playing",
                            active = telemetry.activeLullaby != LullabyType.NONE,
                            accentColor = MoonbeamAmber,
                            onClick = { showLullabyDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                        ControlActionTile(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            active = telemetry.useFrontCamera,
                            onClick = { client.sendCommand(MonitorCommand(MonitorCommand.FLIP_CAMERA)) },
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
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onPairingScanned = { info ->
                showQrScanner = false
                hostInput = info.host
                portInput = info.streamPort.toString()
                pinInput = info.pin
                startConnection(info.host, info.streamPort, info.pin)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (showLullabyDialog) {
        LullabyPickerDialog(
            activeLullaby = telemetry.activeLullaby,
            volume = telemetry.lullabyVolume,
            onSelectLullaby = { type, mins ->
                client.sendCommand(MonitorCommand(MonitorCommand.PLAY_LULLABY, value = type.name, intValue = mins))
            },
            onVolumeChange = { vol ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_LULLABY_VOLUME, floatValue = vol))
            },
            onDismiss = { showLullabyDialog = false }
        )
    }

    if (showSettingsDialog) {
        MonitorSettingsDialog(
            nightVisionMode = telemetry.nightVisionMode,
            autoNightVision = telemetry.autoNightVision,
            nightVisionGain = telemetry.nightVisionGain,
            soundSensitivity = telemetry.soundSensitivity,
            motionSensitivity = telemetry.motionSensitivity,
            onNightVisionMode = { mode ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_NIGHT_VISION, mode.name))
            },
            onAutoNightVision = { enabled ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_AUTO_NIGHT, enabled.toString()))
            },
            onNightVisionGain = { gain ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_NV_GAIN, floatValue = gain))
            },
            onSoundSensitivity = { sens ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_SOUND_SENSITIVITY, sens.name))
            },
            onMotionSensitivity = { sens ->
                client.sendCommand(MonitorCommand(MonitorCommand.SET_MOTION_SENSITIVITY, sens.name))
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showAlertLog) {
        AlertLogDialog(
            alerts = alerts,
            onClear = { alerts.clear() },
            onDismiss = { showAlertLog = false }
        )
    }
}

@Suppress("DEPRECATION")
private fun vibrateAlert(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180), -1))
        } else {
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180), -1))
            } else {
                vib.vibrate(longArrayOf(0, 180, 100, 180), -1)
            }
        }
    }
}
