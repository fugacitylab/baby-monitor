package com.babymonitor.app.network

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import com.babymonitor.app.model.PairingInfo
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.random.Random

object NetworkUtils {

    const val DEFAULT_STREAM_PORT = 8444
    const val DEFAULT_WEB_PORT = 8443

    fun generatePin(): String = Random.nextInt(100_000, 999_999).toString()

    fun getDeviceFriendlyName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        return if (model.isNotEmpty()) "$model Nursery" else "Baby Nursery"
    }

    fun getLocalIpv4Address(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            // Prefer wlan / wifi interfaces first
            val sorted = interfaces.sortedBy { iface ->
                val name = iface.name.lowercase()
                when {
                    name.startsWith("wlan") || name.startsWith("wl") -> 0
                    name.startsWith("eth") || name.startsWith("en") -> 1
                    else -> 2
                }
            }
            for (iface in sorted) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress
                        if (!ip.isNullOrBlank()) return ip
                    }
                }
            }
            "0.0.0.0"
        } catch (_: Exception) {
            "0.0.0.0"
        }
    }

    fun buildPairingUri(host: String, streamPort: Int, pin: String, name: String): String {
        return "babymonitor://$host:$streamPort?pin=$pin&name=${Uri.encode(name)}"
    }

    fun parsePairingUri(raw: String): PairingInfo? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("babymonitor://")) return null
        return try {
            val uri = Uri.parse(trimmed)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else DEFAULT_STREAM_PORT
            val pin = uri.getQueryParameter("pin") ?: return null
            val name = uri.getQueryParameter("name") ?: "Baby Nursery"
            PairingInfo(host = host, streamPort = port, pin = pin, name = name)
        } catch (_: Exception) {
            null
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val rowOff = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[rowOff + x] = if (matrix[x, y]) Color.parseColor("#0B1020") else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }
}
