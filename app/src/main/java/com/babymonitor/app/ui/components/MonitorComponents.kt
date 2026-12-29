package com.babymonitor.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.AlertType
import com.babymonitor.app.model.LullabyType
import com.babymonitor.app.model.NightVisionMode
import com.babymonitor.app.model.SensitivityLevel
import com.babymonitor.app.model.TelemetryData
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelemetryHudBar(
    telemetry: TelemetryData,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill(
            icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
            text = "${telemetry.batteryPercent}%",
            tint = when {
                telemetry.batteryPercent <= 15 && !telemetry.isCharging -> SoftCoral
                telemetry.isCharging -> SereneEmerald
                else -> TextPrimary
            }
        )
        StatusPill(
            icon = Icons.Rounded.Thermostat,
            text = String.format(Locale.US, "%.1f°C", telemetry.temperatureCelsius),
            tint = MoonbeamAmber
        )
        StatusPill(
            icon = Icons.Rounded.GraphicEq,
            text = "${telemetry.soundLevelDb.toInt()} dB",
            tint = if (telemetry.soundLevelDb >= telemetry.soundSensitivity.soundThresholdDb) SoftCoral else SkyTeal
        )
        if (telemetry.motionScore > 3f) {
            StatusPill(
                icon = Icons.Rounded.Sensors,
                text = "${telemetry.motionScore.toInt()}%",
                tint = MoonbeamAmber
            )
        }
    }
}

