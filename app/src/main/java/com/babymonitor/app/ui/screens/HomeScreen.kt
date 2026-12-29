package com.babymonitor.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.babymonitor.app.ui.theme.MidnightBg
import com.babymonitor.app.ui.theme.MidnightBorder
import com.babymonitor.app.ui.theme.MidnightSurface
import com.babymonitor.app.ui.theme.MoonbeamAmber
import com.babymonitor.app.ui.theme.SereneEmerald
import com.babymonitor.app.ui.theme.SkyTeal
import com.babymonitor.app.ui.theme.TextPrimary
import com.babymonitor.app.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onSelectBabyUnit: () -> Unit,
    onSelectParentUnit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E172E), MidnightBg, Color(0xFF060A14))
                )
            )
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF1E3A5F), Color(0xFF0F203D)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.NightlightRound,
                    contentDescription = null,
                    tint = MoonbeamAmber,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column {
                Text(
                    text = "Baby Monitor",
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Private Wi-Fi Night Vision & Smart Alerts",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        Text(
            text = "CHOOSE DEVICE ROLE",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )

        Spacer(Modifier.height(12.dp))

        // Baby Unit Card
        RoleCard(
            title = "Baby Unit",
            subtitle = "Place this Android device near the crib to stream Night Vision video, live audio, cry & motion alerts, and soothing lullabies.",
            badge = "CAMERA + MIC + WEB SERVER",
            icon = Icons.Rounded.Videocam,
            accentColor = MoonbeamAmber,
            onClick = onSelectBabyUnit
        )

        Spacer(Modifier.height(14.dp))

        // Parent Unit Card
        RoleCard(
            title = "Parent Unit",
            subtitle = "Watch & listen from another room with auto-discovery, QR pairing, push-to-talk, remote night vision, lullaby control, and snapshots.",
            badge = "VIEWER + TALK-BACK + ALERTS",
            icon = Icons.Rounded.PhonelinkSetup,
            accentColor = SkyTeal,
            onClick = onSelectParentUnit
        )

        Spacer(Modifier.height(24.dp))

        Text(
            text = "INCLUDED CAPABILITIES",
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeatureChip(Icons.Rounded.Bedtime, "Auto IR & Green Night Vision", SereneEmerald)
            FeatureChip(Icons.Rounded.GraphicEq, "Two-Way Talk-Back Audio", SkyTeal)
            FeatureChip(Icons.Rounded.Sensors, "Cry & Motion Detection", MoonbeamAmber)
            FeatureChip(Icons.Rounded.MusicNote, "6 Lullabies & White Noise", MoonbeamAmber)
            FeatureChip(Icons.Rounded.Wifi, "Built-In Browser Viewer", SkyTeal)
            FeatureChip(Icons.Rounded.Lock, "100% Local Wi-Fi + PIN", SereneEmerald)
        }

        Spacer(Modifier.height(22.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MidnightSurface.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MidnightBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Quick Setup Tip",
                    color = SkyTeal,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Connect both devices to the same home Wi-Fi. Start Baby Unit first, then tap Parent Unit to auto-discover or scan its QR code — or open the Baby Unit's Web URL in any browser.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun RoleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = TextSecondary
            )
        }
    }
}

@Composable
private fun FeatureChip(icon: ImageVector, text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, MidnightBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(text, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}
