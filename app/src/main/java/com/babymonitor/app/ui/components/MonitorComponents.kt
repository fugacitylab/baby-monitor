package com.babymonitor.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.Medication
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.babymonitor.app.model.AlertEvent
import com.babymonitor.app.model.AlertType
import com.babymonitor.app.model.CareLogEntry
import com.babymonitor.app.model.CareLogType
import com.babymonitor.app.model.LullabyType
import com.babymonitor.app.model.NightVisionMode
import com.babymonitor.app.model.PowerProfile
import com.babymonitor.app.model.SensitivityLevel
import com.babymonitor.app.model.SleepState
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

fun formatDurationShort(totalSeconds: Long): String {
    val mins = (totalSeconds / 60).coerceAtLeast(0)
    val hrs = mins / 60
    val remMins = mins % 60
    return if (hrs > 0) "${hrs}h ${remMins}m" else "${remMins}m"
}

fun formatTemp(tempC: Float, useFahrenheit: Boolean): String {
    return if (useFahrenheit) {
        String.format(Locale.US, "%.1f°F", tempC * 9f / 5f + 32f)
    } else {
        String.format(Locale.US, "%.1f°C", tempC)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelemetryHudBar(
    telemetry: TelemetryData,
    useFahrenheit: Boolean,
    onToggleTempUnit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tempOutOfRange = telemetry.temperatureCelsius < telemetry.minSafeTempC ||
        telemetry.temperatureCelsius > telemetry.maxSafeTempC
    val tempTint = when {
        telemetry.temperatureCelsius > telemetry.maxSafeTempC -> SoftCoral
        telemetry.temperatureCelsius < telemetry.minSafeTempC -> SkyTeal
        else -> SereneEmerald
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusPill(
            icon = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
            text = "${telemetry.batteryPercent}%" + if (telemetry.thermalThrottled) " Eco" else "",
            tint = when {
                telemetry.batteryPercent <= 18 && !telemetry.isCharging -> SoftCoral
                telemetry.thermalThrottled -> MoonbeamAmber
                telemetry.isCharging -> SereneEmerald
                else -> TextPrimary
            }
        )
        StatusPill(
            icon = Icons.Rounded.Thermostat,
            text = formatTemp(telemetry.temperatureCelsius, useFahrenheit),
            tint = tempTint,
            borderColor = if (tempOutOfRange) tempTint else MidnightBorder,
            onClick = onToggleTempUnit
        )
        StatusPill(
            icon = Icons.Rounded.GraphicEq,
            text = if (telemetry.isCrying) "CRY ${telemetry.soundLevelDb.toInt()}dB" else "${telemetry.soundLevelDb.toInt()} dB",
            tint = if (telemetry.isCrying || telemetry.soundLevelDb >= telemetry.soundSensitivity.soundThresholdDb) SoftCoral else SkyTeal,
            borderColor = if (telemetry.isCrying) SoftCoral else MidnightBorder
        )
        StatusPill(
            icon = Icons.Rounded.Bedtime,
            text = when (telemetry.sleepState) {
                SleepState.ASLEEP -> "Sleep ${formatDurationShort(telemetry.sleepStateDurationSec)}"
                SleepState.STIRRING -> "Stirring"
                SleepState.AWAKE -> "Awake ${formatDurationShort(telemetry.sleepStateDurationSec)}"
            },
            tint = when (telemetry.sleepState) {
                SleepState.ASLEEP -> SereneEmerald
                SleepState.STIRRING -> MoonbeamAmber
                SleepState.AWAKE -> SoftCoral
            }
        )
        if (telemetry.motionScore > 4f) {
            StatusPill(
                icon = Icons.Rounded.Sensors,
                text = "Move ${telemetry.motionScore.toInt()}%",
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
    borderColor: Color = MidnightBorder,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        color = Color(0xCC0B1120),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(text = text, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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
    val segments = 20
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
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Live 60-second Sound & Motion Activity Sparkline so parents can glance at whether
 * baby is settling back to sleep or waking up.
 */
@Composable
fun ActivitySparkline(
    soundHistory: List<Float>,
    motionHistory: List<Float>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xAA0B1120),
        border = BorderStroke(1.dp, MidnightBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("60s Activity Trend", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("● Sound", color = SkyTeal, fontSize = 10.sp)
                    Text("● Motion", color = MoonbeamAmber, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                val w = size.width
                val h = size.height
                drawLine(
                    color = MidnightBorder.copy(alpha = 0.6f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1f
                )

                fun drawSeries(values: List<Float>, maxVal: Float, minVal: Float, color: Color) {
                    if (values.size < 2) return
                    val path = Path()
                    val stepX = w / (values.size - 1).coerceAtLeast(1)
                    values.forEachIndexed { i, v ->
                        val norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
                        val x = i * stepX
                        val y = h - norm * (h - 4f) - 2f
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = color, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
                }

                drawSeries(motionHistory, 65f, 0f, MoonbeamAmber)
                drawSeries(soundHistory, 88f, 22f, SkyTeal)
            }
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
        shape = RoundedCornerShape(15.dp),
        color = if (active) accentColor.copy(alpha = 0.22f) else MidnightSurface,
        border = BorderStroke(1.dp, if (active) accentColor else MidnightBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accentColor else TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                color = if (active) accentColor else TextSecondary,
                fontSize = 10.5.sp,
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
                    Text("Connect Parent Device", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    "Scan with any phone Camera to open the live Web App directly (auto-login), or scan inside the Parent Unit app.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

                if (qrBitmap != null) {
                    Surface(shape = RoundedCornerShape(16.dp), color = Color.White, modifier = Modifier.padding(4.dp)) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Pairing QR Code",
                            modifier = Modifier
                                .size(200.dp)
                                .padding(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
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
                        Text("Browser Web Viewer (Video + Live Audio)", color = TextSecondary, fontSize = 11.sp)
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
    autoSootheOnCry: Boolean,
    onSelectLullaby: (LullabyType, Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleAutoSoothe: (Boolean) -> Unit,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Soothe on Cry", color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Starts 15m gentle sound if baby cries", color = TextSecondary, fontSize = 11.5.sp)
                    }
                    Switch(
                        checked = autoSootheOnCry,
                        onCheckedChange = onToggleAutoSoothe,
                        colors = SwitchDefaults.colors(checkedThumbColor = MoonbeamAmber, checkedTrackColor = MoonbeamAmber.copy(alpha = 0.35f))
                    )
                }

                Spacer(Modifier.height(6.dp))
                Text("Sleep Timer", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    timerOptions.forEach { (mins, lbl) ->
                        FilterChip(
                            selected = timerMinutes == mins,
                            onClick = { timerMinutes = mins },
                            label = { Text(lbl, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SkyTeal.copy(alpha = 0.25f),
                                selectedLabelColor = SkyTeal
                            )
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Volume: ${(volume * 100).toInt()}%", color = TextSecondary, fontSize = 12.sp)
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.1f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = MoonbeamAmber, activeTrackColor = MoonbeamAmber)
                )

                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier.height(235.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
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
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        item.label,
                                        color = if (selected) MoonbeamAmber else TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(item.subtitle, color = TextSecondary, fontSize = 11.5.sp)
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
    temporalDenoise: Boolean,
    powerProfile: PowerProfile,
    soundSensitivity: SensitivityLevel,
    motionSensitivity: SensitivityLevel,
    autoSnapshotOnCry: Boolean? = null,
    onNightVisionMode: (NightVisionMode) -> Unit,
    onAutoNightVision: (Boolean) -> Unit,
    onNightVisionGain: (Float) -> Unit,
    onTemporalDenoise: (Boolean) -> Unit,
    onPowerProfile: (PowerProfile) -> Unit,
    onSoundSensitivity: (SensitivityLevel) -> Unit,
    onMotionSensitivity: (SensitivityLevel) -> Unit,
    onAutoSnapshotOnCry: ((Boolean) -> Unit)? = null,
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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pro Vision & Power", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Night Vision Mode", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Auto Night Vision",
                    subtitle = "Auto-enables when nursery lights turn off",
                    checked = autoNightVision,
                    accent = SereneEmerald,
                    onCheckedChange = onAutoNightVision
                )
                SettingToggleRow(
                    title = "3DNR Night Denoise",
                    subtitle = "Multi-frame dark-room grain reduction",
                    checked = temporalDenoise,
                    accent = SereneEmerald,
                    onCheckedChange = onTemporalDenoise
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    "Low-Light Boost Gain: ${String.format(Locale.US, "%.1fx", nightVisionGain)}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Slider(
                    value = nightVisionGain,
                    onValueChange = onNightVisionGain,
                    valueRange = 1.2f..4.2f,
                    colors = SliderDefaults.colors(thumbColor = SereneEmerald, activeTrackColor = SereneEmerald)
                )

                Spacer(Modifier.height(6.dp))
                Text("Battery & Performance Profile", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PowerProfile.entries.forEach { prof ->
                        FilterChip(
                            selected = powerProfile == prof,
                            onClick = { onPowerProfile(prof) },
                            label = { Text(prof.label, fontSize = 11.5.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SkyTeal.copy(alpha = 0.25f),
                                selectedLabelColor = SkyTeal
                            )
                        )
                    }
                }
                Text(powerProfile.subtitle, color = TextSecondary, fontSize = 11.sp)

                if (autoSnapshotOnCry != null && onAutoSnapshotOnCry != null) {
                    Spacer(Modifier.height(8.dp))
                    SettingToggleRow(
                        title = "Auto-Snapshot on Cry",
                        subtitle = "Saves gallery photo when crying starts",
                        checked = autoSnapshotOnCry,
                        accent = SkyTeal,
                        onCheckedChange = onAutoSnapshotOnCry
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text("Cry / Sound Alert Sensitivity", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SensitivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = soundSensitivity == level,
                            onClick = { onSoundSensitivity(level) },
                            label = { Text(level.label, fontSize = 11.5.sp) },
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
                            label = { Text(level.label, fontSize = 11.5.sp) },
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
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextSecondary, fontSize = 11.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = accent, checkedTrackColor = accent.copy(alpha = 0.35f))
        )
    }
}

@Composable
fun CareLogDialog(
    entries: List<CareLogEntry>,
    telemetry: TelemetryData,
    onAddEntry: (CareLogType) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val lastFeed = entries.firstOrNull { it.type == CareLogType.FEED }
    val lastDiaper = entries.firstOrNull { it.type == CareLogType.DIAPER }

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
                        Icon(Icons.Rounded.ChildCare, contentDescription = null, tint = MoonbeamAmber)
                        Spacer(Modifier.width(8.dp))
                        Text("Sleep & Care Log", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Sleep Summary Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MidnightBg,
                    border = BorderStroke(1.dp, MidnightBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Session Sleep", color = TextSecondary, fontSize = 11.sp)
                            Text(
                                formatDurationShort(telemetry.totalSleepSec),
                                color = SereneEmerald,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Wakeups", color = TextSecondary, fontSize = 11.sp)
                            Text(
                                "${telemetry.wakeupCount}",
                                color = MoonbeamAmber,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Last Fed", color = TextSecondary, fontSize = 11.sp)
                            Text(
                                if (lastFeed != null) {
                                    formatDurationShort((System.currentTimeMillis() - lastFeed.timestampMs) / 1000L) + " ago"
                                } else "--",
                                color = SkyTeal,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (lastDiaper != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Last Diaper: ${formatDurationShort((System.currentTimeMillis() - lastDiaper.timestampMs) / 1000L)} ago",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Quick Log", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControlActionTile(
                        icon = Icons.Rounded.LocalDrink,
                        label = "Feed",
                        accentColor = SkyTeal,
                        onClick = { onAddEntry(CareLogType.FEED) },
                        modifier = Modifier.weight(1f)
                    )
                    ControlActionTile(
                        icon = Icons.Rounded.ChildCare,
                        label = "Diaper",
                        accentColor = MoonbeamAmber,
                        onClick = { onAddEntry(CareLogType.DIAPER) },
                        modifier = Modifier.weight(1f)
                    )
                    ControlActionTile(
                        icon = Icons.Rounded.Bedtime,
                        label = "Nap",
                        accentColor = SereneEmerald,
                        onClick = { onAddEntry(CareLogType.NAP) },
                        modifier = Modifier.weight(1f)
                    )
                    ControlActionTile(
                        icon = Icons.Rounded.Medication,
                        label = "Meds",
                        accentColor = SoftCoral,
                        onClick = { onAddEntry(CareLogType.MEDS) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(12.dp))
                if (entries.isEmpty()) {
                    Text(
                        "Tap any icon above to log feedings, diapers, naps, or vitamins.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(entries, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MidnightBg,
                                border = BorderStroke(1.dp, MidnightBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.type.label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        timeFmt.format(Date(item.timestampMs)),
                                        color = SkyTeal,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MidnightSurfaceVariant)
                    ) {
                        Text("Clear Care Log", color = TextPrimary)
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
                                AlertType.CRY -> SoftCoral
                                AlertType.SOUND -> MoonbeamAmber
                                AlertType.MOTION -> MoonbeamAmber
                                AlertType.TEMPERATURE -> SkyTeal
                                AlertType.LOW_BATTERY -> SoftCoral
                                AlertType.THERMAL -> MoonbeamAmber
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