@Composable
fun StatusPill(
    icon: ImageVector,
    text: String,
    tint: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color(0xCC0B1120),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, MidnightBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(text = text, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SoundLevelMeter(
    levelDb: Float,
    thresholdDb: Float,
    modifier: Modifier = Modifier
) {
    val fraction = ((levelDb - 20f) / 70f).coerceIn(0f, 1f)
    val segments = 18
    val activeSegments = (fraction * segments).toInt()
    val thresholdSegment = (((thresholdDb - 20f) / 70f).coerceIn(0f, 1f) * segments).toInt()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until segments) {
            val isLit = i < activeSegments
            val color = when {
                !isLit -> MidnightSurfaceVariant
                i >= thresholdSegment -> SoftCoral
                i >= (segments * 0.55f) -> MoonbeamAmber
                else -> SereneEmerald
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun ControlActionTile(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    accentColor: Color = SkyTeal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (active) accentColor.copy(alpha = 0.22f) else MidnightSurface,
        border = BorderStroke(1.dp, if (active) accentColor else MidnightBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accentColor else TextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                color = if (active) accentColor else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PairingQrDialog(
    ipAddress: String,
    streamPort: Int,
    webPort: Int,
    pin: String,
    qrBitmap: Bitmap?,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightSurface,
            border = BorderStroke(1.dp, MidnightBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Connect Parent Device",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "Scan this QR code from the Parent Unit app, or enter the Pairing PIN.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Pairing QR Code",
                            modifier = Modifier
                                .size(210.dp)
                                .padding(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("PAIRING PIN", color = TextSecondary, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Text(
                    text = pin.chunked(3).joinToString(" "),
                    color = MoonbeamAmber,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MidnightBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MidnightBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Direct App Address", color = TextSecondary, fontSize = 11.sp)
                        Text(
                            "$ipAddress:$streamPort",
                            color = SkyTeal,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Browser Web Viewer (Any Device on Wi-Fi)", color = TextSecondary, fontSize = 11.sp)
                        Text(
                            "http://$ipAddress:$webPort",
                            color = SereneEmerald,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SkyTeal)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun LullabyPickerDialog(
    activeLullaby: LullabyType,
    volume: Float,
    onSelectLullaby: (LullabyType, Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var timerMinutes by remember { mutableIntStateOf(30) }
    val timerOptions = listOf(0 to "Continuous", 15 to "15m", 30 to "30m", 60 to "60m")

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightSurface,
            border = BorderStroke(1.dp, MidnightBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MoonbeamAmber)
                        Spacer(Modifier.width(8.dp))
                        Text("Lullabies & Soothing", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Sleep Timer", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    timerOptions.forEach { (mins, lbl) ->
                        FilterChip(
                            selected = timerMinutes == mins,
                            onClick = { timerMinutes = mins },
                            label = { Text(lbl, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SkyTeal.copy(alpha = 0.25f),
                                selectedLabelColor = SkyTeal
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Volume: ${(volume * 100).toInt()}%", color = TextSecondary, fontSize = 12.sp)
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.1f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = MoonbeamAmber, activeTrackColor = MoonbeamAmber)
                )

                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.height(270.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LullabyType.entries) { item ->
                        val selected = item == activeLullaby
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLullaby(item, timerMinutes) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MoonbeamAmber.copy(alpha = 0.18f) else MidnightBg,
                            border = BorderStroke(1.dp, if (selected) MoonbeamAmber else MidnightBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        item.label,
                                        color = if (selected) MoonbeamAmber else TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(item.subtitle, color = TextSecondary, fontSize = 12.sp)
                                }
                                if (selected && item != LullabyType.NONE) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(SereneEmerald)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonitorSettingsDialog(
    nightVisionMode: NightVisionMode,
    autoNightVision: Boolean,
    nightVisionGain: Float,
    soundSensitivity: SensitivityLevel,
    motionSensitivity: SensitivityLevel,
    onNightVisionMode: (NightVisionMode) -> Unit,
    onAutoNightVision: (Boolean) -> Unit,
    onNightVisionGain: (Float) -> Unit,
    onSoundSensitivity: (SensitivityLevel) -> Unit,
    onMotionSensitivity: (SensitivityLevel) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightSurface,
            border = BorderStroke(1.dp, MidnightBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Night Vision & Alerts", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Night Vision Mode", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NightVisionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = nightVisionMode == mode,
                            onClick = { onNightVisionMode(mode) },
                            label = { Text(mode.shortLabel, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SereneEmerald.copy(alpha = 0.25f),
                                selectedLabelColor = SereneEmerald
                            )
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Night Vision", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Auto-enables in dark nursery rooms", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(
                        checked = autoNightVision,
                        onCheckedChange = onAutoNightVision,
                        colors = SwitchDefaults.colors(checkedThumbColor = SereneEmerald, checkedTrackColor = SereneEmerald.copy(alpha = 0.35f))
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "Low-Light Boost Gain: ${String.format(Locale.US, "%.1fx", nightVisionGain)}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Slider(
                    value = nightVisionGain,
                    onValueChange = onNightVisionGain,
                    valueRange = 1.2f..4.0f,
                    colors = SliderDefaults.colors(thumbColor = SereneEmerald, activeTrackColor = SereneEmerald)
                )

                Spacer(Modifier.height(8.dp))
                Text("Cry / Sound Alert Sensitivity", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SensitivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = soundSensitivity == level,
                            onClick = { onSoundSensitivity(level) },
                            label = { Text(level.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SkyTeal.copy(alpha = 0.25f),
                                selectedLabelColor = SkyTeal
                            )
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Motion Alert Sensitivity", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SensitivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = motionSensitivity == level,
                            onClick = { onMotionSensitivity(level) },
                            label = { Text(level.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MoonbeamAmber.copy(alpha = 0.25f),
                                selectedLabelColor = MoonbeamAmber
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AlertLogDialog(
    alerts: List<AlertEvent>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MidnightSurface,
            border = BorderStroke(1.dp, MidnightBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = SoftCoral)
                        Spacer(Modifier.width(8.dp))
                        Text("Alert Timeline", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (alerts.isEmpty()) {
                    Text(
                        "All peaceful — no alerts recorded yet.",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(alerts, key = { it.id }) { alert ->
                            val accent = when (alert.type) {
                                AlertType.SOUND -> SoftCoral
                                AlertType.MOTION -> MoonbeamAmber
                                AlertType.LOW_BATTERY -> SoftCoral
                                AlertType.DISCONNECTED -> SoftCoral
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MidnightBg,
                                border = BorderStroke(1.dp, MidnightBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(alert.type.label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(alert.message, color = TextPrimary, fontSize = 12.sp)
                                    }
                                    Text(
                                        timeFmt.format(Date(alert.timestampMs)),
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MidnightSurfaceVariant)
                    ) {
                        Text("Clear History", color = TextPrimary)
                    }
                }
            }
        }
    }
}
